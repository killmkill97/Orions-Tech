"""Copy an offline Minecraft 1.21.1 world and migrate former GE companion mod IDs."""
import argparse
import gzip
import io
import json
import re
import shutil
import struct
import tempfile
import zipfile
import zlib
from pathlib import Path

RENAMES = json.loads(Path(__file__).with_name("IntegratedIdRenames.json").read_text(encoding="utf-8"))
IDS = re.compile(rb"(?<![a-z0-9_.-])(kmutliblock|spaced_core):([a-z0-9_./-]+)")
TIERS = {"shv": "ev", "chv": "iv", "plv": "luv"}


def migrate_ids(data):
    def replace(match):
        namespace, path = (s.decode("ascii") for s in match.groups())
        if namespace == "kmutliblock":
            path = re.sub(r"_(shv|chv|plv)$", lambda m: "_" + TIERS[m[1]], path)
        return ("orionstech:" + RENAMES[namespace].get(path, path)).encode("ascii")
    return IDS.sub(replace, data)


def convert_nbt(content):
    # NBT uses modified UTF-8. Keep opaque bytes and numeric payloads verbatim.
    if not IDS.search(content):
        return content
    src, out = io.BytesIO(content), io.BytesIO()

    def take(size):
        data = src.read(size)
        if size < 0 or len(data) != size:
            raise ValueError("Invalid NBT length")
        return data

    def copy(size):
        value = take(size)
        out.write(value)
        return value

    def string():
        value = migrate_ids(take(int.from_bytes(take(2), "big")))
        out.write(len(value).to_bytes(2, "big") + value)
        return value

    def payload(kind):
        if kind in (1, 2, 3, 4, 5, 6):
            copy((1, 2, 4, 8, 4, 8)[kind - 1])
        elif kind in (7, 11, 12):
            count = int.from_bytes(copy(4), "big", signed=True)
            copy(count * {7: 1, 11: 4, 12: 8}[kind])
        elif kind == 8:
            string()
        elif kind == 9:
            child = copy(1)[0]
            for _ in range(int.from_bytes(copy(4), "big", signed=True)):
                payload(child)
        elif kind == 10:
            names = set()
            while child := copy(1)[0]:
                name = string()
                if name in names:
                    raise ValueError(f"NBT key collision after migration: {name!r}")
                names.add(name)
                payload(child)
        else:
            raise ValueError(f"Invalid NBT type {kind}")

    kind = copy(1)[0]
    string()
    payload(kind)
    if src.read(1):
        raise ValueError("Unexpected trailing NBT bytes")
    return out.getvalue()


def chunk(data, codec):
    codecs = {1: (gzip.decompress, gzip.compress), 2: (zlib.decompress, zlib.compress),
              3: (bytes, bytes)}
    if codec not in codecs:
        raise ValueError(f"Unsupported region compression {codec}; original world untouched")
    decode, encode = codecs[codec]
    old = decode(data)
    new = convert_nbt(old)
    return data if new == old else encode(new)


def region(file):
    source = file.read_bytes()
    if not source:
        return
    out = bytearray(source[:8192])
    if len(out) != 8192:
        raise ValueError(f"Invalid region header {file}")
    rx, rz = map(int, file.stem.split(".")[1:])
    changed = False
    for i in range(1024):
        pointer = int.from_bytes(source[i*4:i*4+4], "big")
        if not pointer:
            continue
        pos = (pointer >> 8) * 4096
        size = struct.unpack_from(">I", source, pos)[0]
        codec = source[pos+4]
        external = file.with_name(f"c.{rx*32+i%32}.{rz*32+i//32}.mcc")
        if codec & 128:
            old = external.read_bytes()
            new = chunk(old, codec & 127)
            if new != old:
                external.write_bytes(new)
            record = bytes([codec])
        else:
            old = source[pos+5:pos+4+size]
            new = chunk(old, codec)
            record = bytes([codec]) + new
            changed |= old != new
            if len(record)+4 > 255*4096:
                external.write_bytes(new)
                record = bytes([codec | 128])
                changed = True
        record = struct.pack(">I", len(record)) + record
        sectors = (len(record)+4095)//4096
        offset = len(out)//4096
        out[i*4:i*4+4] = ((offset << 8) | sectors).to_bytes(4, "big")
        out.extend(record.ljust(sectors*4096, b"\0"))
    if changed:
        file.write_bytes(out)


TEXT = {".json", ".js", ".zs", ".mcfunction", ".snbt", ".toml", ".mcmeta"}


def resource_path(name):
    parts = name.split("/")
    for i in range(len(parts)-2):
        if parts[i] in ("dimensions", "data") and parts[i+1] in RENAMES:
            mod = parts[i+1]
            parts[i+1] = "orionstech"
            basename, dot, suffix = parts[-1].partition(".")
            if parts[i] == "data":
                new = migrate_ids(f"{mod}:{basename}".encode()).decode().split(":")[1]
                parts[-1] = new + dot + suffix
    return "/".join(parts)


def convert_world(source, destination, scripts=False):
    if not source.is_dir() or (not scripts and not (source / "level.dat").is_file()):
        raise ValueError("Specify an offline world, or use --scripts for a script directory")
    if destination.exists() or destination.is_relative_to(source):
        raise ValueError("Specify a new destination outside the source directory")
    with tempfile.TemporaryDirectory(prefix=".ot-migration-", dir=destination.parent) as temp:
        target = Path(temp)/"world"
        shutil.copytree(source, target, ignore=shutil.ignore_patterns("session.lock"))
        for file in list(target.rglob("*")):
            if not file.is_file():
                continue
            if file.suffix == ".mca":
                region(file)
            elif file.name.endswith((".dat", ".dat_old", ".nbt")):
                old = file.read_bytes()
                packed = old.startswith(b"\x1f\x8b")
                plain = gzip.decompress(old) if packed else old
                new = convert_nbt(plain)
                if new != plain:
                    file.write_bytes(gzip.compress(new) if packed else new)
            elif file.suffix in TEXT:
                old = file.read_bytes()
                new = migrate_ids(old)
                if new != old:
                    file.write_bytes(new)
            elif file.suffix == ".zip" and "datapacks" in file.relative_to(target).parts:
                buffer = io.BytesIO()
                with zipfile.ZipFile(file) as src, zipfile.ZipFile(buffer, "w") as dst:
                    seen = set()
                    for entry in src.infolist():
                        data = src.read(entry)
                        if Path(entry.filename).suffix in TEXT:
                            data = migrate_ids(data)
                        elif entry.filename.endswith(".nbt"):
                            packed = data.startswith(b"\x1f\x8b")
                            plain = gzip.decompress(data) if packed else data
                            converted = convert_nbt(plain)
                            if converted != plain:
                                data = gzip.compress(converted) if packed else converted
                        entry.filename = resource_path(entry.filename)
                        if entry.filename in seen:
                            raise ValueError(f"Datapack path collision: {entry.filename}")
                        seen.add(entry.filename)
                        dst.writestr(entry, data)
                file.write_bytes(buffer.getvalue())
        for file in list(target.rglob("*")):
            if file.is_file():
                dest = target/resource_path(file.relative_to(target).as_posix())
                if dest != file:
                    if dest.exists():
                        raise ValueError(f"World path collision: {dest}")
                    dest.parent.mkdir(parents=True, exist_ok=True)
                    file.rename(dest)
        for directory in sorted(target.rglob("*"), reverse=True):
            if directory.is_dir() and not any(directory.iterdir()):
                directory.rmdir()
        target.rename(destination)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("destination", type=Path)
    parser.add_argument("--scripts", action="store_true", help="copy and convert a separate script directory")
    args = parser.parse_args()
    convert_world(args.source.resolve(), args.destination.resolve(), args.scripts)


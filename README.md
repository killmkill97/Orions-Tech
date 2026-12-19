# Orion's Tech

Orion's Tech is a **Minecraft 1.21.1** mod for **NeoForge**. Refine ores, build chemical production lines, and connect multiblock machines to a power grid. As your factory grows, automate production with ME processing patterns and send rockets to mine asteroids.

[Build the mod](#build-the-mod) · [Slot filters](SLOT_FILTERS.md) · [KubeJS recipes](docs/kubejs/orionstech_recipes.js) · [World migration](#migrate-an-existing-world) · [1.2 release notes](CHANGELOG-1.0-1.2.md)

## Playing the mod

Install Orion's Tech with **NeoForge 21.1.267** for Minecraft 1.21.1. Install **Grid Engineering 1.4.4.1 or later** on both the server and client. Clients also need **Fusion 1.3.9 or later**.

Kmutliblock and Spaced Core are built into Orion's Tech. If you have a world that used either standalone mod, [read the migration guide](#migrate-an-existing-world) before opening it.

## Build the mod

1. Install **JDK 21** and PowerShell. On Linux and macOS, make sure `pwsh` is on your path.
2. Place the [development dependencies](libs/README.md) in the repository's `libs/` directory. Use the exact filenames listed there.
3. Run the build from the repository root. The Gradle wrapper is included.

**Windows (PowerShell)**

```powershell
.\dev.ps1 all build
```

**Linux and macOS**

```sh
cd neoforge-1.21.1
./gradlew build
```

Gradle writes the mod JAR to `neoforge-1.21.1/build/libs/`. To launch a development client, run `.\dev.ps1 neoforge runClient` from the repository root on Windows or `./gradlew runClient` from `neoforge-1.21.1/` on Linux and macOS.

## Project layout

| Location | Contents |
| --- | --- |
| [Main Java sources](neoforge-1.21.1/src/main/java/) | Machines, power networks, automation, rendering, and mod integrations |
| [Resources](neoforge-1.21.1/src/main/resources/) | Models, textures, translations, recipes, and tags |
| [Integrated sources](neoforge-1.21.1/src/integrated/) | Multiblock and space systems from Kmutliblock and Spaced Core |
| [Development tools](neoforge-1.21.1/src/dev/) | The in-game recipe editor and its list of editable recipes |
| [Mod metadata](mod.properties) | Version, license, and the `orionstech` namespace |

## Migrate an existing world

**Back up the world before opening it.** Orion's Tech remaps legacy `kmutliblock:` hatches, buses, coils, controllers, and their items to `orionstech:` as chunks and inventories load. The old SHV, CHV, and PLV tiers map to EV, IV, and LuV respectively. If a previous save already replaced a hatch with air, restore a backup that still contains its data.

To migrate Spaced Core dimension folders and IDs in world data packs, stop the game and server. Run the [migration tool](tools/world-migration/MigrateIntegratedWorld.py) from the repository root with Python 3.9 or later. Choose a new destination outside the original world folder.

```sh
python tools/world-migration/MigrateIntegratedWorld.py "D:/Minecraft/saves/Old World" "D:/Minecraft/saves/Migrated World"
```

The tool works on a copy. It updates explicit IDs in chunks, entities, player data, saved data, and data packs. If it encounters unsupported chunk compression or a path conflict, it reports the error and discards the temporary copy.

For scripts stored outside the world, run the tool separately with `--scripts` and the source and destination script directories. Review any IDs assembled at runtime. Open the converted world with Orion's Tech and its required dependencies.

## Steam furnace regression check

Use a disposable copy of a development world with a steam furnace near the player. Place it in `neoforge-1.21.1/run/client/saves/OrionFurnaceVerification` and run the following command from the repository root after building.

```powershell
.\dev.ps1 neoforge runClient -PverifyFurnace -x createMinecraftArtifacts
```

The check runs only in the named world. It sets the inputs to one iron ingot and two coal. Look for `FURNACE_VERIFY` in the log. Add `-PverifyFurnaceInternal` to replace the output buses with refractory bricks in the copy and test the internal output slot.

## License

Orion's Tech is licensed under the [GNU General Public License, version 3 or later](LICENSE). The [Grid Engineering MIT notice](neoforge-1.21.1/src/main/resources/META-INF/licenses/Grid-Engineering-MIT.txt) covers code incorporated from Grid Engineering.

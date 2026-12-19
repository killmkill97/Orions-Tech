package dev.oriontech.neoforge.disassembler;

import net.minecraft.world.entity.player.Player;

public record DisassemblerSettings(boolean mining, boolean disassembly, Drops drops) {
    public enum Drops { NORMAL, SILK, PRESERVE }
    public enum Action { MINING, DISASSEMBLY, SILK, PRESERVE, GUI }

    public static final String KEY = "orionstech:disassembler_settings";
    public static final DisassemblerSettings DEFAULT = new DisassemblerSettings(true, true, Drops.NORMAL);

    public boolean enabled(Action action) {
        return switch (action) {
            case MINING -> mining;
            case DISASSEMBLY -> disassembly;
            case SILK -> drops == Drops.SILK;
            case PRESERVE -> drops == Drops.PRESERVE;
            case GUI -> false;
        };
    }

    public DisassemblerSettings toggle(Action action) {
        return switch (action) {
            case MINING -> new DisassemblerSettings(!mining, disassembly, drops);
            case DISASSEMBLY -> new DisassemblerSettings(mining, !disassembly, drops);
            case SILK -> new DisassemblerSettings(mining, disassembly, drops == Drops.SILK ? Drops.NORMAL : Drops.SILK);
            case PRESERVE -> new DisassemblerSettings(mining, disassembly, drops == Drops.PRESERVE ? Drops.NORMAL : Drops.PRESERVE);
            case GUI -> this;
        };
    }

    public int flags() {
        return (mining ? 1 : 0) | (disassembly ? 2 : 0) | (drops == Drops.SILK ? 4 : drops == Drops.PRESERVE ? 8 : 0);
    }

    public static DisassemblerSettings decode(int flags) {
        return new DisassemblerSettings((flags & 1) != 0, (flags & 2) != 0, switch (flags & 12) {
            case 4 -> Drops.SILK;
            case 8 -> Drops.PRESERVE;
            default -> Drops.NORMAL;
        });
    }

    public static DisassemblerSettings read(Player player) {
        var data = player.getPersistentData();
        return data.contains(KEY) ? decode(data.getByte(KEY)) : DEFAULT;
    }

    public void save(Player player) {
        player.getPersistentData().putByte(KEY, (byte)flags());
    }
}

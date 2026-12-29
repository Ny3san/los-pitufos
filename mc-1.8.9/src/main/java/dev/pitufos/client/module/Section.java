package dev.pitufos.client.module;

import java.util.Set;

/** The filters above the lists of the second menu, in order. Only where a module is shown: its {@link Category} stays its folder. */
public enum Section {
    COMBAT("Combat"), SPEAR_MACE("Spear Mace"), EXPLOSIVES("Explosives"), BEDWARS("BedWars"), HG("HG / SkyWars"), MOVEMENT("Movement"), MISC("Misc"),
    VISUAL("Visual"), HUD("HUD"), COSMETICS("Cosmetics"), BLATANT("Blatant"), DRDONUT("DrDonut");

    private static final Set<String> BLATANT_NAMES = Set.of("SilentAura", "Fly", "AirStuck", "NoFall", "SpeedMine");
    private static final Set<String> HUD_NAMES = Set.of("Custom Crosshair", "Module List", "Durability Numbers");

    public final String label;
    Section(String label) { this.label = label; }

    public static Section of(Module m) {
        if (BLATANT_NAMES.contains(m.name)) return BLATANT;
        if (HUD_NAMES.contains(m.name)) return HUD;
        return switch (m.group) {
            case "Spear x Mace" -> SPEAR_MACE;
            case "Crystal", "Cart" -> EXPLOSIVES;
            case "BedWars" -> BEDWARS;
            case "HG / SkyWars" -> HG;
            case "Appearance" -> COSMETICS;
            default -> valueOf(m.category.name());
        };
    }
}

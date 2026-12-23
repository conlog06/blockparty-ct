package de.crafterteam.blockparty.game;

import org.bukkit.Material;

/** Die Farben der Tanzfläche. */
public enum FloorColor {
    WHITE("Weiß", "#f2f2f2", Material.WHITE_CONCRETE),
    ORANGE("Orange", "#f9801d", Material.ORANGE_CONCRETE),
    MAGENTA("Magenta", "#c74ebd", Material.MAGENTA_CONCRETE),
    LIGHT_BLUE("Hellblau", "#3ab3da", Material.LIGHT_BLUE_CONCRETE),
    YELLOW("Gelb", "#fed83d", Material.YELLOW_CONCRETE),
    LIME("Hellgrün", "#80c71f", Material.LIME_CONCRETE),
    PINK("Rosa", "#f38baa", Material.PINK_CONCRETE),
    GRAY("Grau", "#6b7073", Material.GRAY_CONCRETE),
    LIGHT_GRAY("Hellgrau", "#aeaea5", Material.LIGHT_GRAY_CONCRETE),
    CYAN("Türkis", "#169c9c", Material.CYAN_CONCRETE),
    PURPLE("Lila", "#8932b8", Material.PURPLE_CONCRETE),
    BLUE("Blau", "#4a55d6", Material.BLUE_CONCRETE),
    BROWN("Braun", "#835432", Material.BROWN_CONCRETE),
    GREEN("Grün", "#5e7c16", Material.GREEN_CONCRETE),
    RED("Rot", "#d83a32", Material.RED_CONCRETE),
    BLACK("Schwarz", "#3a3a3f", Material.BLACK_CONCRETE);

    public final String display;
    public final String hex;
    public final Material material;

    FloorColor(String display, String hex, Material material) {
        this.display = display;
        this.hex = hex;
        this.material = material;
    }

    /** Farbname in seiner Farbe (MiniMessage). */
    public String tag() {
        return "<" + hex + "><bold>" + display + "</bold></" + hex + ">";
    }

    public static FloorColor of(Material material) {
        for (FloorColor c : values()) if (c.material == material) return c;
        return null;
    }
}

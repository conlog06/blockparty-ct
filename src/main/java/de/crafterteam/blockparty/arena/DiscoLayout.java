package de.crafterteam.blockparty.arena;

import java.util.ArrayList;
import java.util.List;

/**
 * Bauplan der Disco-Halle rund um eine Tanzfläche: LED-Wand, DJ-Pult, Boxentürme, Tribünen, Bar, Discokugel.
 * Kennt keine Bukkit-Klassen; Blöcke werden als Blockdaten-Text ausgegeben.
 */
public final class DiscoLayout {
    @FunctionalInterface
    public interface Sink {
        void set(int x, int y, int z, String block);
    }

    /** Ein farbiges Licht, das die Lichtshow umfärbt. a/b = Position innerhalb der Gruppe. */
    public record Pixel(int x, int y, int z, int a, int b) {}

    /** Höhe der Decke über der Tanzfläche. */
    public static final int HEIGHT = 19;
    /** Tiefe des Schachts unter der Tanzfläche. */
    public static final int PIT = 8;
    private static final int SIDE = 11, NORTH = 13, SOUTH = 10;

    /** Tanzfläche */
    private final int x1, x2, z1, z2, y;
    /** Innenraum der Halle */
    private final int hx1, hx2, hz1, hz2;
    private final int cx, cz;
    public final int ledWidth;
    public final int ledHeight = 9;

    private final List<Pixel> led = new ArrayList<>();
    private final List<Pixel> neon = new ArrayList<>();
    private final List<Pixel> ring = new ArrayList<>();

    public DiscoLayout(int minX, int maxX, int minZ, int maxZ, int floorY) {
        x1 = minX;
        x2 = maxX;
        z1 = minZ;
        z2 = maxZ;
        y = floorY;
        hx1 = x1 - SIDE;
        hx2 = x2 + SIDE;
        hz1 = z1 - NORTH;
        hz2 = z2 + SOUTH;
        cx = Math.floorDiv(x1 + x2 + 1, 2);
        cz = Math.floorDiv(z1 + z2 + 1, 2);
        ledWidth = Math.min(24, (x2 - x1 + 1) / 2 * 2);
        for (int a = 0; a < ledWidth; a++)
            for (int b = 0; b < ledHeight; b++) led.add(new Pixel(cx - ledWidth / 2 + a, y + 6 + b, hz1, a, b));
        // Rand der Tanzfläche, einmal im Kreis
        int n = 0;
        for (int x = x1 - 1; x <= x2 + 1; x++) ring.add(new Pixel(x, y, z1 - 1, n++, 0));
        for (int z = z1; z <= z2 + 1; z++) ring.add(new Pixel(x2 + 1, y, z, n++, 0));
        for (int x = x2; x >= x1 - 1; x--) ring.add(new Pixel(x, y, z2 + 1, n++, 0));
        for (int z = z2; z >= z1; z--) ring.add(new Pixel(x1 - 1, y, z, n++, 0));
        // Neonröhren an den Wänden
        n = 0;
        for (int z = hz1 + 3; z <= hz2 - 2; z += 6, n++) {
            for (int h = 5; h <= HEIGHT - 3; h++) {
                neon.add(new Pixel(hx1 - 1, y + h, z, n, h));
                neon.add(new Pixel(hx2 + 1, y + h, z, n, h));
            }
        }
        for (int x = hx1 + 3; x <= hx2 - 2; x += 6, n++)
            for (int h = 8; h <= HEIGHT - 3; h++) neon.add(new Pixel(x, y + h, hz2 + 1, n, h));
    }

    public List<Pixel> led() {
        return led;
    }

    public List<Pixel> neon() {
        return neon;
    }

    public List<Pixel> ring() {
        return ring;
    }

    /** Mitte der Discokugel (x, y, z). */
    public double[] ball() {
        return new double[]{cx, y + HEIGHT - 5.5, cz};
    }

    /** Kleinste und größte Ecke des ganzen Gebäudes. */
    public int[] bounds() {
        return new int[]{hx1 - 2, y - PIT, hz1 - 2, hx2 + 2, y + HEIGHT, hz2 + 2};
    }

    private boolean dance(int x, int z) {
        return x >= x1 && x <= x2 && z >= z1 && z <= z2;
    }

    private boolean frame(int x, int z) {
        return !dance(x, z) && x >= x1 - 1 && x <= x2 + 1 && z >= z1 - 1 && z <= z2 + 1;
    }

    /** Gibt alle Blöcke aus. Die Tanzfläche selbst malt das Spiel. */
    public void build(Sink s) {
        shell(s);
        pit(s);
        stage(s);
        stands(s, true);
        stands(s, false);
        bar(s);
        ceiling(s);
        lights(s);
    }

    private void shell(Sink s) {
        for (int x = hx1 - 1; x <= hx2 + 1; x++) {
            for (int z = hz1 - 1; z <= hz2 + 1; z++) {
                boolean wall = x < hx1 || x > hx2 || z < hz1 || z > hz2;
                if (!dance(x, z) && !frame(x, z)) s.set(x, y, z, Math.floorMod(x + z, 2) == 0 ? "polished_deepslate" : "deepslate_tiles");
                s.set(x, y + HEIGHT, z, "black_concrete");
                if (!wall) continue;
                for (int h = 1; h < HEIGHT; h++) {
                    String block = h <= 3 ? "polished_blackstone_bricks" : h == 4 || h == HEIGHT - 2 ? "purpur_block" : "black_concrete";
                    s.set(x, y + h, z, block);
                }
            }
        }
        for (Pixel p : neon) {
            s.set(p.x, p.y, p.z, "magenta_stained_glass");
            int ox = p.x < hx1 ? -1 : p.x > hx2 ? 1 : 0;
            s.set(p.x + ox, p.y, p.z + (ox == 0 ? 1 : 0), "sea_lantern");
        }
    }

    private void pit(Sink s) {
        for (Pixel p : ring) {
            s.set(p.x, p.y, p.z, "magenta_stained_glass");
            s.set(p.x, y - 1, p.z, "sea_lantern");
            for (int d = 2; d <= PIT; d++) s.set(p.x, y - d, p.z, "polished_blackstone_bricks");
            // unsichtbare Bande: man fällt nur durch Löcher im Boden
            for (int h = 1; h <= 6; h++) s.set(p.x, y + h, p.z, "barrier");
        }
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                s.set(x, y - PIT, z, Math.floorMod(x, 4) == 1 && Math.floorMod(z, 4) == 1 ? "pearlescent_froglight" : "crying_obsidian");
    }

    private void stage(Sink s) {
        int half = ledWidth / 2 + 4, front = z1 - 5;
        for (int x = cx - half; x < cx + half; x++) {
            for (int z = hz1; z <= front; z++) {
                s.set(x, y + 1, z, "polished_blackstone");
                s.set(x, y + 2, z, z == front ? "purpur_block" : "black_concrete");
            }
            if (Math.floorMod(x - cx, 3) == 1) s.set(x, y + 1, front, "pearlescent_froglight");
        }
        // Treppen an beiden Seiten
        for (int z = front - 3; z < front; z++) {
            s.set(cx - half - 2, y + 1, z, "polished_blackstone_stairs[facing=east]");
            s.set(cx - half - 1, y + 1, z, "polished_blackstone");
            s.set(cx - half - 1, y + 2, z, "polished_blackstone_stairs[facing=east]");
            s.set(cx + half + 1, y + 1, z, "polished_blackstone_stairs[facing=west]");
            s.set(cx + half, y + 1, z, "polished_blackstone");
            s.set(cx + half, y + 2, z, "polished_blackstone_stairs[facing=west]");
        }
        // LED-Wand mit Rahmen
        int wall = ledWidth / 2;
        for (int x = cx - wall - 1; x <= cx + wall; x++) {
            s.set(x, y + 5, hz1, "polished_blackstone");
            s.set(x, y + 6 + ledHeight, hz1, "polished_blackstone");
        }
        for (int h = 5; h <= 6 + ledHeight; h++) {
            s.set(cx - wall - 1, y + h, hz1, "polished_blackstone");
            s.set(cx + wall, y + h, hz1, "polished_blackstone");
        }
        for (Pixel p : led) {
            s.set(p.x, p.y, p.z, "black_stained_glass");
            s.set(p.x, p.y, p.z - 1, "sea_lantern");
        }
        // DJ-Pult
        String[] top = {"black_carpet", "daylight_detector", "comparator[facing=south]", "repeater[facing=south]", "comparator[facing=south]", "daylight_detector", "black_carpet"};
        int booth = front - 3;
        for (int i = 0; i < 7; i++) {
            int x = cx - 3 + i;
            s.set(x, y + 3, booth, i == 1 || i == 5 ? "jukebox" : "smooth_quartz");
            s.set(x, y + 4, booth, top[i]);
            s.set(x, y + 3, booth + 1, i % 2 == 0 ? "pearlescent_froglight" : "purple_concrete");
        }
        s.set(cx - 4, y + 3, booth, "smooth_quartz");
        s.set(cx + 4, y + 3, booth, "smooth_quartz");
        s.set(cx - 4, y + 3, booth - 1, "smooth_quartz");
        s.set(cx + 4, y + 3, booth - 1, "smooth_quartz");
        // Boxentürme
        for (int side = -1; side <= 1; side += 2) {
            int mid = side < 0 ? cx - half + 1 : cx + half - 2;
            for (int x = mid - 1; x <= mid + 1; x++)
                for (int z = front - 3; z < front; z++)
                    for (int h = 3; h <= 8; h++) {
                        boolean cone = z == front - 1 && x == mid && h != 5 && h != 8;
                        s.set(x, y + h, z, cone ? "chiseled_polished_blackstone" : h == 5 ? "gray_concrete" : "black_wool");
                    }
        }
    }

    private void stands(Sink s, boolean west) {
        int sign = west ? -1 : 1, edge = west ? x1 : x2;
        String facing = west ? "west" : "east";
        for (int z = z1 + 1; z < z2; z++) {
            boolean aisle = z == cz || z == cz - 1;
            for (int row = 0; row < 3; row++) {
                int seat = edge + sign * (5 + row * 2);
                for (int h = 1; h <= row; h++) s.set(seat, y + h, z, "polished_blackstone_bricks");
                s.set(seat, y + row + 1, z, (aisle ? "polished_blackstone_stairs" : "purpur_stairs") + "[facing=" + facing + "]");
                int last = row == 2 ? 2 : 1;
                for (int back = 1; back <= last; back++)
                    for (int h = 1; h <= row + 1; h++)
                        s.set(seat + sign * back, y + h, z, h == row + 1 ? "polished_blackstone" : "polished_blackstone_bricks");
            }
            // leuchtende Kante vor der ersten Reihe
            if (!aisle && Math.floorMod(z - cz, 3) == 0) s.set(edge + sign * 4, y, z, "pearlescent_froglight");
        }
    }

    private void bar(Sink s) {
        int len = Math.min(9, (x2 - x1 + 1) / 2 - 2), counter = z2 + 6;
        String[] shelf = {"red_nether_bricks", "barrel[facing=north]", "chiseled_bookshelf[facing=north]", "barrel[facing=north]"};
        for (int x = cx - len; x < cx + len; x++) {
            int i = x - cx + len;
            s.set(x, y + 1, counter, i % 4 == 2 ? "pearlescent_froglight" : "polished_blackstone_bricks");
            s.set(x, y + 2, counter, "smooth_quartz_slab[type=bottom]");
            if (i % 3 == 1) s.set(x, y + 1, counter - 2, "purpur_slab[type=bottom]");
            for (int h = 1; h <= 4; h++)
                s.set(x, y + h, hz2, h == 4 ? "purpur_slab[type=bottom]" : i % 5 == 0 ? "shroomlight" : shelf[(i + h) % shelf.length]);
        }
        // Sitzecken links und rechts der Bar
        for (int side = -1; side <= 1; side += 2) {
            int wall = side < 0 ? hx1 : hx2;
            String to = side < 0 ? "west" : "east";
            for (int z = z2 + 3; z <= hz2 - 1; z++) s.set(wall, y + 1, z, "cherry_stairs[facing=" + to + "]");
            for (int d = 1; d <= 4; d++) s.set(wall - side * d, y + 1, hz2, "cherry_stairs[facing=south]");
            s.set(wall, y + 1, hz2, "potted_azalea_bush");
            s.set(wall - side * 2, y + 1, hz2 - 3, "cherry_fence");
            s.set(wall - side * 2, y + 2, hz2 - 3, "pink_carpet");
        }
    }

    private void ceiling(Sink s) {
        int top = y + HEIGHT;
        // Sternenhimmel
        for (int x = hx1; x <= hx2; x++)
            for (int z = hz1; z <= hz2; z++)
                if (Math.floorMod(x * 73 + z * 151 + x * z * 7, 41) == 0) s.set(x, top - 1, z, "end_rod[facing=down]");
        // Traversen mit Scheinwerfern, an Ketten aufgehängt
        int tx1 = x1 + 2, tx2 = x2 - 2, tz1 = z1 + 2, tz2 = z2 - 2;
        String[] lamps = {"pearlescent_froglight", "ochre_froglight", "verdant_froglight"};
        for (int t = top - 4; t <= top - 3; t++) {
            for (int x = tx1; x <= tx2; x++) {
                s.set(x, t, tz1, "iron_bars[east=true,west=true]");
                s.set(x, t, tz2, "iron_bars[east=true,west=true]");
            }
            for (int z = tz1; z <= tz2; z++) {
                s.set(tx1, t, z, "iron_bars[north=true,south=true]");
                s.set(tx2, t, z, "iron_bars[north=true,south=true]");
            }
        }
        int n = 0;
        for (int x = tx1; x <= tx2; x += 4, n++) {
            s.set(x, top - 5, tz1, lamps[n % 3]);
            s.set(x, top - 5, tz2, lamps[(n + 1) % 3]);
        }
        for (int z = tz1 + 4; z < tz2; z += 4, n++) {
            s.set(tx1, top - 5, z, lamps[n % 3]);
            s.set(tx2, top - 5, z, lamps[(n + 1) % 3]);
        }
        for (int x : new int[]{tx1, tx2})
            for (int z : new int[]{tz1, tz2})
                for (int t = top - 2; t < top; t++) s.set(x, t, z, "iron_chain[axis=y]");
        // Discokugel
        int by = top - 6;
        double r = x2 - x1 >= 19 ? 3.0 : 2.0;
        for (int x = -3; x <= 2; x++)
            for (int h = -3; h <= 2; h++)
                for (int z = -3; z <= 2; z++) {
                    double d = Math.sqrt((x + 0.5) * (x + 0.5) + (h + 0.5) * (h + 0.5) + (z + 0.5) * (z + 0.5));
                    if (d > r || d < r - 1.3) continue;
                    int k = Math.floorMod(x + h + z, 2) == 0 ? 0 : Math.floorMod(x - z + 2 * h, 3) == 0 ? 2 : 1;
                    s.set(cx + x, by + h, cz + z, k == 0 ? "iron_block" : k == 1 ? "light_blue_stained_glass" : "sea_lantern");
                }
        for (int t = by + (int) r; t < top; t++) s.set(cx, t, cz, "iron_chain[axis=y]");
    }

    /** Unsichtbare Lichtblöcke, damit Farben überall gut zu erkennen sind. */
    private void lights(Sink s) {
        for (int x = x1 + 1; x <= x2; x += 4)
            for (int z = z1 + 1; z <= z2; z += 4) s.set(x, y + 4, z, "light[level=15]");
        for (int z = z1; z <= z2; z += 6) {
            s.set(x1 - 3, y + 5, z, "light[level=12]");
            s.set(x2 + 3, y + 5, z, "light[level=12]");
        }
        for (int x = hx1 + 4; x <= hx2 - 3; x += 6) s.set(x, y + 5, z2 + 4, "light[level=12]");
    }

    // ---------------------------------------------------------------- Lichtshow

    public enum Mode { IDLE, DANCE, FIND, CLEAR, WIN }

    private static final String[] RAINBOW = {"red", "orange", "yellow", "lime", "cyan", "light_blue", "blue", "purple", "magenta", "pink"};
    private static final String[] GOLD = {"yellow", "orange", "white", "orange"};

    /**
     * Farbe eines Lichts in einem Schritt der Show. Die LED-Wand zeigt beim Tanzen einen Equalizer,
     * beim Suchen die angesagte Farbe und beim Abräumen Rot.
     */
    public static String color(Mode mode, int group, Pixel p, int step, String target) {
        switch (mode) {
            case FIND -> {
                return target;
            }
            case CLEAR -> {
                return "red";
            }
            case WIN -> {
                return GOLD[Math.floorMod((group == 0 ? p.a + p.b : p.a) / 2 + step, GOLD.length)];
            }
            default -> {
            }
        }
        if (group == 1) return RAINBOW[Math.floorMod(p.a + step, RAINBOW.length)];
        if (group == 2) return RAINBOW[Math.floorMod(p.a / 4 - step, RAINBOW.length)];
        if (mode == Mode.IDLE) return RAINBOW[Math.floorMod((p.a + p.b) / 3 - step, RAINBOW.length)];
        int bar = p.a / 2;
        double wave = Math.sin(step * 1.3 + bar * 0.9) + Math.sin(step * 0.7 - bar * 1.7);
        int height = (int) Math.round(4.5 + wave * 2);
        return p.b < height ? RAINBOW[Math.floorMod(bar, RAINBOW.length)] : "black";
    }
}

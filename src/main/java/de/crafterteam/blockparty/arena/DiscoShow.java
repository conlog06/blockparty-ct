package de.crafterteam.blockparty.arena;

import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Lichtshow einer Disco-Arena: färbt LED-Wand, Neonröhren und Bodenrand um, dazu Lichtstrahlen der Discokugel. */
public class DiscoShow {
    private static final Color[] BEAMS = {Color.FUCHSIA, Color.AQUA, Color.YELLOW, Color.LIME, Color.ORANGE, Color.PURPLE};
    private static final Map<String, Material> GLASS = new HashMap<>();

    private final Arena arena;
    private final DiscoLayout layout;
    private final List<List<DiscoLayout.Pixel>> groups;
    private final String[][] shown;
    private DiscoLayout.Mode mode;
    private String target;
    private int ticks;
    private int step;

    public DiscoShow(Arena arena) {
        this.arena = arena;
        this.layout = arena.layout();
        this.groups = List.of(layout.led(), layout.neon(), layout.ring());
        this.shown = new String[groups.size()][];
        for (int g = 0; g < shown.length; g++) shown[g] = new String[groups.get(g).size()];
    }

    private static Material glass(String color) {
        return GLASS.computeIfAbsent(color, c -> Material.valueOf(c.toUpperCase(Locale.ROOT) + "_STAINED_GLASS"));
    }

    /**
     * @param target Farbname wie "lime" (nur beim Suchen)
     * @param passed vergangene Ticks seit dem letzten Aufruf
     */
    public void tick(DiscoLayout.Mode mode, String target, int passed, boolean beams) {
        World w = arena.world();
        if (w == null || w.getPlayers().isEmpty()) return;
        boolean changed = mode != this.mode || (target != null && !target.equals(this.target));
        this.mode = mode;
        this.target = target;
        ticks += passed;
        // höchstens zwei Wechsel pro Sekunde, damit nichts flackert
        int speed = mode == DiscoLayout.Mode.IDLE ? 20 : 10;
        if (changed || ticks % speed < passed) {
            step++;
            paint(w);
        }
        if (beams && ticks % 4 < passed && mode != DiscoLayout.Mode.FIND && mode != DiscoLayout.Mode.CLEAR) beams(w);
    }

    private void paint(World w) {
        for (int g = 0; g < groups.size(); g++) {
            List<DiscoLayout.Pixel> pixels = groups.get(g);
            for (int i = 0; i < pixels.size(); i++) {
                DiscoLayout.Pixel p = pixels.get(i);
                String color = DiscoLayout.color(mode, g, p, step, target);
                if (color.equals(shown[g][i])) continue;
                shown[g][i] = color;
                w.getBlockAt(p.x(), p.y(), p.z()).setType(glass(color), false);
            }
        }
    }

    private void beams(World w) {
        double[] ball = layout.ball();
        double reach = Math.min(arena.width(), arena.depth()) / 2.0 - 1;
        for (int i = 0; i < BEAMS.length; i++) {
            double angle = ticks * 0.025 + i * Math.PI * 2 / BEAMS.length;
            double r = reach * (0.65 + 0.3 * Math.sin(ticks * 0.02 + i));
            double dx = Math.cos(angle) * r, dz = Math.sin(angle) * r, dy = arena.floorY() + 1.1 - ball[1];
            Particle.DustOptions dust = new Particle.DustOptions(BEAMS[i], 1.1f);
            for (double t = 0.3; t <= 1.0; t += 0.07)
                w.spawnParticle(Particle.DUST, ball[0] + dx * t, ball[1] + dy * t, ball[2] + dz * t, 1, 0, 0, 0, 0, dust);
        }
    }
}

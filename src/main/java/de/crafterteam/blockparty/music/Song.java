package de.crafterteam.blockparty.music;

import org.bukkit.Sound;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Ein Notenblock-Stück. Alle Stücke werden aus Tonart, Akkordfolge und Rhythmus erzeugt –
 * eigene Party-Beats, keine nachgespielten Lieder.
 */
public class Song {
    public record Hit(Sound sound, float pitch, float volume) {}

    public final String name;
    public final int ticksPerStep;
    /** Jeder Schritt ist eine Sechzehntelnote mit beliebig vielen Tönen. */
    public final List<List<Hit>> steps = new ArrayList<>();

    private Song(String name, int ticksPerStep) {
        this.name = name;
        this.ticksPerStep = ticksPerStep;
    }

    private static float pitch(int note) {
        return (float) Math.pow(2, (Math.max(0, Math.min(24, note)) - 12) / 12.0);
    }

    private static final int[] MINOR = {0, 3, 5, 7, 10};
    private static final int[] MAJOR = {0, 2, 4, 7, 9};
    private static final int[][] MINOR_CHORDS = {{0, 8, 3, 10}, {0, 5, 8, 7}, {0, 10, 8, 7}, {0, 3, 10, 5}};
    private static final int[][] MAJOR_CHORDS = {{0, 7, 9, 5}, {0, 5, 7, 5}, {0, 9, 5, 7}, {0, 4, 5, 7}};
    private static final Sound[] LEADS = {Sound.BLOCK_NOTE_BLOCK_PLING, Sound.BLOCK_NOTE_BLOCK_BIT, Sound.BLOCK_NOTE_BLOCK_HARP,
            Sound.BLOCK_NOTE_BLOCK_XYLOPHONE, Sound.BLOCK_NOTE_BLOCK_CHIME, Sound.BLOCK_NOTE_BLOCK_GUITAR};

    /** Erzeugt ein Stück; derselbe Name ergibt immer dasselbe Stück. */
    public static Song generate(String name) {
        Random rnd = new Random(name.hashCode() * 31L + 7);
        boolean minor = rnd.nextInt(3) != 0;
        int[] scale = minor ? MINOR : MAJOR;
        int[] chords = (minor ? MINOR_CHORDS : MAJOR_CHORDS)[rnd.nextInt(4)];
        int root = rnd.nextInt(7);
        Sound lead = LEADS[rnd.nextInt(LEADS.length)];
        boolean fourOnFloor = rnd.nextBoolean();
        Song song = new Song(name, rnd.nextInt(3) == 0 ? 3 : 2);

        // Motiv für einen Takt: 16 Schritte, -1 = Pause, sonst Stufe der Tonleiter
        int[] motif = new int[16];
        int degree = rnd.nextInt(scale.length);
        for (int i = 0; i < 16; i++) {
            boolean play = i % 4 == 0 ? rnd.nextInt(5) != 0 : i % 2 == 0 ? rnd.nextInt(3) != 0 : rnd.nextInt(4) == 0;
            if (!play) {
                motif[i] = -1;
                continue;
            }
            degree = Math.floorMod(degree + rnd.nextInt(5) - 2, scale.length * 2);
            motif[i] = degree;
        }
        int[] variation = motif.clone();
        for (int i = 8; i < 16; i++) if (rnd.nextBoolean()) variation[i] = rnd.nextInt(3) == 0 ? -1 : rnd.nextInt(scale.length * 2);
        int[] bassRhythm = {1, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1, 0, 0, 1, 0};

        for (int bar = 0; bar < 8; bar++) {
            int chord = chords[bar % 4];
            int[] line = bar % 4 == 3 ? variation : motif;
            for (int i = 0; i < 16; i++) {
                List<Hit> step = new ArrayList<>();
                // Schlagzeug
                if (fourOnFloor ? i % 4 == 0 : (i == 0 || i == 10)) step.add(new Hit(Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 0.8f, 0.9f));
                if (i == 4 || i == 12) step.add(new Hit(Sound.BLOCK_NOTE_BLOCK_SNARE, 1.1f, 0.7f));
                if (i % 2 == 0 && (bar >= 2 || i % 4 == 2)) step.add(new Hit(Sound.BLOCK_NOTE_BLOCK_HAT, 1.4f, 0.35f));
                // Bass auf dem Grundton des Akkords
                if (bassRhythm[i] == 1) step.add(new Hit(Sound.BLOCK_NOTE_BLOCK_BASS, pitch(root + chord % 12), 0.8f));
                // Melodie
                if (line[i] >= 0 && bar >= 1) {
                    int note = 12 + root + chord % 12 > 20 ? root : 12 + root;
                    note += scale[line[i] % scale.length] + (line[i] >= scale.length ? 12 : 0);
                    step.add(new Hit(lead, pitch(Math.min(24, note)), 0.75f));
                }
                song.steps.add(step);
            }
        }
        return song;
    }
}

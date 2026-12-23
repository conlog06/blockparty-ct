package de.crafterteam.blockparty.game;

import java.util.List;
import java.util.Random;

/** Muster der Tanzfläche. Jedes Muster ordnet einer Zelle einen Schlüssel zu, der auf eine Farbe abgebildet wird. */
public enum FloorPattern {
    RANDOM, STRIPES_X, STRIPES_Z, CHECKERBOARD, CHECKERBOARD_2, ZONES, DIAGONAL, DIAGONAL_BACK,
    RINGS, BULLSEYE, CROSS, CORNERS, SNAKE, DIAMOND, NOISE, WAVES, PINWHEEL, CONFETTI;

    /** Muster, die nur wenige Felder der Zielfarbe haben – erst in späteren Runden. */
    public boolean hard() {
        return this == RANDOM || this == CONFETTI || this == CHECKERBOARD;
    }

    public FloorColor[][] generate(int w, int d, List<FloorColor> palette, Random rnd) {
        FloorColor[][] grid = new FloorColor[w][d];
        int n = palette.size();
        double cx = (w - 1) / 2.0, cz = (d - 1) / 2.0;
        int band = 2 + rnd.nextInt(3);
        int salt = rnd.nextInt(1000);
        for (int x = 0; x < w; x++) {
            for (int z = 0; z < d; z++) {
                int key = switch (this) {
                    case RANDOM -> rnd.nextInt(n);
                    case STRIPES_X -> x / band;
                    case STRIPES_Z -> z / band;
                    case CHECKERBOARD -> x + z;
                    case CHECKERBOARD_2 -> x / 2 + z / 2;
                    case ZONES -> hash(x / (band + 3), z / (band + 3), salt);
                    case DIAGONAL -> (x + z) / band;
                    case DIAGONAL_BACK -> (x - z + d) / band;
                    case RINGS -> Math.min(Math.min(x, w - 1 - x), Math.min(z, d - 1 - z)) / band;
                    case BULLSEYE -> (int) (Math.hypot(x - cx, z - cz) / band);
                    case CROSS -> Math.abs(x - cx) < band || Math.abs(z - cz) < band ? 0 : 1 + (x > cx ? 1 : 0) + (z > cz ? 2 : 0);
                    case CORNERS -> (x > cx ? 1 : 0) + (z > cz ? 2 : 0) + 4 * ((int) (Math.max(Math.abs(x - cx), Math.abs(z - cz)) / (band + 2)) % 2);
                    case SNAKE -> ((z / band) % 2 == 0 ? x : w - 1 - x) / (band + 1) + (z / band) * 3;
                    case DIAMOND -> (int) ((Math.abs(x - cx) + Math.abs(z - cz)) / band);
                    case NOISE -> hash(x / 3, z / 3, salt);
                    case WAVES -> (int) ((x + Math.sin(z / 2.5) * 3 + 100) / band);
                    case PINWHEEL -> (int) ((Math.atan2(z - cz, x - cx) + Math.PI) / (2 * Math.PI) * n * 2) + (Math.hypot(x - cx, z - cz) < band + 1 ? 1 : 0);
                    case CONFETTI -> rnd.nextInt(4) == 0 ? rnd.nextInt(n) : hash(x / 4, z / 4, salt);
                };
                grid[x][z] = palette.get(Math.floorMod(key, n));
            }
        }
        return grid;
    }

    private static int hash(int a, int b, int salt) {
        int h = a * 73856093 ^ b * 19349663 ^ salt * 83492791;
        return (h ^ (h >>> 13)) & 0x7fffffff;
    }
}

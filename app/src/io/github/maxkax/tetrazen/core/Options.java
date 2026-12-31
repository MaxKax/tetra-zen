package io.github.maxkax.tetrazen.core;

/** Settings that affect the game. noGravity and level (the speed) only apply to Zen. */
public final class Options {
    public boolean noGravity;
    public int level = 1, marathonLevel = 1;

    /** Multiple of the fall speed, 0 = straight to the floor. */
    public int softDrop = 20;

    public int pauseMs = 100, das = 167, arr = 33;

    static final int SIZE_ALL = 5;

    /** Names used in replays, in the order of values(). */
    static final String[] NAMES = {"startLevel", "softDrop", "delayMs", "das", "arr"};

    private static final int[] LIMITS = {20, 100, 2000, 2000, 2000};

    /** What a replay needs. Zen is not recorded. */
    int[] values() {
        return new int[] {marathonLevel, softDrop, pauseMs, das, arr};
    }

    void set(int i, int v) {
        if (i < 0 || i >= SIZE_ALL || v < (i == 0 ? 1 : 0) || v > LIMITS[i])
            throw new IllegalArgumentException("options");
        switch (i) {
            case 0:
                marathonLevel = v;
                break;
            case 1:
                softDrop = v;
                break;
            case 2:
                pauseMs = v;
                break;
            case 3:
                das = v;
                break;
            default:
                arr = v;
        }
    }

    static Options from(int[] w) {
        if (w.length != SIZE_ALL) throw new IllegalArgumentException("options");
        Options o = new Options();
        for (int i = 0; i < SIZE_ALL; i++) o.set(i, w[i]);
        return o;
    }

    Options copy() {
        Options o = from(values());
        o.noGravity = noGravity;
        o.level = level;
        return o;
    }
}

package io.github.maxkax.tetrazen.render;

/** Sounds with their file in res/raw and volume. Rotating and hold are silent on purpose. */
public final class Sounds {
    public static final int SILENT = -1,
            DROP = 0,
            CLEAR1 = 1,
            CLEAR4 = 4,
            PERFECT = 5,
            CORRECT = 6,
            WRONG = 7,
            SUCCESS = 8,
            LEVEL = 9,
            CHAIN = 10;

    /**
     * The melody rises this many steps during a chain, one octave in total, and then stays up
     * there.
     */
    public static final int STAGES = 5;

    public static final float[] VOLUME = {
        0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.4f, 0.3f, 0.5f, 0.5f, 0.2f
    };

    private Sounds() {}

    public static int lineClear(String title, int rows) {
        if (rows <= 0) return SILENT;
        return title.startsWith("PERFECT")
                ? PERFECT
                : title.contains("T-SPIN") ? CLEAR4 : CLEAR1 - 1 + Math.min(4, rows);
    }

    /** The longer one of both chains counts. */
    public static int stage(int combo, int b2bRun) {
        return Math.max(0, Math.min(STAGES, Math.max(combo, b2bRun)));
    }

    /** Volume for a slider position from 0 to 100, even to the ear. */
    public static float level01(int percent) {
        return (float) Math.pow(Math.max(0, Math.min(100, percent)) / 100.0, 1.5);
    }

    public static boolean isOn(Settings e, int what) {
        return what != SILENT
                && e.soundVolume > 0
                && (what == DROP
                        ? e.pieceSounds
                        : what <= PERFECT || what >= LEVEL ? e.clearSounds : e.trainingSounds);
    }
}

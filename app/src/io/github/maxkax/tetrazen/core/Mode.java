package io.github.maxkax.tetrazen.core;

public enum Mode {
    ZEN(0, 0),
    LINES40(40, 0),
    BLITZ(0, 120000),
    MARATHON(150, 0),
    TRAINING(0, 0),
    VS(0, 0);

    /** Lines to clear and time limit in ms, 0 = none. */
    public final int goalLines, timeLimitMs;

    Mode(int goalLines, int timeLimitMs) {
        this.goalLines = goalLines;
        this.timeLimitMs = timeLimitMs;
    }

    /** Blitz: total lines for the next level and seconds per row, same as tetr.io. */
    private static final int[] BLITZ_LINES = {
        3, 8, 15, 24, 35, 48, 63, 80, 99, 120, 144, 170, 198, 228
    };

    private static final double[] BLITZ_SPEED = {
        1.0, 0.643, 0.404, 0.249, 0.150, 0.0880, 0.0505, 0.0283, 0.0155, 0.00827, 0.00431, 0.00219,
        0.00108, 0.00052, 0.00024
    };

    /** Every moment counts in 40 Lines and Blitz, so they get a countdown. */
    public boolean isTimed() {
        return this == LINES40 || this == BLITZ;
    }

    public boolean isRecorded() {
        return this != ZEN && this != TRAINING;
    }

    /** Only rounds that reached the goal count in these modes. */
    public boolean needsGoal() {
        return isTimed();
    }

    static int blitzLevel(int rows) {
        int l = 1;
        for (int r : BLITZ_LINES) if (rows >= r) l++;
        return l;
    }

    double secondsPerRow(int level) {
        return this == BLITZ ? BLITZ_SPEED[level - 1] : Game.secondsPerRow(level);
    }
}

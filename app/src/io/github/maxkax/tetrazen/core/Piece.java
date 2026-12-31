package io.github.maxkax.tetrazen.core;

/**
 * Shapes and kick tables of SRS. x goes right, y goes up, origin is the bottom left of the rotation
 * box.
 */
public final class Piece {
    public static final int I = 0, J = 1, L = 2, O = 3, S = 4, T = 5, Z = 6;
    public static final String NAMES = "IJLOSTZ";

    /** Rotations: 0 spawn, 1 right (R), 2 upside down, 3 left (L). */
    private static final int[][][] CELLS = new int[7][4][];

    private static final int[][] SPAWN = {
        {0, 2, 1, 2, 2, 2, 3, 2},
        {0, 2, 0, 1, 1, 1, 2, 1},
        {2, 2, 0, 1, 1, 1, 2, 1},
        {1, 1, 2, 1, 1, 2, 2, 2},
        {1, 2, 2, 2, 0, 1, 1, 1},
        {1, 2, 0, 1, 1, 1, 2, 1},
        {0, 2, 1, 2, 1, 1, 2, 1}
    };

    static {
        for (int t = 0; t < 7; t++) {
            CELLS[t][0] = SPAWN[t];
            int n = t == I ? 4 : 3;
            for (int r = 1; r < 4; r++) {
                int[] old = CELLS[t][r - 1], turned = new int[8];
                for (int i = 0; i < 8; i += 2) {
                    turned[i] = t == O ? old[i] : old[i + 1];
                    turned[i + 1] = t == O ? old[i + 1] : n - 1 - old[i];
                }
                CELLS[t][r] = turned;
            }
        }
    }

    // [from][0 = clockwise, 1 = counterclockwise], five pairs (x, y)
    private static final int[][][] JLSTZ = {
        {{0, 0, -1, 0, -1, 1, 0, -2, -1, -2}, {0, 0, 1, 0, 1, 1, 0, -2, 1, -2}},
        {{0, 0, 1, 0, 1, -1, 0, 2, 1, 2}, {0, 0, 1, 0, 1, -1, 0, 2, 1, 2}},
        {{0, 0, 1, 0, 1, 1, 0, -2, 1, -2}, {0, 0, -1, 0, -1, 1, 0, -2, -1, -2}},
        {{0, 0, -1, 0, -1, -1, 0, 2, -1, 2}, {0, 0, -1, 0, -1, -1, 0, 2, -1, 2}}
    };
    private static final int[][][] KICK_I = {
        {{0, 0, -2, 0, 1, 0, -2, -1, 1, 2}, {0, 0, -1, 0, 2, 0, -1, 2, 2, -1}},
        {{0, 0, -1, 0, 2, 0, -1, 2, 2, -1}, {0, 0, 2, 0, -1, 0, 2, 1, -1, -2}},
        {{0, 0, 2, 0, -1, 0, 2, 1, -1, -2}, {0, 0, 1, 0, -2, 0, 1, -2, -2, 1}},
        {{0, 0, 1, 0, -2, 0, 1, -2, -2, 1}, {0, 0, -2, 0, 1, 0, -2, -1, 1, 2}}
    };
    private static final int[] NO_KICKS = {0, 0};

    private Piece() {}

    public static int[] cellsOf(int type, int rotation) {
        return CELLS[type][rotation];
    }

    public static int[] kicks(int type, int from, boolean clockwise) {
        if (type == O) return NO_KICKS;
        return (type == I ? KICK_I : JLSTZ)[from][clockwise ? 0 : 1];
    }

    /** All pieces spawn in column 4 (index 3), lowest row is 21 (index 20). */
    public static int startX() {
        return 3;
    }

    public static int startY(int type) {
        return type == I ? 18 : 19;
    }
}

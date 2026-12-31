package io.github.maxkax.tetrazen.core;

import java.util.Arrays;

/** 10 x 40 cells, 20 of them visible. 0 is empty, otherwise piece type + 1. */
public final class Board {
    public static final int WIDTH = 10, VISIBLE_ROWS = 20, HEIGHT = 40;

    /** Gray block without a type, already there in training. */
    public static final int PRESET = 8;

    final int[][] z = new int[HEIGHT][WIDTH];

    public int value(int x, int y) {
        return z[y][x];
    }

    public void set(int x, int y, int value) {
        z[y][x] = value;
    }

    public Board copy() {
        Board f = new Board();
        for (int y = 0; y < HEIGHT; y++) f.z[y] = z[y].clone();
        return f;
    }

    public boolean occupied(int x, int y) {
        return x < 0 || x >= WIDTH || y < 0 || (y < HEIGHT && z[y][x] != 0);
    }

    public boolean fits(int type, int rotation, int x, int y) {
        int[] c = Piece.cellsOf(type, rotation);
        for (int i = 0; i < 8; i += 2) if (occupied(x + c[i], y + c[i + 1])) return false;
        return true;
    }

    public void clear() {
        for (int[] r : z) Arrays.fill(r, 0);
    }

    public boolean empty() {
        for (int[] r : z) for (int v : r) if (v != 0) return false;
        return true;
    }

    /** Pushes in a gray row with one hole from below. */
    void raise(int hole) {
        int[] row = z[HEIGHT - 1];
        System.arraycopy(z, 0, z, 1, HEIGHT - 1);
        Arrays.fill(row, PRESET);
        row[hole] = 0;
        z[0] = row;
    }

    boolean anyRowFull() {
        for (int[] r : z) {
            boolean whole = true;
            for (int v : r) whole &= v != 0;
            if (whole) return true;
        }
        return false;
    }

    boolean grayRowFull() {
        for (int[] r : z) {
            boolean whole = true, gray = false;
            for (int v : r) {
                if (v == 0) {
                    whole = false;
                    break;
                }
                if (v == PRESET) gray = true;
            }
            if (whole && gray) return true;
        }
        return false;
    }

    /** Removes full rows and returns their numbers from bottom to top. */
    int[] clearFullRows() {
        int[] full = new int[4];
        int n = 0, target = 0;
        for (int y = 0; y < HEIGHT; y++) {
            boolean whole = true;
            for (int v : z[y])
                if (v == 0) {
                    whole = false;
                    break;
                }
            if (whole && n < 4) full[n++] = y;
            else {
                if (target != y) System.arraycopy(z[y], 0, z[target], 0, WIDTH);
                target++;
            }
        }
        for (; target < HEIGHT; target++) Arrays.fill(z[target], 0);
        return Arrays.copyOf(full, n);
    }
}

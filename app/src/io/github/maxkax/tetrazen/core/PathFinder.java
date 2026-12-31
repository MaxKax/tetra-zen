package io.github.maxkax.tetrazen.core;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

/** Uses the real rotation rules to find where a piece can get from its spawn position. */
public final class PathFinder {
    /** One cell down, all other steps are actions of Game. */
    public static final int DOWN = -1;

    private static final int[] STEPS = {
        Game.LEFT, Game.RIGHT, Game.ROTATE_CW, Game.ROTATE_CCW, DOWN
    };

    private PathFinder() {}

    /** kind: 0 = last shifted or fell, 1 = rotated, 2 = rotated with the last kick. */
    private interface Goal {
        boolean fits(int rotation, int x, int y, int kind);
    }

    /**
     * Shortest path to the target cells or null. rotating: the last action has to be a rotation.
     */
    public static List<Integer> pathTo(Board f, int type, int[] target, boolean rotating) {
        return search(
                f, type, (l, x, y, kind) -> (!rotating || kind > 0) && same(type, l, x, y, target));
    }

    private static List<Integer> search(Board f, int type, Goal end) {
        int x = Piece.startX(), y = Piece.startY(type);
        if (!f.fits(type, 0, x, y)) return null;
        if (f.fits(type, 0, x, y - 1)) y--;
        Map<Integer, int[]> from = new HashMap<>();
        ArrayDeque<Integer> q = new ArrayDeque<>();
        int start = code(0, x, y, 0);
        from.put(start, null);
        q.add(start);
        while (!q.isEmpty()) {
            int k = q.poll(),
                    l = k & 3,
                    px = (k >> 2 & 31) - 5,
                    py = (k >> 7 & 63) - 5,
                    kind = k >> 13;
            if (!f.fits(type, l, px, py - 1) && end.fits(l, px, py, kind)) {
                LinkedList<Integer> w = new LinkedList<>();
                for (int c = k; from.get(c) != null; c = from.get(c)[0]) w.addFirst(from.get(c)[1]);
                return w;
            }
            for (int a : STEPS) {
                int nl = l, nx = px, ny = py, newKind = 0;
                boolean ok = false;
                if (a == Game.ROTATE_CW || a == Game.ROTATE_CCW) {
                    int[] kickList = Piece.kicks(type, l, a == Game.ROTATE_CW);
                    nl = (l + (a == Game.ROTATE_CW ? 1 : 3)) % 4;
                    for (int i = 0; i < kickList.length && !ok; i += 2)
                        if (f.fits(type, nl, px + kickList[i], py + kickList[i + 1])) {
                            nx = px + kickList[i];
                            ny = py + kickList[i + 1];
                            newKind = i == 8 ? 2 : 1;
                            ok = true;
                        }
                } else {
                    if (a == DOWN) ny--;
                    else nx += a == Game.LEFT ? -1 : 1;
                    ok = f.fits(type, l, nx, ny);
                }
                int c = code(nl, nx, ny, newKind);
                if (ok && !from.containsKey(c)) {
                    from.put(c, new int[] {k, a});
                    q.add(c);
                }
            }
        }
        return null;
    }

    private static int code(int l, int x, int y, int kind) {
        return l | (x + 5) << 2 | (y + 5) << 7 | kind << 13;
    }

    private static boolean same(int type, int rotation, int x, int y, int[] target) {
        int[] c = Piece.cellsOf(type, rotation);
        for (int i = 0; i < 8; i += 2) {
            boolean present = false;
            for (int j = 0; j < 8; j += 2)
                present |= x + c[i] == target[j] && y + c[i + 1] == target[j + 1];
            if (!present) return false;
        }
        return true;
    }
}

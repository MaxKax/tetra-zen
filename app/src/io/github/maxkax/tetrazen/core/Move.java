package io.github.maxkax.tetrazen.core;

import java.util.ArrayList;
import java.util.List;

/** A placed piece with its path, so training can rewind it. */
public final class Move {
    public final Board previous;

    /** Type, rotation, x, y from spawning to locking, without gaps while falling. */
    public final List<int[]> path = new ArrayList<>();

    Move(Board board, List<int[]> rawPath) {
        previous = board.copy();
        int[] old = null;
        for (int[] s : rawPath) {
            if (old != null && old[0] == s[0] && old[1] == s[1] && old[2] == s[2])
                for (int y = old[3] - 1; y > s[3]; y--) path.add(new int[] {s[0], s[1], s[2], y});
            path.add(s);
            old = s;
        }
    }

    public int type() {
        return path.get(path.size() - 1)[0];
    }
}

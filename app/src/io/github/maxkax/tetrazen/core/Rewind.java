package io.github.maxkax.tetrazen.core;

import java.util.List;

/** Shows moves backwards: briefly the mistake, then the path back to where the piece appeared. */
public final class Rewind {
    private static final int HOLD_MS = 350, ONE_MOVE_MS = 1200, ALL_MOVES_MS = 3000;

    /** Oldest to newest. */
    private final List<Move> moves;

    public final int duration;

    Rewind(List<Move> moves) {
        this.moves = moves;
        duration =
                moves.isEmpty()
                        ? 0
                        : HOLD_MS + Math.min(ONE_MOVE_MS * moves.size(), ALL_MOVES_MS - HOLD_MS);
    }

    public int moveCount() {
        return moves.size();
    }

    /** Progress from 0 to the number of moves. */
    private double position(int ms) {
        return Math.min(
                moves.size() - 1e-6,
                Math.max(0, ms - HOLD_MS) / (double) (duration - HOLD_MS) * moves.size());
    }

    public Move move(int ms) {
        return moves.get(moves.size() - 1 - (int) position(ms));
    }

    /** Type, rotation, x, y of the piece at this moment. */
    public int[] piece(int ms) {
        List<int[]> w = move(ms).path;
        double s = position(ms);
        return w.get((int) Math.round((1 - (s - (int) s)) * (w.size() - 1)));
    }
}

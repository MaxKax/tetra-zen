package io.github.maxkax.tetrazen.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Runs and checks an exercise. Stage 1 shows and checks the place of every piece. Stage 2 shows no
 * places, but the shape still has to be exact at the end of each phase.
 */
public final class Training {
    public static final int SINGLE = 1, FROM_MEMORY = 2, STAGES = 2;
    public static final int NOTHING = 0,
            CORRECT = 1,
            WRONG = 2,
            PHASE_DONE = 3,
            STAGE_DONE = 4,
            HELP_DONE = 5;

    /** The template appears in stage 2 after this many failed attempts. */
    public static final int ATTEMPTS = 3;

    public final Lesson.Course course;
    public final int stage;
    private final Options opt;
    private Game game;
    private int phase, placed, error, attempts;
    private boolean help;

    /** The current piece was misplaced once already. */
    private boolean repeated;

    /** State at the start of the phase and after the last correct move. */
    private String initial, snapshot;

    private final List<Move> moves = new ArrayList<>();
    private Rewind rewind;

    public Training(Lesson.Course course, int stage, Options opt) {
        this.course = course;
        this.stage = stage;
        this.opt = opt;
        begin(0);
    }

    public Game game() {
        return game;
    }

    public int phase() {
        return phase;
    }

    public int error() {
        return error;
    }

    public Lesson.Phase currentPhase() {
        return course.phases.get(phase);
    }

    public boolean help() {
        return help;
    }

    public boolean isFullyBuilt() {
        return game.remaining() == 0;
    }

    /** What to show backwards after WRONG. */
    public Rewind rewind() {
        return rewind;
    }

    public void begin(int index) {
        phase = index;
        game = Game.exercise(opt, currentPhase().sequence(stage), currentPhase().start);
        game.patient = stage == SINGLE;
        placed = 0;
        repeated = false;
        initial = snapshot = game.toText();
        moves.clear();
    }

    public void next() {
        attempts = 0;
        begin(phase + 1);
    }

    /** The player restarts. Counts as a failed attempt if a piece was placed. */
    public void restartStage() {
        if (placed > 0) countAttempt();
        begin(phase);
    }

    /** After HELP_DONE: the whole stage again without a template. */
    public void withoutHelp() {
        help = false;
        attempts = 0;
        begin(0);
    }

    private void countAttempt() {
        if (stage != SINGLE && ++attempts >= ATTEMPTS) help = true;
    }

    /** Call after every step. After WRONG, game() is a new object. */
    public int check() {
        if (game.placed() == placed) return game.end() == Game.FULL ? goBack(true) : NOTHING;
        placed = game.placed();
        moves.add(game.lastMove());
        boolean lastOne = game.remaining() == 0;
        if (game.end() == Game.FULL) return goBack(stage != SINGLE);
        // Only the last piece may clear rows, otherwise the shape moves.
        boolean wrong =
                !(stage == SINGLE ? placementMatches() : insideShape())
                        || game.lastRows() > 0 && !lastOne;
        if (stage == SINGLE) {
            if (wrong || lastOne && !resultMatches()) return goBack(false);
        } else if (lastOne) {
            if (!resultMatches()) return goBack(!onlyLastWrong());
        } else if (wrong) {
            // If the build differs from the plan already, the piece may not fit anywhere anymore.
            boolean whole = repeated && !matchesTemplate(moves.get(moves.size() - 1).previous);
            goBack(whole);
            repeated = !whole;
            return WRONG;
        }
        repeated = false;
        snapshot = game.toText();
        if (!lastOne) return CORRECT;
        return phase + 1 < course.phases.size() ? PHASE_DONE : help ? HELP_DONE : STAGE_DONE;
    }

    /** Takes back the last move or the whole phase. */
    private int goBack(boolean whole) {
        error++;
        countAttempt();
        List<Move> undone = moves.subList(whole ? 0 : Math.max(0, moves.size() - 1), moves.size());
        rewind = new Rewind(new ArrayList<>(undone));
        undone.clear();
        if (whole) {
            snapshot = initial;
            repeated = false;
        }
        game = Game.fromText(Mode.TRAINING, snapshot, opt, new Random());
        game.patient = stage == SINGLE;
        game.instant();
        placed = game.placed();
        return WRONG;
    }

    /** Phase whose target cells should be shown, or null. */
    public Lesson.Phase template() {
        return stage == SINGLE || help && matchesTemplate(game.board) ? currentPhase() : null;
    }

    /**
     * The build still matches the template: nothing outside, and every place is either free or
     * filled.
     */
    private boolean matchesTemplate(Board f) {
        Lesson.Phase v = currentPhase();
        for (int y = 0; y < Board.HEIGHT; y++)
            for (int x = 0; x < Board.WIDTH; x++) {
                char c = pieceChar(v.target, x, y);
                boolean present = f.value(x, y) != 0;
                if (present && c == '.' || !present && c == '#') return false;
            }
        for (int type = 0; type < 7; type++) {
            int[] z = v.placements(type);
            int full = 0;
            for (int i = 0; z != null && i < 8; i += 2) if (f.value(z[i], z[i + 1]) != 0) full++;
            if (full % 4 != 0) return false;
        }
        return true;
    }

    private static char pieceChar(String[] rows, int x, int y) {
        return y < rows.length ? rows[rows.length - 1 - y].charAt(x) : '.';
    }

    private boolean placementMatches() {
        int[] expected = currentPhase().placements(game.lastType()), actual = game.lastPlacement();
        if (expected == null) return false;
        for (int i = 0; i < 8; i += 2) {
            boolean present = false;
            for (int j = 0; j < 8; j += 2)
                present |= expected[i] == actual[j] && expected[i + 1] == actual[j + 1];
            if (!present) return false;
        }
        return true;
    }

    private boolean insideShape() {
        int[] actual = game.lastPlacement();
        for (int i = 0; i < 8; i += 2)
            if (pieceChar(currentPhase().target, actual[i], actual[i + 1]) == '.') return false;
        return true;
    }

    private boolean resultMatches() {
        Lesson.Phase p = currentPhase();
        if (!p.clear.isEmpty() && !game.hasCleared(p.clear)) return false;
        String[] expected = p.after();
        for (int y = 0; y < Board.HEIGHT; y++)
            for (int x = 0; x < Board.WIDTH; x++)
                if (pieceChar(expected, x, y) != '.' != (game.board.value(x, y) != 0)) return false;
        return true;
    }

    /** Was everything right except the last piece, and can it still reach its place? */
    private boolean onlyLastWrong() {
        Lesson.Phase p = currentPhase();
        Move z = moves.get(moves.size() - 1);
        int[] placement = p.placements(z.type());
        if (placement == null) return false;
        char n = Piece.NAMES.charAt(z.type());
        for (int y = 0; y < Board.HEIGHT; y++)
            for (int x = 0; x < Board.WIDTH; x++) {
                char c = pieceChar(p.target, x, y);
                if ((c != '.' && c != n) != (z.previous.value(x, y) != 0)) return false;
            }
        boolean spin = p.clear.contains("T-SPIN");
        return (!spin || z.type() == Piece.T)
                && PathFinder.pathTo(z.previous, z.type(), placement, spin) != null;
    }
}

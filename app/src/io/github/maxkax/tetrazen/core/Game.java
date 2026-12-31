package io.github.maxkax.tetrazen.core;

import java.util.ArrayList;
import java.util.Random;
import java.util.function.IntConsumer;

/** Game logic following the usual modern guideline rules. Time only passes in step(). */
public final class Game {
    public static final int LOCK_MS = 500, MAX_EXTENSIONS = 15, MAX_LEVEL = 20;
    private static final int LOCK_PATIENT_MS = 2000;
    public static final int LEFT = 0,
            RIGHT = 1,
            ROTATE_CW = 2,
            ROTATE_CCW = 3,
            ROTATE_180 = 4,
            HOLD = 5,
            HARD = 6;
    public static final int RUNNING = 0, GOAL = 1, FULL = 2;
    public static final int SHIFTED = 0, ROTATED = 1, LOCKED = 2, HELD = 3, LEVEL_UP = 4;

    public interface Listener {
        /** The piece is locked or went to hold, so a running drag no longer applies. */
        void pieceGone();

        void hardDrop(int type, int rotation, int x, int startRow, int endRow);

        void scored(int[] rows, String title, String extraText, int score);

        void boardFull();

        default void event(int what) {}
    }

    public final Board board;
    public final Options opt;
    public final Mode mode;
    private final Bag bag;
    private final Scoring scoring;
    private final Attack attack;
    private InputLog log;
    private IntConsumer attackSink;
    private final ArrayList<Integer> buffered = new ArrayList<>();
    private Listener listener;

    private int type, rotation, x, y;
    private boolean active;
    private int hold = -1;
    private boolean holdSpent;
    private int waitTime;
    private double fallProgress;
    private int groundTime, extensions, lowest;
    private boolean touchedGround, wasAirborne;
    private boolean lastWasRotation, bigKick;
    private boolean soft;
    private int direction, directionTime;
    private int rows;

    /** Zen level reported last. */
    private long zenLevel = 1;

    private int time, end, placed, lastRows;
    private final int[] lastPlacement = new int[8];
    private boolean endless;

    /**
     * Rules version, see Replay.RULES. Rounds from older replays keep running by their old rules.
     */
    private int rules;

    /** Marathon: chosen at the start, later changes only apply to the next round. */
    private int startLevel;

    /** More time to rotate a piece on the ground, for the first training stage. */
    boolean patient;

    /** Path of the current piece, only in training. */
    private final ArrayList<int[]> path = new ArrayList<>();

    private Move lastMove;

    public Game(Options opt, Random rng) {
        this(Mode.ZEN, opt, rng);
    }

    public Game(Mode mode, Options opt, Random rng) {
        this(mode, opt, rng.nextLong());
    }

    public Game(Mode mode, Options opt, long seed) {
        this(mode, opt, seed, Replay.RULES);
    }

    Game(Mode mode, Options opt, long seed, int rules) {
        this(
                mode,
                opt,
                mode == Mode.TRAINING ? new Bag("T") : new Bag(seed),
                mode == Mode.VS ? new Attack(seed, rules) : null,
                rules);
        if (mode.isRecorded()) log = new InputLog(mode, seed, opt.values(), rules);
    }

    /** Exercise with a fixed sequence and a given board (rows from top to bottom). */
    static Game exercise(Options opt, String sequence, String[] rows) {
        Game s = new Game(Mode.TRAINING, opt, new Bag(sequence), null, Replay.RULES);
        for (int i = 0; i < rows.length; i++)
            for (int x = 0; x < Board.WIDTH; x++)
                if (rows[i].charAt(x) != '.') s.board.set(x, rows.length - 1 - i, Board.PRESET);
        return s;
    }

    /** Exact copy without the listener. */
    public Game copy(boolean logging) {
        return new Game(this, logging);
    }

    private Game(Game s, boolean logging) {
        mode = s.mode;
        rules = s.rules;
        opt = s.opt.copy();
        board = s.board.copy();
        bag = s.bag.copy();
        scoring = s.scoring.copy();
        attack = s.attack == null ? null : s.attack.copy();
        log = logging && s.log != null ? s.log.copy() : null;
        buffered.addAll(s.buffered);
        type = s.type;
        rotation = s.rotation;
        x = s.x;
        y = s.y;
        active = s.active;
        hold = s.hold;
        holdSpent = s.holdSpent;
        waitTime = s.waitTime;
        fallProgress = s.fallProgress;
        groundTime = s.groundTime;
        extensions = s.extensions;
        lowest = s.lowest;
        touchedGround = s.touchedGround;
        wasAirborne = s.wasAirborne;
        lastWasRotation = s.lastWasRotation;
        bigKick = s.bigKick;
        soft = s.soft;
        direction = s.direction;
        directionTime = s.directionTime;
        rows = s.rows;
        zenLevel = s.zenLevel;
        time = s.time;
        end = s.end;
        placed = s.placed;
        lastRows = s.lastRows;
        endless = s.endless;
        startLevel = s.startLevel;
        System.arraycopy(s.lastPlacement, 0, lastPlacement, 0, 8);
        patient = s.patient;
        for (int[] w : s.path) path.add(w.clone());
        lastMove = s.lastMove;
    }

    private Game(Mode mode, Options opt, Bag bag, Attack attack, int rules) {
        this.rules = rules;
        board = new Board();
        scoring = new Scoring();
        this.attack = attack;
        this.mode = mode;
        this.opt = opt;
        startLevel = opt.marathonLevel;
        this.bag = bag;
        appear(bag.nextPiece());
    }

    public void setListener(Listener h) {
        listener = h;
    }

    /** Receives every attack that leaves the board in VS. */
    public void setAttackSink(IntConsumer z) {
        attackSink = z;
    }

    public InputLog log() {
        return log;
    }

    void setLog(InputLog s) {
        log = s;
    }

    private void note(char kind, int value) {
        if (log != null) log.note(time, kind, value);
    }

    /** Call after every change to opt. */
    public void optionsChanged() {
        if (log != null) log.options(time, opt);
    }

    /** Board, score and time as one number, to compare two runs. */
    public long checksum() {
        long h = 1469598103934665603L;
        for (int[] r : board.z) for (int v : r) h = (h ^ v) * 1099511628211L;
        for (long v : new long[] {scoring.score, rows, time, placed, end, hold})
            h = (h ^ v) * 1099511628211L;
        return h;
    }

    /** Shows the same state as the other game. From here on it can be played normally. */
    void adopt(TetrioGame t) {
        for (int i = 0; i < Board.HEIGHT; i++)
            System.arraycopy(t.board.z[i], 0, board.z[i], 0, Board.WIDTH);
        bag.set(t.bag);
        type = t.type;
        rotation = t.rotation;
        x = t.column();
        y = t.row();
        hold = t.hold;
        holdSpent = t.holdSpent;
        active = true;
        waitTime = 0;
        fallProgress = 0;
        groundTime = Math.min(LOCK_MS - 1, t.restingMs());
        extensions = Math.min(MAX_EXTENSIONS, t.extensions());
        touchedGround = groundTime > 0;
        wasAirborne = !touchedGround;
        lastWasRotation = t.spin() != Scoring.NO_SPIN;
        bigKick = type == Piece.T && t.spin() == Scoring.FULL;
        lowest = lowestSeen();
        rows = t.rows;
        placed = t.placed;
        scoring.score = t.score;
        scoring.combo = t.combo;
        scoring.b2b = t.chain >= 0;
        scoring.b2bRun = Math.max(0, t.chain);
        if (attack != null) attack.adopt(t);
        for (TetrioGame.Event e : t.events) {
            lastRows = e.rows.length;
            if (listener == null) continue;
            listener.pieceGone();
            if (e.hard) listener.hardDrop(e.type, e.rotation, e.x, e.startRow, e.endRow);
            notifyEvent(LOCKED);
            if (e.rows.length > 0 || e.score > 0)
                listener.scored(e.rows, e.title, e.extraText, e.score);
        }
        t.events.clear();
    }

    void prelude(int time, int end) {
        this.time = time;
        this.end = end;
        if (end == FULL) active = false;
    }

    public void receive(int rows) {
        if (end != RUNNING) return;
        note('g', rows);
        attack.receive(rows, time);
    }

    public Attack attack() {
        return attack;
    }

    public boolean active() {
        return active;
    }

    public int type() {
        return type;
    }

    public int rotation() {
        return rotation;
    }

    public int x() {
        return x;
    }

    public int y() {
        return y;
    }

    public int hold() {
        return hold;
    }

    public boolean isHoldFree() {
        return !holdSpent;
    }

    /** Piece type, or -1 when training has no more pieces. */
    public int next(int i) {
        return bag.preview(i);
    }

    public int placed() {
        return placed;
    }

    public int lastType() {
        return type;
    }

    public int[] lastPlacement() {
        return lastPlacement;
    }

    public int lastRows() {
        return lastRows;
    }

    Move lastMove() {
        return lastMove;
    }

    boolean hasCleared(String what) {
        return lastRows > 0 && (what.equals(scoring.kind) || what.equals(scoring.title));
    }

    /** Pieces left in the exercise, including hold. */
    public int remaining() {
        return bag.size() + (hold >= 0 ? 1 : 0) + (active ? 1 : 0);
    }

    /** Spawns the next piece without a delay. */
    void instant() {
        if (!active && end == RUNNING) nextPiece();
    }

    public long score() {
        return scoring.score;
    }

    public int lineCount() {
        return rows;
    }

    public int time() {
        return time;
    }

    public int end() {
        return end;
    }

    public boolean endless() {
        return endless;
    }

    public void continueEndless() {
        if (mode != Mode.MARATHON || end != GOAL) return;
        note('w', 0);
        endless = true;
        end = RUNNING;
    }

    public int combo() {
        return scoring.combo;
    }

    boolean lastRotated() {
        return lastWasRotation;
    }

    public boolean backToBack() {
        return scoring.b2b;
    }

    /** How many times in a row back-to-back applied, 0 = not for the last clear. */
    public int b2bRun() {
        return scoring.b2bRun;
    }

    /** Elapsed part of the lock delay. */
    public float groundFraction() {
        return active && onGround() ? groundTime / (float) lockDelayMs() : 0;
    }

    public int ghostY() {
        int g = y;
        while (board.fits(type, rotation, x, g - 1)) g--;
        return g;
    }

    /**
     * Sets the speed and, except in Zen, the score. Fixed in Zen, where progress is kept in
     * ZenLevel.
     */
    public int level() {
        switch (mode) {
            case ZEN:
                return opt.noGravity ? 1 : opt.level;
            case BLITZ:
                return Mode.blitzLevel(rows);
            case MARATHON:
                return Math.min(MAX_LEVEL, startLevel + rows / 10);
            default:
                return 1;
        }
    }

    /** Zen: score and lines from earlier rounds, they keep adding up. */
    public void adopt(long score, int rows) {
        scoring.score = score;
        this.rows = rows;
        zenLevel = ZenLevel.level(score);
    }

    public static double secondsPerRow(int level) {
        return StrictMath.pow(0.8 - (level - 1) * 0.007, level - 1);
    }

    public boolean action(int a) {
        if (end != RUNNING) return false;
        note(InputLog.ACTIONS.charAt(a), 0);
        return execute(a);
    }

    private boolean execute(int a) {
        if (end != RUNNING) return false;
        if (!active) {
            if (buffered.size() < 32) buffered.add(a);
            return true;
        }
        switch (a) {
            case LEFT:
                return shift(-1);
            case RIGHT:
                return shift(1);
            case ROTATE_CW:
                return rotate(true, 1);
            case ROTATE_CCW:
                return rotate(false, 1);
            case ROTATE_180:
                return rotate(true, 2);
            case HOLD:
                return swapHold();
            case HARD:
                hardDrop();
                return true;
            default:
                return false;
        }
    }

    public void setSoftDrop(boolean on) {
        if (on == soft) return;
        note('s', on ? 1 : 0);
        soft = on;
    }

    /** Arrow key held: -1, 0 or 1. The first step is immediate, then DAS and ARR. */
    public void setDirection(int r) {
        if (r == direction) return;
        note('r', r);
        direction = r;
        directionTime = 0;
        if (r != 0) execute(r < 0 ? LEFT : RIGHT);
    }

    private boolean shift(int dx) {
        if (!board.fits(type, rotation, x + dx, y)) return false;
        boolean grounded = onGround();
        x += dx;
        lastWasRotation = false;
        recordPath();
        moved(grounded);
        notifyEvent(SHIFTED);
        return true;
    }

    private void notifyEvent(int what) {
        if (listener != null) listener.event(what);
    }

    private boolean rotate(boolean clockwise, int factor) {
        int ax = x, ay = y, al = rotation;
        boolean grounded = onGround(), big = false;
        for (int m = 0; m < factor; m++) {
            int[] k = Piece.kicks(type, rotation, clockwise);
            int next = (rotation + (clockwise ? 1 : 3)) % 4;
            boolean ok = false;
            for (int i = 0; i < k.length && !ok; i += 2) {
                if (board.fits(type, next, x + k[i], y + k[i + 1])) {
                    x += k[i];
                    y += k[i + 1];
                    rotation = next;
                    // Only the kicks for fin and T-Spin Triple. By the old rules every fifth kick.
                    big = i == 8 && (rules < 2 || next % 2 == 1);
                    ok = true;
                }
            }
            if (!ok) {
                x = ax;
                y = ay;
                rotation = al;
                return false;
            }
        }
        lastWasRotation = true;
        bigKick = big;
        recordPath();
        moved(grounded);
        notifyEvent(ROTATED);
        return true;
    }

    private void moved(boolean wasOnGround) {
        if (wasOnGround || onGround()) touchedGround = true;
        if (touchedGround && extensions < MAX_EXTENSIONS) {
            extensions++;
            groundTime = 0;
        }
        checkDepth();
    }

    private void checkDepth() {
        int t = lowestSeen();
        if (t < lowest) {
            lowest = t;
            extensions = 0;
            groundTime = 0;
        }
    }

    private int lowestSeen() {
        int[] c = Piece.cellsOf(type, rotation);
        return y + Math.min(Math.min(c[1], c[3]), Math.min(c[5], c[7]));
    }

    private boolean swapHold() {
        if (holdSpent) return false;
        int old = hold;
        if (old < 0 && bag.empty()) return false;
        hold = type;
        if (listener != null) listener.pieceGone();
        appear(old < 0 ? bag.nextPiece() : old);
        holdSpent = true;
        notifyEvent(HELD);
        return true;
    }

    private void hardDrop() {
        int startRow = y, endRow = ghostY();
        if (endRow != startRow) lastWasRotation = false;
        y = endRow;
        if (endRow != startRow) recordPath();
        scoring.score += 2L * (startRow - endRow);
        if (listener != null) listener.hardDrop(type, rotation, x, startRow, endRow);
        lock();
    }

    public void step(int ms) {
        for (int i = 0; i < ms; i++) tick();
    }

    private void tick() {
        if (end != RUNNING) return;
        time++;
        if (mode.timeLimitMs > 0 && time >= mode.timeLimitMs) {
            end = GOAL;
            return;
        }
        if (direction != 0) directionTick();
        if (!active) {
            if (--waitTime <= 0) nextPiece();
            return;
        }
        if (soft && opt.softDrop == 0) {
            while (fall()) scoring.score++;
        } else {
            boolean standing = mode == Mode.ZEN && opt.noGravity;
            double speed =
                    attack != null
                            ? Attack.linesPerMs(time)
                            : 1 / (mode.secondsPerRow(level()) * 1000);
            if (soft) speed *= opt.softDrop;
            else if (standing) speed = 0;
            fallProgress = Math.min(fallProgress + speed, Board.HEIGHT);
            while (fallProgress >= 1 && fall()) {
                fallProgress--;
                if (soft) scoring.score++;
            }
        }
        if (onGround()) {
            fallProgress = 0;
            touchedGround = true;
            // Once all extensions are used up, the piece locks the next time it lands.
            boolean instant = wasAirborne && extensions >= MAX_EXTENSIONS;
            wasAirborne = false;
            if (instant || ++groundTime >= lockDelayMs()) lock();
        } else wasAirborne = true;
    }

    private void directionTick() {
        directionTime++;
        if (directionTime < opt.das || !active) return;
        if (opt.arr == 0) {
            while (active && shift(direction)) {}
        } else if ((directionTime - opt.das) % opt.arr == 0) shift(direction);
    }

    private boolean fall() {
        if (!board.fits(type, rotation, x, y - 1)) return false;
        y--;
        lastWasRotation = false;
        recordPath();
        checkDepth();
        return true;
    }

    private boolean onGround() {
        return !board.fits(type, rotation, x, y - 1);
    }

    private void nextPiece() {
        if (bag.empty()) {
            // Training only: the piece in hold comes last, then it's over.
            if (hold < 0) {
                end = GOAL;
                return;
            }
            int t = hold;
            hold = -1;
            appear(t);
            holdSpent = true;
        } else appear(bag.nextPiece());
        ArrayList<Integer> p = new ArrayList<>(buffered);
        buffered.clear();
        for (int a : p) execute(a);
    }

    private void appear(int t) {
        type = t;
        rotation = 0;
        x = Piece.startX();
        y = Piece.startY(t);
        active = true;
        holdSpent = false;
        fallProgress = 0;
        groundTime = extensions = 0;
        touchedGround = false;
        wasAirborne = true;
        lastWasRotation = bigKick = false;
        if (!board.fits(type, rotation, x, y)) {
            topOut();
            if (end != RUNNING) return;
        }
        if (board.fits(type, rotation, x, y - 1)) y--;
        lowest = lowestSeen();
        recordPath();
    }

    private void recordPath() {
        if (mode == Mode.TRAINING) path.add(new int[] {type, rotation, x, y});
    }

    private void topOut() {
        if (mode != Mode.ZEN) {
            end = FULL;
            active = false;
            return;
        }
        if (listener != null) listener.boardFull();
        board.clear();
        scoring.clearChain();
    }

    static int spin(
            Board board, int type, int rotation, int x, int y, boolean rotated, boolean bigKick) {
        if (type != Piece.T || !rotated) return Scoring.NO_SPIN;
        int mx = x + 1, my = y + 1;
        // Corners clockwise from the top left. The front corners move with the rotation.
        boolean[] e = {
            board.occupied(mx - 1, my + 1),
            board.occupied(mx + 1, my + 1),
            board.occupied(mx + 1, my - 1),
            board.occupied(mx - 1, my - 1)
        };
        int n = 0;
        for (boolean b : e) if (b) n++;
        if (n < 3) return Scoring.NO_SPIN;
        return e[rotation] && e[(rotation + 1) % 4] || bigKick ? Scoring.FULL : Scoring.MINI;
    }

    private void lock() {
        int spin = spin(board, type, rotation, x, y, lastWasRotation, bigKick);
        if (mode == Mode.TRAINING) {
            lastMove = new Move(board, path);
            path.clear();
        }
        boolean fixed =
                (rules < 2 ? attack != null && type != Piece.T : allSpins())
                        && lastWasRotation
                        && isWedged();
        // A piece that can't move anymore counts like a mini. By the old rules it only keeps the
        // chain.
        boolean allSpin = fixed && rules < 2;
        if (fixed && rules > 1 && spin == Scoring.NO_SPIN) spin = Scoring.MINI;
        boolean otherSpin = fixed && type != Piece.T;
        int[] c = Piece.cellsOf(type, rotation);
        // Locking completely above the board loses, in VS only since rules version 3.
        boolean above = attack == null || rules > 2;
        for (int i = 0; i < 8; i += 2) {
            board.set(x + c[i], y + c[i + 1], type + 1);
            lastPlacement[i] = x + c[i];
            lastPlacement[i + 1] = y + c[i + 1];
            if (y + c[i + 1] < Board.VISIBLE_ROWS) above = false;
        }
        if (rules > 2 && above && board.anyRowFull()) above = false;
        placed++;
        lastRows = 0;
        active = false;
        waitTime = attack == null ? opt.pauseMs : 0;
        if (listener != null) listener.pieceGone();
        notifyEvent(LOCKED);
        if (above) topOut();
        else {
            // Zen gives no bonus for speed, so progress means the same everywhere.
            int lv = mode == Mode.ZEN ? 1 : level();
            boolean gray = attack != null && board.grayRowFull();
            int[] cleared = board.clearFullRows();
            boolean perfect = cleared.length > 0 && board.empty();
            int p =
                    scoring.evaluate(
                            cleared.length,
                            spin,
                            perfect,
                            lv,
                            allSpin || perfect && (rules > 1 || attack != null),
                            rules);
            if (otherSpin && rules > 1) {
                String name = Piece.NAMES.charAt(type) + "-SPIN";
                scoring.title = scoring.title.replace("MINI T-SPIN", name);
                scoring.extraText = scoring.extraText.replace("MINI T-SPIN", name);
            } else if (otherSpin && cleared.length > 0 && !perfect)
                scoring.title = Piece.NAMES.charAt(type) + "-SPIN " + scoring.title;
            lastRows = cleared.length;
            rows += cleared.length;
            if (mode.goalLines > 0 && rows >= mode.goalLines && !endless) end = GOAL;
            if (listener != null && (cleared.length > 0 || spin != Scoring.NO_SPIN))
                listener.scored(cleared, scoring.title, scoring.extraText, p);
            if (attack != null) handleGarbage(cleared.length, spin, allSpin, perfect, gray);
        }
        if (mode == Mode.ZEN && ZenLevel.level(scoring.score) > zenLevel) {
            zenLevel = ZenLevel.level(scoring.score);
            notifyEvent(LEVEL_UP);
        }
        if (waitTime <= 0 && end == RUNNING) nextPiece();
    }

    /**
     * As in TETR.IO, spins of all pieces count except in Blitz. Training only cares about T-spins.
     */
    private boolean allSpins() {
        return mode != Mode.BLITZ && mode != Mode.TRAINING;
    }

    private boolean isWedged() {
        return !board.fits(type, rotation, x - 1, y)
                && !board.fits(type, rotation, x + 1, y)
                && !board.fits(type, rotation, x, y + 1)
                && !board.fits(type, rotation, x, y - 1);
    }

    private void handleGarbage(
            int cleared, int spin, boolean allSpin, boolean perfect, boolean gray) {
        if (cleared > 0) {
            for (int n :
                    attack.lineClear(
                            cleared, spin, allSpin, perfect, gray, scoring.combo, placed, time))
                if (attackSink != null) attackSink.accept(n);
        } else for (int l : attack.take(time)) board.raise(l);
    }

    public String toText() {
        StringBuilder s = new StringBuilder("1;");
        for (int r = 0; r < Board.HEIGHT; r++) for (int v : board.z[r]) s.append(v);
        int[] w = {
            type,
            rotation,
            x,
            y,
            active ? 1 : 0,
            hold,
            holdSpent ? 1 : 0,
            waitTime,
            groundTime,
            extensions,
            lowest,
            touchedGround ? 1 : 0,
            lastWasRotation ? 1 : 0,
            bigKick ? 1 : 0,
            rows,
            scoring.b2bRun,
            scoring.combo,
            scoring.b2b ? 1 : 0,
            wasAirborne ? 1 : 0,
            time,
            end,
            endless ? 1 : 0,
            startLevel,
            placed,
            soft ? 1 : 0,
            direction,
            directionTime
        };
        s.append(';').append(bag.toText()).append(';').append(scoring.score);
        for (int v : w) s.append(';').append(v);
        s.append(';').append(Long.toHexString(Double.doubleToLongBits(fallProgress))).append(";-");
        for (int a : buffered) s.append(InputLog.ACTIONS.charAt(a));
        return log == null ? s.toString() : s + "#" + log.toText();
    }

    /** Throws a RuntimeException if the text doesn't fit. */
    public static Game fromText(String text, Options opt, Random rng) {
        return fromText(Mode.ZEN, text, opt, rng);
    }

    public static Game fromText(Mode mode, String text, Options opt, Random rng) {
        int separator = text.indexOf('#');
        String[] t = (separator < 0 ? text : text.substring(0, separator)).split(";", -1);
        if (!t[0].equals("1") || t.length != 33 || t[1].length() != 400)
            throw new IllegalArgumentException("saved round");
        Game s = new Game(mode, opt, rng);
        for (int i = 0; i < 400; i++) {
            int v = t[1].charAt(i) - '0';
            if (v < 0 || v > Board.PRESET) throw new IllegalArgumentException("board");
            s.board.z[i / 10][i % 10] = v;
        }
        s.bag.fromText(t[2]);
        s.scoring.score = Long.parseLong(t[3]);
        int[] w = new int[t.length - 6];
        for (int i = 0; i < w.length; i++) w[i] = Integer.parseInt(t[4 + i]);
        s.type = w[0];
        s.rotation = w[1];
        s.x = w[2];
        s.y = w[3];
        s.active = w[4] == 1;
        s.hold = w[5];
        s.holdSpent = w[6] == 1;
        s.waitTime = w[7];
        s.groundTime = w[8];
        s.extensions = w[9];
        s.lowest = w[10];
        s.touchedGround = w[11] == 1;
        s.lastWasRotation = w[12] == 1;
        s.bigKick = w[13] == 1;
        s.rows = w[14];
        s.zenLevel = ZenLevel.level(s.scoring.score);
        s.scoring.b2bRun = Math.max(0, w[15]);
        s.scoring.combo = w[16];
        s.scoring.b2b = w[17] == 1;
        s.wasAirborne = w[18] == 1;
        s.time = w[19];
        s.end = w[20];
        s.endless = w[21] == 1;
        s.startLevel = w[22];
        s.placed = w[23];
        s.soft = w[24] == 1;
        s.direction = w[25];
        s.directionTime = w[26];
        s.fallProgress = Double.longBitsToDouble(Long.parseUnsignedLong(t[31], 16));
        for (char c : t[32].substring(1).toCharArray()) s.buffered.add(InputLog.ACTIONS.indexOf(c));
        s.log = separator < 0 ? null : InputLog.fromText(mode, text.substring(separator + 1));
        if (s.log != null) s.rules = s.log.rules;
        s.path.clear();
        if (s.active) s.recordPath();
        if (s.hold > 6 || s.active && !s.board.fits(s.type, s.rotation, s.x, s.y))
            throw new IllegalArgumentException("piece");
        return s;
    }

    private int lockDelayMs() {
        return patient ? LOCK_PATIENT_MS : LOCK_MS;
    }
}

package io.github.maxkax.tetrazen.core;

import java.util.ArrayList;
import java.util.Arrays;

/**
 * Recalculates a round from TETR.IO, 60 frames per second and inputs to a tenth of a frame. Logic
 * and numbers follow the engine of Triangle.js, https://github.com/halp1/triangle, Copyright (c)
 * 2026 halp, MIT license, full text in CREDITS.md.
 */
final class TetrioGame {
    /** Order in TETR.IO's bag. */
    static final int[] BAG = {Piece.Z, Piece.L, Piece.O, Piece.S, Piece.I, Piece.J, Piece.T};

    private static final int NO_SPIN = 0, MINI = 1, FULL = 2, HEIGHT = 20;

    /** [from * 4 + to], pairs to the right and down. */
    private static final int[][] KICKS = new int[16][],
            KICKS_I = new int[16][],
            KICKS_I_SRS = new int[16][];

    static {
        kicks(
                KICKS,
                "01:-1,0,-1,-1,0,2,-1,2 10:1,0,1,1,0,-2,1,-2 12:1,0,1,1,0,-2,1,-2"
                        + " 21:-1,0,-1,-1,0,2,-1,2 23:1,0,1,-1,0,2,1,2 32:-1,0,-1,1,0,-2,-1,-2"
                        + " 30:-1,0,-1,1,0,-2,-1,-2 03:1,0,1,-1,0,2,1,2 02:0,-1,1,-1,-1,-1,1,0,-1,0"
                        + " 13:1,0,1,-2,1,-1,0,-2,0,-1 20:0,1,-1,1,1,1,-1,0,1,0"
                        + " 31:-1,0,-1,-2,-1,-1,0,-2,0,-1");
        kicks(
                KICKS_I,
                "01:1,0,-2,0,-2,1,1,-2 10:-1,0,2,0,-1,2,2,-1 12:-1,0,2,0,-1,-2,2,1"
                    + " 21:-2,0,1,0,-2,-1,1,2 23:2,0,-1,0,2,-1,-1,2 32:1,0,-2,0,1,-2,-2,1"
                    + " 30:1,0,-2,0,1,2,-2,-1 03:-1,0,2,0,2,1,-1,-2 02:0,-1 13:1,0 20:0,1 31:-1,0");
        kicks(
                KICKS_I_SRS,
                "01:-2,0,1,0,-2,1,1,-2 10:2,0,-1,0,2,-1,-1,2 12:-1,0,2,0,-1,-2,2,1"
                        + " 21:1,0,-2,0,1,2,-2,-1 23:2,0,-1,0,2,-1,-1,2 32:-2,0,1,0,-2,1,1,-2"
                        + " 30:1,0,-2,0,1,2,-2,-1 03:-1,0,2,0,-1,-2,2,1");
    }

    private static void kicks(int[][] target, String text) {
        Arrays.fill(target, new int[0]);
        for (String t : text.split(" ")) {
            String[] z = t.substring(3).split(",");
            int[] k = new int[z.length];
            for (int i = 0; i < k.length; i++) k[i] = Integer.parseInt(z[i]);
            target[(t.charAt(0) - '0') * 4 + t.charAt(1) - '0'] = k;
        }
    }

    /** TETR.IO's generator: x * 16807 modulo 2^31 - 1. */
    static long rngFrom(long seed) {
        long v = seed % 2147483647L;
        return v <= 0 ? v + 2147483646L : v;
    }

    static long next(long v) {
        return 16807 * v % 2147483647L;
    }

    static double nextFraction(long v) {
        return (v - 1) / 2147483646.0;
    }

    static final class Event {
        int type, rotation, x, startRow, endRow;
        boolean hard;
        int[] rows;
        String title = "", extraText = "";
        int score;
    }

    final TetrioRound r;
    final Board board;
    final Bag bag;
    int type = -1, rotation, x, hold = -1;
    private double y;
    boolean holdSpent;
    private double resting;
    private int lockResets, rotations, totalRotations, lowestRow, safeLock;
    private int spin;
    private boolean againstWall, forced, instantHold, justCleared;
    int frame;
    private double frameTime;
    private int nextIndex;
    private final boolean[] held = new boolean[2];
    private final double[] arr = new double[2], das = new double[2];
    private int lastDirection;
    private boolean soft, left, right, turn, holdKey;
    private double g, factor, cap;
    int combo = -1, chain = -1, placed, rows;
    long score;

    /** Seconds until the last clear, used as the time in 40 Lines. */
    double clearedAt;

    // Attacks: arrival frame, count, number, sender
    final ArrayList<long[]> incoming = new ArrayList<>();
    private long rng;
    int hole = -1, sent, generated;
    private boolean holeDue;
    private int[] targets = {};

    /** Our attacks the opponent hasn't confirmed yet: target, number, count. */
    private final ArrayList<int[]> unconfirmed = new ArrayList<>();

    private int serial;

    /** Happened since the last fetch. */
    ArrayList<Event> events = new ArrayList<>();

    TetrioGame(TetrioRound r) {
        this.r = r;
        board = new Board();
        bag = Bag.tetrio((long) r.numbers[TetrioRound.SEED]);
        rng = rngFrom((long) r.numbers[TetrioRound.SEED]);
        g = r.is(TetrioRound.LEVEL) ? levelSpeed() : r.numbers[TetrioRound.G];
        factor = r.numbers[TetrioRound.FACTOR];
        cap = r.numbers[TetrioRound.CAP];
        lastDirection = -1;
        nextPiece(false);
    }

    private TetrioGame(TetrioGame s) {
        r = s.r;
        board = s.board.copy();
        bag = s.bag.copy();
        type = s.type;
        rotation = s.rotation;
        x = s.x;
        hold = s.hold;
        y = s.y;
        holdSpent = s.holdSpent;
        resting = s.resting;
        lockResets = s.lockResets;
        rotations = s.rotations;
        totalRotations = s.totalRotations;
        lowestRow = s.lowestRow;
        safeLock = s.safeLock;
        spin = s.spin;
        againstWall = s.againstWall;
        forced = s.forced;
        instantHold = s.instantHold;
        justCleared = s.justCleared;
        frame = s.frame;
        frameTime = s.frameTime;
        nextIndex = s.nextIndex;
        for (int i = 0; i < 2; i++) {
            held[i] = s.held[i];
            arr[i] = s.arr[i];
            das[i] = s.das[i];
        }
        lastDirection = s.lastDirection;
        soft = s.soft;
        left = s.left;
        right = s.right;
        turn = s.turn;
        holdKey = s.holdKey;
        g = s.g;
        factor = s.factor;
        cap = s.cap;
        combo = s.combo;
        chain = s.chain;
        placed = s.placed;
        rows = s.rows;
        score = s.score;
        clearedAt = s.clearedAt;
        for (long[] a : s.incoming) incoming.add(a.clone());
        rng = s.rng;
        hole = s.hole;
        sent = s.sent;
        generated = s.generated;
        holeDue = s.holeDue;
        targets = s.targets;
        for (int[] a : s.unconfirmed) unconfirmed.add(a.clone());
        serial = s.serial;
    }

    TetrioGame copy() {
        return new TetrioGame(this);
    }

    /**
     * Locks the last piece if the recording stops in the middle of this frame. Returns the number
     * of frames.
     */
    static int frames(TetrioRound r, int pieces) {
        TetrioGame s = new TetrioGame(r);
        while (s.frame < r.frames) s.tick();
        for (int i = 0; i < 2 && s.placed == pieces - 1; i++) s.tick();
        return s.placed == pieces ? s.frame : r.frames;
    }

    int restingMs() {
        return (int) (resting * 50 / 3);
    }

    int extensions() {
        return lockResets;
    }

    int spin() {
        return spin;
    }

    /**
     * Column and row as counted by Piece: its box starts at the bottom left, TETR.IO's at the top
     * left.
     */
    private static int column(int type, int x) {
        return type == Piece.O ? x - 1 : x;
    }

    private static int row(int type, double y) {
        return (int) Math.floor(y) - (type == Piece.I ? 3 : 2);
    }

    int column() {
        return column(type, x);
    }

    int row() {
        return row(type, y);
    }

    private boolean fits(int rotation, int x, double y) {
        int[] c = Piece.cellsOf(type, rotation);
        int sx = column(type, x), sy = row(type, y);
        for (int i = 0; i < 8; i += 2) if (occupied(sx + c[i], sy + c[i + 1])) return false;
        return true;
    }

    private boolean occupied(int x, int y) {
        return y >= Board.HEIGHT || board.occupied(x, y);
    }

    void tick() {
        frameTime = 0;
        while (nextIndex < r.count && r.value(nextIndex, 0) <= frame) execute(nextIndex++);
        frame++;
        shiftAll(1 - frameTime);
        fall(1 - frameTime);
        if (!r.is(TetrioRound.LEVEL) && frame > r.numbers[TetrioRound.G_START])
            g += r.numbers[TetrioRound.G_INCREASE] / 60;
        if (frame > r.numbers[TetrioRound.FACTOR_START])
            factor += r.numbers[TetrioRound.FACTOR_INCREASE] / 60;
        if (frame > r.numbers[TetrioRound.CAP_START])
            cap += r.numbers[TetrioRound.CAP_INCREASE] / 60;
    }

    int level() {
        return r.is(TetrioRound.LEVEL) ? Mode.blitzLevel(rows) : 1;
    }

    private double levelSpeed() {
        int l = level() - 1;
        return 1
                / (60
                        * StrictMath.pow(
                                r.numbers[TetrioRound.LEVEL_BASE]
                                        - l * r.numbers[TetrioRound.LEVEL_STEP],
                                l));
    }

    private void execute(int i) {
        int a = r.value(i, 2), b = r.value(i, 3), c = r.value(i, 4), d = r.value(i, 5);
        switch (r.value(i, 1)) {
            case TetrioRound.KEY_DOWN:
                advanceTo(b / 10.0);
                onKey(a, c != 0);
                break;
            case TetrioRound.KEY_UP:
                advanceTo(b / 10.0);
                keyUp(a);
                break;
            case TetrioRound.ATTACK:
                receive(a, b, c, d);
                break;
            case TetrioRound.CONFIRM:
                for (long[] g : incoming)
                    if (g[2] == a && g[3] == b) {
                        g[0] = frame;
                        break;
                    }
                break;
            case TetrioRound.TARGET:
                // The first entry of a list replaces the old targets, c counts from 0, d is the
                // length.
                if (c == 0) targets = new int[Math.max(0, Math.min(d, 100))];
                if (c >= 0 && c < targets.length) targets[c] = a;
                break;
            default:
                {
                    int n = 0;
                    int[] z = new int[targets.length];
                    for (int v : targets) if (v != a) z[n++] = v;
                    targets = Arrays.copyOf(z, n);
                }
        }
    }

    private void advanceTo(double t) {
        if (t <= frameTime) return;
        double d = t - frameTime;
        shiftAll(d);
        fall(d);
        frameTime = t;
    }

    private void onKey(int k, boolean hoisted) {
        switch (k) {
            case 0:
            case 1:
                held[k] = true;
                das[k] = hoisted ? r.numbers[TetrioRound.DAS] - r.numbers[TetrioRound.DCD] : 0;
                arr[k] = r.numbers[TetrioRound.ARR];
                lastDirection = k == 0 ? -1 : 1;
                shift();
                break;
            case 2:
                soft = true;
                break;
            case 3:
                left = true;
                rotate(3);
                break;
            case 4:
                right = true;
                rotate(1);
                break;
            case 5:
                turn = true;
                if (r.is(TetrioRound.ROTATE_180_ALLOWED)) rotate(2);
                break;
            case 6:
                holdKey = true;
                swapHold();
                break;
            default:
                if (safeLock == 0) hardDrop();
        }
    }

    private void keyUp(int k) {
        switch (k) {
            case 0:
            case 1:
                {
                    int o = 1 - k;
                    held[k] = false;
                    das[k] = 0;
                    if (held[o]) lastDirection = o == 0 ? -1 : 1;
                    if (r.is(TetrioRound.CANCEL_SHIFT)) {
                        arr[o] = r.numbers[TetrioRound.ARR];
                        das[o] = 0;
                    }
                    break;
                }
            case 2:
                soft = false;
                break;
            case 3:
                left = false;
                break;
            case 4:
                right = false;
                break;
            case 5:
                turn = false;
                break;
            case 6:
                holdKey = false;
                break;
            default:
        }
    }

    private void shiftAll(double d) {
        for (int k = 0; k < 2; k++) {
            if (!held[k] || lastDirection != (k == 0 ? -1 : 1)) continue;
            double full = r.numbers[TetrioRound.DAS],
                    interval = r.numbers[TetrioRound.ARR],
                    more = Math.max(0, d - Math.max(0, full - das[k]));
            das[k] = Math.min(das[k] + d, full);
            if (das[k] < full) continue;
            arr[k] += more;
            if (arr[k] < interval) continue;
            int n =
                    interval == 0
                            ? Board.WIDTH
                            : (int) Math.min(1000, Math.floor(arr[k] / interval));
            arr[k] -= interval * n;
            for (int i = 0; i < n; i++) shift();
        }
    }

    private void shift() {
        if (!fits(rotation, x + lastDirection, y)) {
            againstWall = true;
            return;
        }
        x += lastDirection;
        if (lockResets < 31) lockResets++;
        spin = NO_SPIN;
        againstWall = false;
        if (fallsInstantly()) dropToFloor();
        if (!resetsUsedUp()) resting = 0;
    }

    private void dropToFloor() {
        while (lower(1)) if (soft) score++;
    }

    private boolean resetsUsedUp() {
        return lockResets >= r.numbers[TetrioRound.LOCK_RESETS];
    }

    private boolean fallsInstantly() {
        boolean always = g > HEIGHT && r.is(TetrioRound.G20);
        if (!soft) return always;
        return (r.numbers[TetrioRound.SDF] == 41 || g * r.numbers[TetrioRound.SDF] > HEIGHT)
                && (r.is(TetrioRound.INSTANT_SOFT) || always);
    }

    private boolean lower(double turn) {
        double a = Math.floor(1e6 * (y - turn) + 0.5) / 1e6, b = y - 1;
        if (a % 1 == 0) a -= 1e-6;
        if (b % 1 == 0) b += 2e-6;
        if (!fits(rotation, x, a) || !fits(rotation, x, b)) return false;
        int previous = lowestRow;
        if (lowestRow > a) lowestRow = (int) Math.floor(a);
        y = a;
        spin = NO_SPIN;
        if (a < previous) lockResets = rotations = 0;
        return true;
    }

    private void fall(double d) {
        if (safeLock > 0) safeLock--;
        double path = g * d, sdf = r.numbers[TetrioRound.SDF];
        if (soft) path = sdf == 41 ? 400 * d : Math.max(path * sdf, 0.05 * sdf);
        if (resetsUsedUp() && !fits(rotation, x, y - 1)) {
            path = 20;
            forced = true;
        }
        double excess = rotations - (r.numbers[TetrioRound.LOCK_RESETS] + 15);
        if (excess > 0) path += 0.5 * d * excess;
        for (double rest = path; rest > 0; rest -= Math.min(1, rest)) {
            double previous = y;
            if (!lower(Math.min(1, rest))) {
                resting += d;
                if (resting > r.numbers[TetrioRound.LOCK_TIME] || forced || resetsUsedUp()) {
                    if (r.is(TetrioRound.SAFE_LOCK)) safeLock = 7;
                    lock(false, row());
                }
                return;
            }
            if (soft && Math.floor(previous) != Math.floor(y)) score++;
        }
    }

    private void rotate(int turn) {
        int to = (rotation + turn) % 4;
        double ny = y;
        int nx = x, kx = 0, ky = 0;
        if (!fits(to, x, y)) {
            int[] k =
                    (type != Piece.I
                                    ? KICKS
                                    : r.is(TetrioRound.KICKS, "SRS") ? KICKS_I_SRS : KICKS_I)
                            [rotation * 4 + to];
            boolean ok = false;
            for (int i = 0; i < k.length && !ok; i += 2) {
                double z =
                        totalRotations > r.numbers[TetrioRound.LOCK_RESETS] + 15
                                ? y - k[i + 1]
                                : Math.ceil(y) - 0.1 - k[i + 1];
                if (fits(to, x + k[i], z)) {
                    nx = x + k[i];
                    ny = z;
                    kx = k[i];
                    ky = k[i + 1];
                    ok = true;
                }
            }
            if (!ok) return;
        }
        // The kicks for fin and T-Spin Triple always count as full.
        boolean big = ky == 2 && (kx == 1 && to == 3 || kx == -1 && to == 1);
        x = nx;
        y = ny;
        rotation = to;
        if (lockResets < 31) lockResets++;
        if (rotations < 63) rotations++;
        spin = detectSpin(big);
        totalRotations++;
        applyWallDelay();
        if (!resetsUsedUp()) resting = 0;
    }

    private void applyWallDelay() {
        double dcd = r.numbers[TetrioRound.DCD];
        if (!againstWall || dcd == 0) return;
        for (int k = 0; k < 2; k++) {
            das[k] = Math.min(das[k], r.numbers[TetrioRound.DAS] - dcd);
            arr[k] = r.numbers[TetrioRound.ARR];
        }
    }

    private int detectSpin(boolean big) {
        if (r.is(TetrioRound.SPINS, "none")) return NO_SPIN;
        int t = type == Piece.T ? corners(big) : NO_SPIN;
        boolean lockResets =
                !fits(rotation, x - 1, y)
                        && !fits(rotation, x + 1, y)
                        && !fits(rotation, x, y + 1)
                        && !fits(rotation, x, y - 1);
        if (r.is(TetrioRound.SPINS, "T-spins")) return t;
        if (r.is(TetrioRound.SPINS, "T-spins+"))
            return Math.max(t, lockResets && type == Piece.T ? MINI : NO_SPIN);
        if (r.is(TetrioRound.SPINS, "all")) return t != NO_SPIN ? t : lockResets ? FULL : NO_SPIN;
        if (r.is(TetrioRound.SPINS, "all+"))
            return Math.max(t, lockResets ? type == Piece.T ? MINI : FULL : NO_SPIN);
        if (r.is(TetrioRound.SPINS, "mini-only"))
            return t != NO_SPIN || lockResets ? MINI : NO_SPIN;
        return Math.max(t, lockResets ? MINI : NO_SPIN);
    }

    private int corners(boolean big) {
        if (fits(rotation, x, y - 1)) return NO_SPIN;
        int n = 0, front = 0, mx = column() + 1, my = row() + 1;
        // Clockwise from the top left
        for (int i = 0; i < 4; i++) {
            if (!occupied(mx + (i == 0 || i == 3 ? -1 : 1), my + (i < 2 ? 1 : -1))) continue;
            n++;
            if (rotation == i || rotation == (i + 3) % 4) front++;
        }
        return n < 3 ? NO_SPIN : big || front == 2 ? FULL : MINI;
    }

    private void nextPiece(boolean fromHold) {
        spawn(bag.nextPiece(), fromHold);
    }

    private void spawn(int t, boolean fromHold) {
        int irs = 0;
        if (r.is(TetrioRound.IRS, "hold") && type >= 0)
            irs = ((left ? 3 : 0) + (right ? 1 : 0) + (turn ? 2 : 0)) % 4;
        if (r.is(TetrioRound.IHS, "hold") && holdKey && !fromHold) instantHold = true;
        applyWallDelay();
        againstWall = forced = false;
        if (!fromHold) holdSpent = false;
        type = t;
        rotation = 0;
        x = t == Piece.O ? 4 : 3;
        y = HEIGHT + 2.04;
        lowestRow = HEIGHT + 2;
        resting = 0;
        lockResets = rotations = totalRotations = 0;
        if (isBlocked()) {
            instantHold = !instantHold;
            return;
        }
        if (instantHold) {
            instantHold = false;
            swapHold();
            return;
        }
        if (irs != 0) rotate(irs);
        if (!isBlocked() && fallsInstantly()) dropToFloor();
    }

    /** If the new piece doesn't fit right after a clear, it moves up until it does. */
    private boolean isBlocked() {
        if (fits(rotation, x, y)) return false;
        if (!justCleared || !r.is(TetrioRound.CLUTCH)) return true;
        double old = y;
        int h = lowestRow;
        while (Math.floor(y) < Board.HEIGHT) {
            y++;
            lowestRow++;
            if (fits(rotation, x, y)) return false;
        }
        y = old;
        lowestRow = h;
        return true;
    }

    private void swapHold() {
        if (holdSpent) return;
        int t = hold;
        hold = type;
        holdSpent = true;
        if (t >= 0) spawn(t, true);
        else nextPiece(true);
        holdSpent = true;
    }

    private void hardDrop() {
        int startRow = row();
        while (lower(1)) {}
        score += 2L * (startRow - row());
        lock(true, startRow);
    }

    private void lock(boolean hard, int startRow) {
        Event e = new Event();
        e.type = type;
        e.rotation = rotation;
        e.x = column();
        e.startRow = startRow;
        e.endRow = row();
        e.hard = hard;
        events.add(e);
        holdSpent = false;
        int[] c = Piece.cellsOf(type, rotation);
        for (int i = 0; i < 8; i += 2) {
            int fy = row() + c[i + 1];
            if (fy < Board.HEIGHT) board.set(column() + c[i], fy, type + 1);
        }
        boolean gray = board.grayRowFull();
        e.rows = board.clearFullRows();
        int n = e.rows.length;
        boolean empty = n > 0 && board.empty(), difficult = spin != NO_SPIN || n >= 4;
        int broken = -2,
                chainPerfect =
                        r.is(TetrioRound.PERFECT) ? (int) r.numbers[TetrioRound.PERFECT_CHAIN] : 0;
        if (n > 0) {
            combo++;
            if (empty && chainPerfect != 0) chain += chainPerfect;
            else if (difficult) chain++;
            else {
                broken = chain;
                chain = -1;
            }
        } else combo = -1;
        evaluate(e, n, empty, chain > 0);
        ArrayList<Integer> started = new ArrayList<>();
        double a = attack(n);
        int extra = r.is(TetrioRound.EXTRA) && gray && difficult ? 1 : 0;
        int normal = a > 0 || extra > 0 ? round(a * factor + extra) : 0;
        int surgeFrom = (int) r.numbers[TetrioRound.SURGE_FROM];
        if (broken != -2 && r.is(TetrioRound.SURGE) && broken + 1 > surgeFrom) {
            int
                    v =
                            (int)
                                    Math.floor(
                                            (broken
                                                            - surgeFrom
                                                            + r.numbers[TetrioRound.SURGE_INCREASE]
                                                            + 1)
                                                    * factor),
                    third = (int) Math.floor(v / 3.0 + 0.5);
            started.add(third);
            started.add(third);
            started.add(v - 2 * third);
        }
        started.add(normal);
        if (empty && r.is(TetrioRound.PERFECT))
            started.add(round(r.numbers[TetrioRound.PERFECT_LINES] * factor));
        started.removeIf(v -> v <= 0);
        for (int v : started) generated += v;
        justCleared = n > 0;
        if (n > 0) {
            clearedAt = (frame + frameTime) / 60;
            while (!started.isEmpty()) {
                int rest = defend(started.get(0));
                if (rest > 0) {
                    started.set(0, rest);
                    break;
                }
                started.remove(0);
            }
        } else take(hard);
        rows += n;
        if (r.is(TetrioRound.LEVEL)) g = levelSpeed();
        nextPiece(false);
        spin = NO_SPIN;
        for (int v : started) for (int z : targets) unconfirmed.add(new int[] {z, ++serial, v});
        placed++;
    }

    /** back: this clear continues a chain, a perfect clear counts as well. */
    private void evaluate(Event e, int n, boolean empty, boolean back) {
        int p =
                spin == FULL
                        ? new int[] {400, 800, 1200, 1600, 2600}[Math.min(4, n)]
                        : spin == MINI
                                ? new int[] {100, 200, 400, 800, 1600}[Math.min(4, n)]
                                : new int[] {0, 100, 300, 500, 800}[Math.min(4, n)];
        String kind = new String[] {"", "SINGLE", "DOUBLE", "TRIPLE", "QUAD"}[Math.min(4, n)];
        e.title =
                (spin == NO_SPIN
                                ? kind
                                : (spin == MINI && type == Piece.T ? "MINI " : "")
                                        + Piece.NAMES.charAt(type)
                                        + "-SPIN "
                                        + kind)
                        .trim();
        if (n > 0) {
            if (back) {
                p = p * 3 / 2;
                e.extraText = "BACK-TO-BACK" + (chain > 1 ? " ×" + chain : "");
            }
            if (combo > 0) {
                p += 50 * combo;
                e.extraText += (e.extraText.isEmpty() ? "" : "  ") + "COMBO " + combo;
            }
            if (empty) {
                p += 3500;
                e.extraText = (e.title + "  " + e.extraText).trim();
                e.title = Scoring.PERFECT_TITLE;
            }
        }
        e.score = p * level();
        score += e.score;
    }

    private double attack(int n) {
        if (n == 0) return 0;
        double a =
                spin == FULL
                        ? new int[] {0, 2, 4, 6, 10}[n]
                        : spin == MINI
                                ? new int[] {0, 0, 1, 2, 10}[n]
                                : new int[] {0, 0, 1, 2, 4}[n];
        if (chain > 0) {
            if (r.is(TetrioRound.CHAIN)) {
                double l = StrictMath.log1p(chain * 0.8);
                a += Math.floor(1 + l) + (chain == 1 ? 0 : (1 + l % 1) / 3);
            } else a++;
        }
        if (combo > 0) a *= 1 + 0.25 * combo;
        if (combo > 1) a = Math.max(StrictMath.log1p(combo * 1.25), a);
        return a;
    }

    private double roll() {
        rng = next(rng);
        return nextFraction(rng);
    }

    private int round(double v) {
        int f = (int) Math.floor(v);
        return f == v || !r.is(TetrioRound.ROUNDS, "rng") ? f : f + (roll() < v - f ? 1 : 0);
    }

    private void receive(int index, int startRow, int seen, int rows) {
        if (r.is(TetrioRound.PASSTHROUGH, "zero") || r.is(TetrioRound.PASSTHROUGH, "consistent")) {
            // What the opponent didn't know when sending cancels out on the way.
            for (int i = 0; i < unconfirmed.size(); i++) {
                int[] u = unconfirmed.get(i);
                if (u[0] != startRow) continue;
                if (u[1] > seen) {
                    int m = Math.min(u[2], rows);
                    u[2] -= m;
                    rows -= m;
                }
                if (u[1] <= seen || u[2] <= 0) unconfirmed.remove(i--);
            }
        }
        if (rows > 0) incoming.add(new long[] {Long.MAX_VALUE / 2, rows, index, startRow});
    }

    private int defend(int n) {
        long sum = 0;
        for (long[] a : incoming) sum += a[1];
        int extra = placed + 1 <= r.numbers[TetrioRound.OPENER_PIECES] && sum >= sent ? n : 0;
        while ((n > 0 || extra > 0) && !incoming.isEmpty()) {
            if (--incoming.get(0)[1] <= 0) {
                incoming.remove(0);
                if (!r.old) switchRound();
            }
            if (n > 0) n--;
            else extra--;
        }
        sent += n;
        return n;
    }

    private void switchRound() {
        if (roll() < r.numbers[TetrioRound.HOLE_CHANGE]) {
            newHole();
            holeDue = true;
        }
    }

    private void newHole() {
        if (r.is(TetrioRound.CHANGED) && hole >= 0) {
            int l = (int) Math.floor(roll() * (Board.WIDTH - 1));
            hole = l >= hole ? l + 1 : l;
        } else hole = (int) Math.floor(roll() * Board.WIDTH);
    }

    private void take(boolean hard) {
        if (incoming.isEmpty()) return;
        incoming.sort((a, b) -> Long.compare(a[0], b[0]));
        double to = r.numbers[TetrioRound.HOLE_CHANGE_WITHIN];
        if (to > 0 && frame >= to) {
            newHole();
            holeDue = true;
        }
        int n = (int) Math.floor(Math.min(cap, r.numbers[TetrioRound.CAP_MAX]));
        for (int i = 0; i < n && !incoming.isEmpty(); i++) {
            long[] a = incoming.get(0);
            if (a[0] + r.numbers[TetrioRound.TRAVEL] > (hard ? frame : frame - 1)) break;
            a[1]--;
            if ((hole < 0 || roll() < r.numbers[TetrioRound.PASSTHROUGH_CONFIRM]) && !holeDue)
                newHole();
            holeDue = false;
            board.raise(hole);
            if (a[1] <= 0) {
                incoming.remove(0);
                switchRound();
            }
        }
    }
}

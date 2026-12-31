package io.github.maxkax.tetrazen.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executor;

/**
 * VS opponent. Finds all reachable placements, looks a few pieces ahead and plays the path with the
 * same inputs a human has.
 */
public final class Bot {
    /** MASTER is stronger than all selectable levels, used by the tests. */
    public static final int STAGES = 10, MASTER = STAGES + 1;

    /** Pieces per second, pieces to look ahead, states kept per step, noise in the evaluation. */
    private static final double[] SPEED = {
        0.18, 0.21, 0.25, 0.31, 0.40, 0.51, 0.65, 0.85, 1.15, 1.55, 3.0
    };

    private static final int[] DEPTH = {1, 1, 1, 1, 1, 1, 2, 2, 2, 3, 5},
            WIDTH = {1, 1, 1, 1, 1, 1, 6, 8, 11, 14, 24};
    private static final double[] NOISE = {40, 16, 9, 6, 5, 4.5, 4, 3.2, 1.8, 0.8, 0};
    private static final int TSPIN_FROM = 8;

    private final int index;
    private final Rng rng;
    private final Executor background;
    private Plan plan;
    private final Search ownSearch = new Search();
    private int pieceNumber = -1, since, interval, started, last, softTarget;
    private boolean holdUsed, replanned;

    private static final class Plan {
        volatile Placement placement;
        volatile boolean done;
    }

    /**
     * Rotation and position, whether hold comes first and whether the last action has to be a
     * rotation.
     */
    static final class Placement {
        int rotation, x, y, spin;
        boolean hold;
    }

    /** level is 1 to 10 or MASTER. background runs the search, for example on its own thread. */
    public Bot(int stage, long seed, Executor background) {
        index = Math.max(1, Math.min(MASTER, stage)) - 1;
        rng = new Rng(seed);
        this.background = background;
    }

    public static Options options() {
        Options o = new Options();
        o.softDrop = 40;
        return o;
    }

    /** Call once per millisecond before the game's own step. */
    public void step(Game s) {
        if (!s.active() || s.end() != Game.RUNNING) return;
        int z = s.time();
        if (s.placed() != pieceNumber) {
            pieceNumber = s.placed();
            since = z;
            holdUsed = replanned = false;
            softTarget = Integer.MIN_VALUE;
            s.setSoftDrop(false);
            search(s);
            int duration = (int) (1000 / SPEED[index] * (0.8 + 0.4 * rng.nextFraction()));
            interval = Math.max(16, Math.min(110, duration / 9));
            started = duration - Math.min(duration * 2 / 3, 5 * interval);
        }
        if (softTarget != Integer.MIN_VALUE) {
            if (s.y() > softTarget && s.ghostY() < s.y()) return;
            s.setSoftDrop(false);
            softTarget = Integer.MIN_VALUE;
        }
        if (!plan.done || z - since < started || z - last < interval && last >= since) return;
        Placement p = plan.placement;
        if (p == null) {
            s.action(Game.HARD);
            return;
        }
        last = z;
        if (p.hold && !holdUsed) {
            holdUsed = true;
            if (s.action(Game.HOLD)) return;
        }
        moveTowards(s, p);
    }

    private void moveTowards(Game s, Placement p) {
        int[] f = rowBits(s.board);
        int type = s.type();
        long target = cellsOf(type, p.rotation, p.x, p.y);
        boolean rotations = s.lastRotated();
        if (cellsOf(type, s.rotation(), s.x(), s.ghostY()) == target
                && (p.spin == 0 || rotations && s.ghostY() == s.y())) {
            s.action(Game.HARD);
            return;
        }
        Search q = ownSearch;
        q.explore(f, type, s.rotation(), s.x(), s.y(), rotations ? 1 : 0);
        int e = -1;
        for (int i = 0; i < q.count && e < 0; i++) {
            int c = q.queue[i];
            if ((p.spin == 0 || c >> 12 > 0)
                    && cellsOf(type, c & 3, (c >> 2 & 15) - 2, (c >> 6 & 63) - 2) == target) e = c;
        }
        if (e < 0) {
            // The piece is too low already: decide again, but only with what is still reachable.
            Placement n = replanned ? null : bestPlacement(new State(s), type, q, f);
            replanned = true;
            if (n == null) {
                s.action(Game.HARD);
                return;
            }
            plan.placement = n;
            return;
        }
        int down = 0, a = PathFinder.DOWN, start = q.queue[0];
        for (int c = e; c != start; c = q.from[c]) {
            int b = q.action[c];
            down = b == PathFinder.DOWN ? down + 1 : 0;
            a = b;
        }
        if (a != PathFinder.DOWN) {
            s.action(a);
            return;
        }
        softTarget = s.y() - down;
        s.setSoftDrop(true);
    }

    private Placement bestPlacement(State s, int type, Search q, int[] f) {
        Placement b = null;
        double w = Double.NEGATIVE_INFINITY;
        for (Placement p : q.placements(f, type)) {
            State n = s.place(type, p, false);
            if (n == null) continue;
            double v = n.value(DEPTH[index] > 1);
            if (v > w) {
                w = v;
                b = p;
            }
        }
        return b;
    }

    private void search(Game s) {
        Plan p = plan = new Plan();
        State a = new State(s);
        long seed = rng.next();
        background.execute(
                () -> {
                    try {
                        p.placement = planMove(a, new Rng(seed));
                    } finally {
                        p.done = true;
                    }
                });
    }

    private Placement planMove(State initial, Rng z) {
        Search q = new Search();
        List<State> states = new ArrayList<>();
        states.add(initial);
        for (int t = 0; t < DEPTH[index]; t++) {
            List<State> candidates = new ArrayList<>();
            for (State s : states) s.expand(candidates, t == 0, q);
            if (candidates.isEmpty()) break;
            for (State s : candidates) {
                if (t == 0)
                    s.bonus =
                            NOISE[index]
                                    * (z.nextFraction()
                                            + z.nextFraction()
                                            + z.nextFraction()
                                            - 1.5);
                s.sum = s.value(index + 1 >= TSPIN_FROM) + s.bonus;
            }
            candidates.sort((a, b) -> Double.compare(b.sum, a.sum));
            states =
                    candidates.size() > WIDTH[index] && t + 1 < DEPTH[index]
                            ? new ArrayList<>(candidates.subList(0, WIDTH[index]))
                            : candidates;
        }
        return states.get(0).first;
    }

    static int[] rowBits(Board f) {
        int[] r = new int[Board.HEIGHT];
        for (int y = 0; y < r.length; y++)
            for (int x = 0; x < Board.WIDTH; x++) if (f.value(x, y) != 0) r[y] |= 1 << x;
        return r;
    }

    /** Occupied cells as a number, equal for rotations with the same shape. */
    private static long cellsOf(int type, int rotation, int x, int y) {
        int[] c = Piece.cellsOf(type, rotation);
        int[] k = new int[4];
        for (int i = 0; i < 4; i++) k[i] = (y + c[2 * i + 1] + 4) * 10 + x + c[2 * i];
        Arrays.sort(k);
        return ((long) k[0] << 30) | (long) k[1] << 20 | (long) k[2] << 10 | k[3];
    }

    static boolean fits(int[] f, int type, int rotation, int x, int y) {
        int[] c = Piece.cellsOf(type, rotation);
        for (int i = 0; i < 8; i += 2) {
            int a = x + c[i], b = y + c[i + 1];
            if (a < 0 || a > 9 || b < 0 || b < f.length && (f[b] >> a & 1) != 0) return false;
        }
        return true;
    }

    private static int spin(int[] f, int type, int rotation, int x, int y, int kind) {
        if (type != Piece.T || kind == 0) return Scoring.NO_SPIN;
        boolean[] e = {full(f, x, y + 2), full(f, x + 2, y + 2), full(f, x + 2, y), full(f, x, y)};
        int n = 0;
        for (boolean b : e) if (b) n++;
        return n < 3
                ? Scoring.NO_SPIN
                : e[rotation] && e[(rotation + 1) % 4] || kind == 2 ? Scoring.FULL : Scoring.MINI;
    }

    private static boolean full(int[] f, int x, int y) {
        return x < 0 || x > 9 || y < 0 || y < f.length && (f[y] >> x & 1) != 0;
    }

    /** Breadth-first search. A state is rotation | x + 2 | y + 2 | kind of the last move. */
    private static final class Search {
        final int[] queue = new int[12288], from = new int[12288];
        final byte[] action = new byte[12288];

        /** Number of the search that reached the state last. */
        final int[] visited = new int[12288];

        int count, serial;

        void explore(int[] f, int type, int rotation, int x, int y, int kind) {
            count = 0;
            serial++;
            add(type, rotation, x, y, kind, -1, 0);
            for (int i = 0; i < count; i++) {
                int c = queue[i], l = c & 3, px = (c >> 2 & 15) - 2, py = (c >> 6 & 63) - 2;
                if (fits(f, type, l, px - 1, py)) add(type, l, px - 1, py, 0, c, Game.LEFT);
                if (fits(f, type, l, px + 1, py)) add(type, l, px + 1, py, 0, c, Game.RIGHT);
                for (int d = 0; d < 2 && type != Piece.O; d++) {
                    int[] k = Piece.kicks(type, l, d == 0);
                    int nl = (l + (d == 0 ? 1 : 3)) % 4;
                    for (int j = 0; j < k.length; j += 2)
                        if (fits(f, type, nl, px + k[j], py + k[j + 1])) {
                            add(
                                    type,
                                    nl,
                                    px + k[j],
                                    py + k[j + 1],
                                    j == 8 ? 2 : 1,
                                    c,
                                    d == 0 ? Game.ROTATE_CW : Game.ROTATE_CCW);
                            break;
                        }
                }
                if (fits(f, type, l, px, py - 1)) add(type, l, px, py - 1, 0, c, PathFinder.DOWN);
            }
        }

        private void add(int type, int l, int x, int y, int kind, int parent, int a) {
            int c = l | x + 2 << 2 | y + 2 << 6 | (type == Piece.T ? kind : 0) << 12;
            if (c >= visited.length || visited[c] == serial) return;
            visited[c] = serial;
            from[c] = parent;
            action[c] = (byte) a;
            queue[count++] = c;
        }

        List<Placement> placements(int[] f, int type) {
            List<Placement> l = new ArrayList<>();
            long[] already = new long[count];
            int n = 0;
            outside:
            for (int i = 0; i < count; i++) {
                int c = queue[i], rot = c & 3, x = (c >> 2 & 15) - 2, y = (c >> 6 & 63) - 2;
                if (fits(f, type, rot, x, y - 1)) continue;
                int spin = spin(f, type, rot, x, y, c >> 12);
                long k = cellsOf(type, rot, x, y) << 2 | spin;
                for (int j = 0; j < n; j++) if (already[j] == k) continue outside;
                already[n++] = k;
                Placement p = new Placement();
                p.rotation = rot;
                p.x = x;
                p.y = y;
                p.spin = spin;
                l.add(p);
            }
            return l;
        }
    }

    private static final class State {
        final int[] f;
        final int[] sequence;
        int index, hold, combo, chain, garbage, time;
        double reward, sum, bonus;
        Placement first;

        State(Game s) {
            f = rowBits(s.board);
            sequence = new int[7];
            sequence[0] = s.type();
            for (int i = 1; i < 7; i++) sequence[i] = s.next(i - 1);
            hold = s.isHoldFree() ? s.hold() : -2;
            combo = s.combo();
            chain = s.attack() == null ? 0 : s.attack().rawChain();
            garbage = s.attack() == null ? 0 : s.attack().pending();
            time = s.time();
        }

        private State(State s) {
            f = s.f.clone();
            sequence = s.sequence;
            index = s.index;
            hold = s.hold;
            combo = s.combo;
            chain = s.chain;
            garbage = s.garbage;
            time = s.time;
            reward = s.reward;
            bonus = s.bonus;
            first = s.first;
        }

        void expand(List<State> out, boolean root, Search q) {
            if (index >= sequence.length) return;
            int type = sequence[index];
            placeAll(type, false, out, root, q);
            if (hold == -2) {
                hold = -1;
                return;
            }
            int otherPiece =
                    hold >= 0 ? hold : index + 1 < sequence.length ? sequence[index + 1] : -1;
            if (otherPiece >= 0 && otherPiece != type) placeAll(otherPiece, true, out, root, q);
        }

        private void placeAll(int type, boolean swapped, List<State> out, boolean root, Search q) {
            int up = 0;
            while (up < f.length && f[up] != 0) up++;
            // Every move works above the stack, so start searching just above it.
            int y = Math.min(Piece.startY(type), up + 1);
            if (!fits(f, type, 0, Piece.startX(), Piece.startY(type))) return;
            q.explore(f, type, 0, Piece.startX(), y, 0);
            for (Placement p : q.placements(f, type)) {
                State n = place(type, p, swapped);
                if (n == null) continue;
                if (root) {
                    p.hold = swapped;
                    n.first = p;
                }
                out.add(n);
            }
        }

        State place(int type, Placement p, boolean swapped) {
            State n = new State(this);
            if (swapped) {
                if (hold < 0) n.index++;
                n.hold = sequence[index];
            } else if (hold == -2) n.hold = -1;
            n.index++;
            int[] c = Piece.cellsOf(type, p.rotation);
            boolean visible = false;
            for (int i = 0; i < 8; i += 2) {
                int y = p.y + c[i + 1];
                if (y >= f.length) return null;
                n.f[y] |= 1 << p.x + c[i];
                visible |= y < Board.VISIBLE_ROWS;
            }
            if (!visible) return null;
            int cleared = 0;
            for (int y = 0; y < f.length; y++) {
                if (n.f[y] == 1023) cleared++;
                else if (cleared > 0) n.f[y - cleared] = n.f[y];
            }
            for (int y = f.length - cleared; y < f.length; y++) n.f[y] = 0;
            if (cleared == 0) {
                n.combo = -1;
                if (type == Piece.T) n.reward -= 1.5;
                return n;
            }
            boolean empty = n.f[0] == 0,
                    difficult = cleared == 4 || p.spin != Scoring.NO_SPIN || empty;
            n.combo++;
            if (difficult) n.chain++;
            int a =
                    Attack.strength(cleared, p.spin, difficult && n.chain > 1, n.combo, 1)
                            + (empty ? Attack.PERFECT : 0);
            if (!difficult) {
                if (n.chain > Attack.SURGE_FROM) a += n.chain - 1;
                n.chain = 0;
                n.reward -= cleared == 1 ? 2.2 : cleared == 2 ? 1.6 : 1;
            }
            if (type == Piece.T && p.spin != Scoring.FULL) n.reward -= 2;
            int cancelled = Math.min(a, n.garbage);
            n.garbage -= cancelled;
            n.reward += (a - cancelled) * 2.4 + cancelled * 2.8 + (empty ? 4 : 0);
            return n;
        }

        double value(boolean tspins) {
            int[] h = new int[10];
            int holes = 0, above = 0, transitions = 0, up = 0;
            for (int y = f.length - 1, d = 0; y >= 0; y--) {
                int r = f[y];
                if (r == 0 && d == 0) continue;
                if (up == 0) up = y + 1;
                for (int x = 0; x < 10; x++) if ((r >> x & 1) != 0 && h[x] == 0) h[x] = y + 1;
                int l = d & ~r;
                holes += Integer.bitCount(l);
                for (int m = l; m != 0; m &= m - 1)
                    above += Math.min(4, h[Integer.numberOfTrailingZeros(m)] - y - 1);
                int margin = r << 1 | 1 | 1 << 11;
                transitions += Integer.bitCount((margin ^ margin >> 1) & 0x7FF);
                d |= r;
            }
            // One deep column may stay open for a quad.
            int well = -1, depth = 0;
            for (int x = 0; x < 10; x++) {
                int t = Math.min(x == 0 ? 99 : h[x - 1], x == 9 ? 99 : h[x + 1]) - h[x];
                if (t > depth) {
                    depth = t;
                    well = x;
                }
            }
            double w = reward;
            int last = -1;
            for (int x = 0; x < 10; x++) {
                if (x == well && depth > 1) continue;
                if (last >= 0) {
                    int d = Math.abs(h[x] - last);
                    w -= 0.45 * d + 0.12 * Math.min(d * d, 25);
                }
                last = h[x];
            }
            if (depth > 1) w += 0.7 * Math.min(depth, 4) - 0.5 * Math.max(0, depth - 5);
            w -= 4.2 * holes + 0.7 * above + 0.28 * transitions + 0.25 * up;
            int pressure = up + Math.min(Attack.MAX_ARRIVING, garbage);
            if (pressure > 11) w -= (pressure - 11) * 1.6;
            if (pressure > 16) w -= (pressure - 16) * 8;
            w += 0.8 * Math.min(chain, 6);
            if (tspins && up < 15) w += slot(h);
            return w;
        }

        /** Best spot for a T-Spin Double: three cells open, a hole below, an overhang above. */
        private double slot(int[] h) {
            double best = 0;
            for (int x = 1; x < 9; x++) {
                int u = h[x];
                if (u + 2 >= f.length) continue;
                int wide = 7 << x - 1;
                if ((f[u + 1] & wide) != 0 || (f[u] & 1 << x) != 0) continue;
                boolean l = (f[u] >> x - 1 & 1) != 0, r = (f[u] >> x + 1 & 1) != 0;
                if (!l || !r) continue;
                boolean ol = (f[u + 2] >> x - 1 & 1) != 0, or = (f[u + 2] >> x + 1 & 1) != 0;
                if (ol == or) {
                    if (!ol && h[x - 1] == u + 1 && h[x + 1] == u + 1) best = Math.max(best, 0.8);
                    continue;
                }
                int full = 0;
                if ((f[u + 1] | wide) == 1023) full++;
                if ((f[u] | 1 << x) == 1023) full++;
                best = Math.max(best, 5.5 + 2.2 * full);
            }
            return best;
        }
    }
}

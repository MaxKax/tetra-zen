package io.github.maxkax.tetrazen.core;

import java.util.ArrayList;
import java.util.List;

/** Shows a round at any point in time. In VS both boards run side by side. */
public final class ReplayPlayer {
    private final InputLog[] logs;
    private LogPlayer[] now;

    /** Snapshots at fixed intervals, so jumping back is fast. */
    private final List<LogPlayer[]> snapshots = new ArrayList<>();

    private final int spacing;
    private int time;
    public final int duration;

    /** Times at which a piece locked on the first board. */
    private final List<Integer> pieces = new ArrayList<>();

    /** Runs the round once. Throws IllegalArgumentException if the result doesn't match. */
    public ReplayPlayer(InputLog... logs) {
        this.logs = logs;
        int d = 0;
        for (InputLog s : logs) {
            if (s.endTime < 0) throw new IllegalArgumentException("end missing");
            d = Math.max(d, s.endTime);
        }
        duration = d;
        spacing = Math.max(4000, d / 400);
        now = initial();
        int placed = 0;
        for (int t = 0; ; t = Math.min(duration, t + spacing)) {
            Game s = now[0].game();
            while (s.time() < Math.min(t, logs[0].endTime) && s.end() == Game.RUNNING) {
                now[0].runTo(s.time() + 1);
                if (s.placed() != placed) {
                    placed = s.placed();
                    pieces.add(s.time());
                }
            }
            seek(t);
            if (s.placed() != placed) {
                placed = s.placed();
                pieces.add(s.time());
            }
            snapshots.add(copy());
            if (t == duration) break;
        }
        for (int i = 0; i < logs.length; i++)
            if (now[i].game().time() != logs[i].endTime
                    || now[i].game().checksum() != logs[i].checksum)
                throw new IllegalArgumentException("result doesn't match");
        go(0);
    }

    private LogPlayer[] initial() {
        LogPlayer[] a = new LogPlayer[logs.length];
        for (int i = 0; i < a.length; i++) a[i] = new LogPlayer(logs[i]);
        return a;
    }

    private LogPlayer[] copy() {
        LogPlayer[] a = new LogPlayer[now.length];
        for (int i = 0; i < a.length; i++) a[i] = now[i].copy();
        return a;
    }

    private void seek(int t) {
        time = t;
        for (int i = 0; i < now.length; i++) now[i].runTo(Math.min(t, logs[i].endTime));
    }

    public Game game(int i) {
        return now[i].game();
    }

    public int cells() {
        return now.length;
    }

    public int time() {
        return time;
    }

    public boolean atEnd() {
        return time >= duration;
    }

    public int pieces() {
        return pieces.size();
    }

    public int piece() {
        int n = 0;
        while (n < pieces.size() && pieces.get(n) <= time) n++;
        return n;
    }

    /** Runs on, the game objects stay the same. */
    public void step(int ms) {
        seek(Math.min(duration, time + ms));
    }

    /** Jumps. The game objects are new afterwards. */
    public void go(int t) {
        t = Math.max(0, Math.min(duration, t));
        int k = Math.min(snapshots.size() - 1, t / spacing);
        now = snapshots.get(k);
        now = copy();
        seek(t);
    }

    public void nextPieceStep() {
        int n = piece();
        go(n < pieces.size() ? pieces.get(n) : duration);
    }

    public void previousPieceStep() {
        int n = piece();
        // From the middle of a piece go back to its start first.
        if (n > 0 && pieces.get(n - 1) == time) n--;
        go(n > 0 ? pieces.get(n - 1) : 0);
    }

    public Game takeOverGame(int i) {
        return now[i].takeOverGame();
    }
}

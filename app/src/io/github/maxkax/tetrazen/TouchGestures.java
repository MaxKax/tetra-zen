package io.github.maxkax.tetrazen;

import io.github.maxkax.tetrazen.core.Game;

/** Turns finger movement into actions. Lengths in dp, times in ms, no Android classes. */
public final class TouchGestures {
    public interface Target {
        boolean action(int a);

        void softDrop(boolean on);
    }

    static final float DEAD_ZONE = 14, FLICK_DISTANCE = 14, BACK_DISTANCE = 12;
    static final int TAP_MS = 300, WINDOW_MS = 60;
    private static final int UNDECIDED = 0, SIDEWAYS = 1, SOFT = 2, DONE = 3;

    private static final class Finger {
        boolean isDown, locked, travelled;
        int kind;
        float startX, startY, anchorX, lowestY;

        /**
         * Height from which the finger has been moving down fast without a break, NaN while it is
         * slow.
         */
        float flickFrom;

        long start;
        final float[] vy = new float[32], vx = new float[32];
        final long[] vt = new long[32];
        int n;
    }

    private final Finger[] fingers = new Finger[16];
    private final Target target;

    /**
     * Surface width, distance per cell, distance for soft drop, distance and speed (dp/s) for hard
     * drop.
     */
    public float width = 400, step = 32, softDistance = 24, hardDistance = 32, hardSpeed = 1000;

    public TouchGestures(Target target) {
        this.target = target;
        for (int i = 0; i < fingers.length; i++) fingers[i] = new Finger();
    }

    public void down(int id, float x, float y, long t) {
        if (id >= fingers.length) return;
        Finger f = fingers[id];
        f.isDown = true;
        f.locked = f.travelled = false;
        f.start = t;
        f.n = 0;
        f.flickFrom = Float.NaN;
        reanchor(f, x, y);
        remember(f, x, y, t);
    }

    private void reanchor(Finger f, float x, float y) {
        f.kind = UNDECIDED;
        f.startX = f.anchorX = x;
        f.startY = f.lowestY = y;
    }

    private void remember(Finger f, float x, float y, long t) {
        int i = f.n++ % 32;
        f.vx[i] = x;
        f.vy[i] = y;
        f.vt[i] = t;
    }

    public void moveTo(int id, float x, float y, long t) {
        if (id >= fingers.length || !fingers[id].isDown) return;
        Finger f = fingers[id];
        remember(f, x, y, t);
        if (Math.hypot(x - f.startX, y - f.startY) > DEAD_ZONE) f.travelled = true;
        if (f.kind == DONE) return;
        if (f.kind != SIDEWAYS && !f.locked && isFlick(f, x, y, t)) {
            softEnd(f);
            f.kind = DONE;
            target.action(Game.HARD);
            return;
        }
        if (f.kind == UNDECIDED) {
            float dx = Math.abs(x - f.startX), dy = y - f.startY;
            if (dx > DEAD_ZONE && dx >= Math.abs(dy)) f.kind = SIDEWAYS;
            else if (!f.locked && dy >= softDistance && dy > dx) {
                f.kind = SOFT;
                f.lowestY = y;
                reportSoft();
            }
        }
        if (f.kind == SIDEWAYS) drag(f, x);
        else if (f.kind == SOFT) {
            f.lowestY = Math.max(f.lowestY, y);
            if (y < f.lowestY - BACK_DISTANCE) {
                softEnd(f);
                reanchor(f, x, y);
            }
        }
    }

    private void drag(Finger f, float x) {
        while (Math.abs(x - f.anchorX) >= step) {
            int r = x > f.anchorX ? 1 : -1;
            if (!target.action(r > 0 ? Game.RIGHT : Game.LEFT)) {
                f.anchorX = x; // Move the anchor along at the wall, so moving back reacts at once.
                return;
            }
            f.anchorX += r * step;
        }
    }

    /** Is the finger fast enough, and has it gone far enough since it got fast? */
    private boolean isFlick(Finger f, float x, float y, long t) {
        // Oldest point inside the time window
        int oldest = -1;
        for (int k = f.n - 1; k >= 0 && k > f.n - 33; k--) {
            if (t - f.vt[k % 32] > WINDOW_MS) break;
            oldest = k % 32;
        }
        long dt = Math.max(t - f.vt[oldest], 8);
        float dy = y - f.vy[oldest], dx = Math.abs(x - f.vx[oldest]);
        if (dy < FLICK_DISTANCE || dy <= dx * 1.5f || dy * 1000 / dt < hardSpeed) {
            f.flickFrom = Float.NaN;
            return false;
        }
        if (Float.isNaN(f.flickFrom)) f.flickFrom = f.vy[oldest];
        return y - f.flickFrom >= hardDistance;
    }

    public void liftFinger(int id, float x, float y, long t) {
        if (id >= fingers.length || !fingers[id].isDown) return;
        moveTo(id, x, y, t);
        Finger f = fingers[id];
        boolean tap = f.kind == UNDECIDED && !f.travelled && t - f.start <= TAP_MS;
        softEnd(f);
        f.isDown = false;
        if (tap) target.action(f.startX < width / 2 ? Game.ROTATE_CCW : Game.ROTATE_CW);
    }

    public void cancel() {
        for (Finger f : fingers) {
            f.isDown = false;
            f.kind = UNDECIDED;
        }
        reportSoft();
    }

    /** The piece is gone, so this downward drag must not affect the next one. */
    public void pieceGone() {
        for (Finger f : fingers) {
            if (!f.isDown) continue;
            f.locked = true;
            if (f.kind == SOFT) f.kind = DONE;
        }
        reportSoft();
    }

    private void softEnd(Finger f) {
        if (f.kind != SOFT) return;
        f.kind = UNDECIDED;
        reportSoft();
    }

    private void reportSoft() {
        boolean on = false;
        for (Finger f : fingers) on |= f.isDown && f.kind == SOFT;
        target.softDrop(on);
    }
}

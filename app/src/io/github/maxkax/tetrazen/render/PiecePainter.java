package io.github.maxkax.tetrazen.render;

import io.github.maxkax.tetrazen.core.Piece;

public final class PiecePainter {
    // I J L O S T Z
    public static final int[] COLORS = {
        0xFF35C8E8, 0xFF3A5BE0, 0xFFF08A24, 0xFFF2CC30, 0xFF55C93F, 0xFFC23BD6, 0xFFE8384F
    };
    private static final int[] LIGHT = new int[7], DARK = new int[7];

    static {
        for (int i = 0; i < 7; i++) {
            LIGHT[i] = mix(COLORS[i], 0xFFFFFFFF, 0.4f);
            DARK[i] = mix(COLORS[i], 0xFF000000, 0.3f);
        }
    }

    private PiecePainter() {}

    public static int mix(int a, int b, float t) {
        int r = 0xFF000000;
        for (int s = 0; s <= 16; s += 8) {
            int x = a >> s & 255, y = b >> s & 255;
            r |= Math.round(x + (y - x) * t) << s;
        }
        return r;
    }

    public static int withAlpha(int color, float a) {
        return color & 0xFFFFFF | Math.round(255 * Math.max(0, Math.min(1, a))) << 24;
    }

    public static void block(Canvas2D c, int type, float x, float y, float g, boolean pale) {
        block(c, type, x, y, g, pale, 1);
    }

    public static void block(
            Canvas2D c, int type, float x, float y, float g, boolean pale, float opacity) {
        float r = Math.min(g * 0.08f, Math.max(1, g * 0.03f)), k = g * 0.13f;
        c.rect(
                x + r,
                y + r,
                x + g - r,
                y + g - r,
                withAlpha(pale ? 0xFF4A4E5A : COLORS[type], opacity));
        c.rect(x + r, y + r, x + g - r, y + k, withAlpha(pale ? 0xFF6A6F7D : LIGHT[type], opacity));
        c.rect(
                x + r,
                y + g - k,
                x + g - r,
                y + g - r,
                withAlpha(pale ? 0xFF363944 : DARK[type], opacity));
    }

    /** Ghost as one shape: edges only where the piece has no neighbor of its own. */
    public static void ghost(
            Canvas2D c, int type, int rotation, float left, float bottom, float g, Settings e) {
        int color =
                e.ghostColor == Settings.WHITE
                        ? 0xFFFFFFFF
                        : e.ghostColor == Settings.GRAY ? 0xFF8E94A3 : COLORS[type];
        float a = e.ghostOpacity / 100f;
        int[] z = Piece.cellsOf(type, rotation);
        float d = Math.max(2, g * 0.08f);
        for (int i = 0; i < 8; i += 2) {
            float x = left + z[i] * g, y = bottom - (z[i + 1] + 1) * g;
            if (e.ghostStyle != Settings.OUTLINE) {
                c.rect(
                        x,
                        y,
                        x + g,
                        y + g,
                        withAlpha(color, e.ghostStyle == Settings.BOTH ? a * 0.5f : a));
            }
            if (e.ghostStyle == Settings.FILLED) continue;
            boolean l = has(z, z[i] - 1, z[i + 1]), r = has(z, z[i] + 1, z[i + 1]);
            boolean o = has(z, z[i], z[i + 1] + 1), u = has(z, z[i], z[i + 1] - 1);
            if (!o) c.rect(x, y, x + g, y + d, withAlpha(color, a));
            if (!u) c.rect(x, y + g - d, x + g, y + g, withAlpha(color, a));
            if (!l) c.rect(x, o ? y : y + d, x + d, u ? y + g : y + g - d, withAlpha(color, a));
            if (!r)
                c.rect(x + g - d, o ? y : y + d, x + g, u ? y + g : y + g - d, withAlpha(color, a));
            // Inner corners where two edges of the neighbors meet
            for (int sx = -1; sx <= 1; sx += 2)
                for (int sy = -1; sy <= 1; sy += 2) {
                    if (!(sx < 0 ? l : r) || !(sy < 0 ? u : o) || has(z, z[i] + sx, z[i + 1] + sy))
                        continue;
                    float ex = sx < 0 ? x : x + g - d, ey = sy > 0 ? y : y + g - d;
                    c.rect(ex, ey, ex + d, ey + d, withAlpha(color, a));
                }
        }
    }

    /** Target cells as x, y on the board. */
    public static void target(
            Canvas2D c, int type, int[] slots, float left, float bottom, float g, boolean active) {
        float d = Math.max(2, g * 0.09f);
        for (int i = 0; i < 8; i += 2) {
            float x = left + slots[i] * g, y = bottom - (slots[i + 1] + 1) * g;
            c.rect(
                    x + 1,
                    y + 1,
                    x + g - 1,
                    y + g - 1,
                    withAlpha(COLORS[type], active ? 0.45f : 0.2f));
            if (!active) continue;
            if (!has(slots, slots[i], slots[i + 1] + 1)) c.rect(x, y, x + g, y + d, LIGHT[type]);
            if (!has(slots, slots[i], slots[i + 1] - 1))
                c.rect(x, y + g - d, x + g, y + g, LIGHT[type]);
            if (!has(slots, slots[i] - 1, slots[i + 1])) c.rect(x, y, x + d, y + g, LIGHT[type]);
            if (!has(slots, slots[i] + 1, slots[i + 1]))
                c.rect(x + g - d, y, x + g, y + g, LIGHT[type]);
        }
    }

    private static boolean has(int[] z, int x, int y) {
        for (int i = 0; i < 8; i += 2) if (z[i] == x && z[i + 1] == y) return true;
        return false;
    }

    /** Piece in spawn rotation, centered at (mx, my). */
    public static void centered(Canvas2D c, int type, float mx, float my, float g, boolean pale) {
        int[] z = Piece.cellsOf(type, 0);
        float bx = type == Piece.I || type == Piece.O ? 2 : 1.5f, by = type == Piece.I ? 2.5f : 2;
        for (int i = 0; i < 8; i += 2)
            block(c, type, mx + (z[i] - bx) * g, my - (z[i + 1] + 1 - by) * g, g, pale);
    }
}

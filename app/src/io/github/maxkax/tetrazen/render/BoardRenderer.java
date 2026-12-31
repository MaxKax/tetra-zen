package io.github.maxkax.tetrazen.render;

import io.github.maxkax.tetrazen.core.Board;
import io.github.maxkax.tetrazen.core.Game;
import io.github.maxkax.tetrazen.core.Lesson;
import io.github.maxkax.tetrazen.core.Mode;
import io.github.maxkax.tetrazen.core.Piece;
import io.github.maxkax.tetrazen.core.Rewind;
import io.github.maxkax.tetrazen.core.Training;

public final class BoardRenderer {
    public static final int FIELD = 0xFF090A0E,
            LINE = 0xFF1B1E28,
            FRAME = 0xFF3A3F4E,
            TEXT = 0xFFF1F3F8,
            MUTED = 0xFF949BAC,
            ACCENT = 0xFF35C8E8;
    private static final int TEXT_MS = 2600,
            FLASH_MS = 520,
            TRAIL_MS = 360,
            GUIDE_MS = 5000,
            FADE_OUT_MS = 2000,
            TINT_MS = 300,
            REBUILD_START_MS = 150,
            REBUILD_MS = 650,
            CLEAR_MS = 900,
            TAP_GUARD_MS = 250;

    /** Length of the ending after a round and between the rounds of a match. */
    public static final int ENDING_MS = 1300, SHORT_MS = 800;

    public Game game;
    public Settings e;
    public Training training;

    /** A rewind is running, the game waits. */
    public Rewind rewind;

    public int rewindMs;

    /** Board before a rebuild, the game waits. */
    private Board previous;

    private int rebuildMs, rebuildDuration;
    public boolean motion = true;

    /** Pixels per dp and font scale. */
    public float dp = 1, fontScale = 1;

    /** Only board and pieces, for the opponent. */
    public boolean small;

    /** Shown when the board was cleared completely. */
    public String cleared = "";

    private String hint = "", title = "", extraText = "", plus = "", level = "";
    private boolean hintGood;
    private int hintDuration = 1500, generated;
    private int[] flashRows = {};
    private long hintTime, flashTime, textTime, fallTime, fullTime, levelTime;
    private int fallType, fallRotation, fX, fallFrom, fallTo;
    private float fx, fy, cell;

    /** Active while endingDuration isn't 0. Stays until a new game is set. */
    private int endingDuration;

    private long endingTime;
    private boolean won;
    private String endingTitle = "";

    /** Zen: the full board that is sinking away. */
    private Board oldBoard;

    public static long now() {
        return System.nanoTime() / 1000000;
    }

    public void set(Game s) {
        game = s;
        flashTime = textTime = fallTime = fullTime = levelTime = 0;
        rewind = null;
        previous = oldBoard = null;
        endingDuration = 0;
        generated = s.attack() == null ? 0 : s.attack().generated();
    }

    public void hint(String s, boolean good) {
        hint = s;
        hintGood = good;
        hintDuration = Math.max(1500, rewind == null ? 0 : rewind.duration);
        hintTime = now();
    }

    public void playRewind(Rewind r) {
        rewind = r;
        rewindMs = 0;
    }

    public boolean isWaiting() {
        return rewind != null || previous != null;
    }

    public void endWait() {
        if (rewind != null) hintDuration = (int) Math.min(hintDuration, now() - hintTime + 400);
        rewind = null;
        previous = null;
    }

    public void wait(int ms) {
        if (rewind != null
                ? (rewindMs += ms) >= rewind.duration
                : previous != null && (rebuildMs += ms) >= rebuildDuration) endWait();
    }

    /**
     * Morphs from the old board to the new game's one. Call set() first, the game continues by
     * itself afterwards.
     */
    public void rebuild(Board old) {
        if (!motion) return;
        boolean grows = false, changed = false;
        for (int y = 0; y < Board.HEIGHT; y++)
            for (int x = 0; x < Board.WIDTH; x++) {
                int a = old.value(x, y), b = game.board.value(x, y);
                grows |= a == 0 && b != 0;
                changed |= a != b;
            }
        if (!changed) return;
        previous = old;
        rebuildMs = 0;
        rebuildDuration = grows ? REBUILD_START_MS + REBUILD_MS : TINT_MS;
    }

    /** Pieces that stay turn gray, extra ones vanish, new ones grow row by row from the bottom. */
    private void drawRebuild(Canvas2D c, float g) {
        int rows = 1;
        for (int y = 0; y < Board.VISIBLE_ROWS; y++)
            for (int x = 0; x < 10; x++)
                if (previous.value(x, y) == 0 && game.board.value(x, y) != 0) rows = y + 1;
        // Each row takes two fifths of the time, the next one starts before it is done.
        float tint = Math.min(1, rebuildMs / (float) TINT_MS),
                build = Math.max(0, rebuildMs - REBUILD_START_MS) / (float) REBUILD_MS;
        for (int y = 0; y < Board.VISIBLE_ROWS; y++)
            for (int x = 0; x < 10; x++) {
                int a = previous.value(x, y), b = game.board.value(x, y);
                float px = fx + x * g, py = fy - (y + 1) * g;
                if (a != 0) {
                    if (b != 0) PiecePainter.block(c, 0, px, py, g, true);
                    if (a == Board.PRESET && b != 0) continue;
                    PiecePainter.block(
                            c,
                            a == Board.PRESET ? 0 : a - 1,
                            px,
                            py,
                            g,
                            a == Board.PRESET,
                            1 - tint);
                } else if (b != 0) {
                    float t = Math.max(0, Math.min(1, (build - 0.6f * y / rows) / 0.4f)),
                            k = g * (1 - (1 - t) * (1 - t));
                    if (k > 0) PiecePainter.block(c, 0, px + (g - k) / 2, py + g - k, k, true, t);
                }
            }
    }

    public void hardDrop(int type, int rotation, int x, int startRow, int endRow) {
        fallType = type;
        fallRotation = rotation;
        fX = x;
        fallFrom = startRow;
        fallTo = endRow;
        fallTime = now();
    }

    public void scored(int[] rows, String title, String extraText, int score) {
        flashRows = rows;
        flashTime = textTime = now();
        this.title = title;
        this.extraText = extraText;
        plus = game.mode == Mode.VS ? "" : "+" + score;
    }

    public void boardFull() {
        fullTime = now();
        oldBoard = motion ? game.board.copy() : null;
    }

    /** Won: a wave of light runs across the board. Lost: the pieces turn gray and sink. */
    public void ending(boolean won, String title, int duration) {
        this.won = won;
        endingTitle = title;
        endingDuration = motion ? duration : 1;
        endingTime = now() - (motion ? 0 : 1);
        textTime = hintTime = levelTime = 0;
    }

    public boolean hasEnding() {
        return endingDuration > 0;
    }

    public boolean endingDone() {
        return endingDuration > 0 && now() - endingTime >= endingDuration;
    }

    public void hideEnding() {
        endingDuration = 0;
    }

    /** instant = false guards against the very touch that ended the round. */
    public void skipEnding(boolean instant) {
        if (endingDuration > 0 && (instant || now() - endingTime > TAP_GUARD_MS))
            endingTime = now() - endingDuration;
    }

    private float endingFraction() {
        return Math.min(1, (now() - endingTime) / (float) endingDuration);
    }

    private static float smooth(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** Row by row from the top: first gray, then sinking and fading. t goes from 0 to 1. */
    private void sink(Canvas2D c, Board f, float g, float t) {
        int top = 0;
        for (int y = 0; y < Board.VISIBLE_ROWS; y++)
            for (int x = 0; x < 10; x++) if (f.value(x, y) != 0) top = y;
        for (int y = 0; y <= top; y++) {
            float u = (t - 0.5f * (top - y) / (top + 1)) / 0.5f,
                    gray = smooth(u / 0.5f),
                    drop = smooth((u - 0.35f) / 0.65f);
            if (drop >= 1) continue;
            for (int x = 0; x < 10; x++) {
                int v = f.value(x, y);
                if (v == 0) continue;
                float px = fx + x * g, py = fy - (y + 1) * g + drop * g * 1.6f, a = 1 - drop;
                if (v != Board.PRESET && gray < 1)
                    PiecePainter.block(c, v - 1, px, py, g, false, a);
                if (v == Board.PRESET || gray > 0)
                    PiecePainter.block(c, 0, px, py, g, true, v == Board.PRESET ? a : a * gray);
            }
        }
    }

    private void shockwave(Canvas2D c, float g, float t) {
        float center = -5 + smooth(t / 0.75f) * (Board.VISIBLE_ROWS + 10);
        for (int y = 0; y < Board.VISIBLE_ROWS; y++) {
            float s = 1 - Math.abs(y + 0.5f - center) / 5;
            if (s <= 0) continue;
            s *= s;
            float o = fy - (y + 1) * g;
            c.rect(fx, o, fx + 10 * g, o + g, PiecePainter.withAlpha(ACCENT, 0.22f * s));
            for (int x = 0; x < 10; x++)
                if (game.board.value(x, y) != 0)
                    c.rect(
                            fx + x * g,
                            o,
                            fx + (x + 1) * g,
                            o + g,
                            PiecePainter.withAlpha(0xFFFFFFFF, 0.6f * s));
        }
    }

    private void drawEnding(Canvas2D c, float t) {
        float a = smooth((t - 0.4f) / 0.4f);
        if (a <= 0 || endingTitle.isEmpty()) return;
        if (won)
            c.rect(
                    fx,
                    fy - Board.VISIBLE_ROWS * cell,
                    fx + 10 * cell,
                    fy,
                    PiecePainter.withAlpha(FIELD, 0.45f * a));
        float f = dp * fontScale,
                g =
                        38
                                * Math.min(1, 9 * cell / Math.max(1, c.width(endingTitle, 38 * f)))
                                * (0.8f + 0.2f * a);
        c.text(
                endingTitle,
                fx + 5 * cell,
                fy - 11 * cell + g * f * 0.35f,
                g * f,
                PiecePainter.withAlpha(won ? ACCENT : TEXT, a),
                Canvas2D.CENTERED,
                8 * dp);
    }

    public void levelUp(String text) {
        level = text;
        levelTime = now();
    }

    /** First-round guide, ms played since it started. Returns false once it has faded out. */
    public boolean drawGuide(Canvas2D c, String s, int ms) {
        float a = Math.min(1, 1 - (ms - GUIDE_MS) / (float) FADE_OUT_MS);
        if (a <= 0) return false;
        drawLines(c, s, 14, 22, PiecePainter.withAlpha(TEXT, a));
        return true;
    }

    /** left and bottom are the corner of the board, g is the cell size. */
    public void draw(Canvas2D c, float left, float bottom, float g) {
        fx = left;
        fy = bottom;
        cell = g;
        float o = fy - g * Board.VISIBLE_ROWS, r = fx + g * 10, d = 2 * dp;
        c.rect(fx - d, o - d, r + d, fy + d, FRAME);
        c.rect(fx, o, r, fy, FIELD);
        // Anything above the top edge is hidden.
        c.pushClip(fx - d, o, r + d, fy);
        if (e.grid && !small) {
            float s = Math.max(1, dp * 0.6f);
            for (int i = 1; i < 10; i++)
                c.rect(fx + i * g - s / 2, o, fx + i * g + s / 2, fy, LINE);
            for (int i = 1; i < Board.VISIBLE_ROWS; i++)
                c.rect(fx, fy - i * g - s / 2, r, fy - i * g + s / 2, LINE);
        }
        Board shown = rewind == null ? game.board : rewind.move(rewindMs).previous;
        boolean lost = hasEnding() && !won;
        if (previous != null) drawRebuild(c, g);
        else if (lost) sink(c, shown, g, endingFraction());
        else
            for (int y = 0; y < Board.VISIBLE_ROWS; y++)
                for (int x = 0; x < 10; x++) {
                    int v = shown.value(x, y);
                    if (v != 0)
                        PiecePainter.block(
                                c,
                                v == Board.PRESET ? 0 : v - 1,
                                fx + x * g,
                                fy - (y + 1) * g,
                                g,
                                v == Board.PRESET);
                }
        long t = now();
        if (oldBoard != null) {
            float a = (t - fullTime) / (float) CLEAR_MS;
            if (a < 1) sink(c, oldBoard, g, a);
            else oldBoard = null;
        }
        if (training != null) drawTemplate(c);
        if (rewind != null) {
            int[] s = rewind.piece(rewindMs), z = Piece.cellsOf(s[0], s[1]);
            for (int i = 0; i < 8; i += 2)
                PiecePainter.block(
                        c, s[0], fx + (s[2] + z[i]) * g, fy - (s[3] + z[i + 1] + 1) * g, g, false);
        } else if (previous == null) {
            if (!small) drawTrail(c, t);
            if (game.active() && !lost) drawPiece(c);
            if (!small) drawFlash(c, t);
        }
        if (hasEnding() && won) shockwave(c, g, endingFraction());
        if (hasEnding()) {
            if (!small) drawEnding(c, endingFraction());
        } else if (!small) drawMessages(c, t);
        c.popClip();
    }

    private void drawPiece(Canvas2D c) {
        int type = game.type(), rotation = game.rotation(), g = game.ghostY();
        if (e.ghost && !small && g != game.y())
            PiecePainter.ghost(c, type, rotation, fx + game.x() * cell, fy - g * cell, cell, e);
        int[] z = Piece.cellsOf(type, rotation);
        float dim = game.groundFraction() * 0.35f;
        for (int i = 0; i < 8; i += 2) {
            float x = fx + (game.x() + z[i]) * cell, y = fy - (game.y() + z[i + 1] + 1) * cell;
            PiecePainter.block(c, type, x, y, cell, false);
            if (dim > 0) c.rect(x, y, x + cell, y + cell, PiecePainter.withAlpha(0xFF000000, dim));
        }
    }

    private void drawFlash(Canvas2D c, long t) {
        float b = 1 - (t - flashTime) / (float) FLASH_MS;
        if (b <= 0 || !e.effects || !motion) return;
        for (int y : flashRows) {
            float m = fy - (y + 0.5f) * cell,
                    h = cell * 0.5f * b,
                    badgeW = cell * 5 * (1.6f - 0.6f * b);
            c.rect(
                    fx + 5 * cell - badgeW,
                    m - h,
                    fx + 5 * cell + badgeW,
                    m + h,
                    PiecePainter.withAlpha(0xFFFFFFFF, b));
        }
    }

    /** Target cells: stage 1 highlights the current piece, stage 2 shows nothing. */
    private void drawTemplate(Canvas2D c) {
        Lesson.Phase v = training.template();
        if (v == null || isWaiting() || game.end() != Game.RUNNING) return;
        for (int type = 0; type < 7; type++) {
            int[] z = v.placements(type);
            if (z == null || game.board.value(z[0], z[1]) != 0) continue;
            boolean active =
                    training.stage == Training.SINGLE && game.active() && game.type() == type;
            PiecePainter.target(c, type, z, fx, fy, cell, active);
        }
    }

    private void drawTrail(Canvas2D c, long t) {
        float a = 1 - (t - fallTime) / (float) TRAIL_MS;
        if (a <= 0 || !e.effects || !motion || fallFrom == fallTo) return;
        int[] z = Piece.cellsOf(fallType, fallRotation);
        for (int s = 0; s < 4; s++) {
            int up = -1;
            for (int i = 0; i < 8; i += 2) if (z[i] == s) up = Math.max(up, z[i + 1]);
            if (up >= 0)
                c.rect(
                        fx + (fX + s) * cell,
                        fy - (fallFrom + up + 1) * cell,
                        fx + (fX + s + 1) * cell,
                        fy - (fallTo + up + 1) * cell,
                        PiecePainter.withAlpha(PiecePainter.COLORS[fallType], a * 0.22f));
        }
    }

    /**
     * All shapes of the course in gray, one below the other. Pieces of the phase are lighter, the
     * clearing piece has its color. The current one has a frame, finished ones a check mark.
     * Shrinks to fit the given rectangle.
     */
    public void drawShapes(
            Canvas2D c, float left, float top, float right, float bottom, float maxFontSize) {
        int n = training.course.phases.size(), all = 0, current = training.phase();
        for (Lesson.Phase p : training.course.phases) all += p.target.length;
        float f = maxFontSize * dp * fontScale, line = f * 1.35f, gap = 7 * dp, margin = 4 * dp;
        float g =
                Math.min(
                        (right - left - 2 * margin) / 10,
                        (bottom - top - n * (line + 2 * margin) - (n - 1) * gap) / all);
        if (g < dp) return;
        float y = top;
        for (int i = 0; i < n; i++) {
            String[] z = training.course.phases.get(i).target;
            int clearer = training.course.phases.get(i).clearer(training.stage);
            float h = line + 2 * margin + z.length * g, x0 = (left + right) / 2 - 5 * g;
            boolean active = i == current, done = i < current || active && training.isFullyBuilt();
            if (active)
                c.roundRect(
                        left - 1.5f * dp,
                        y - 1.5f * dp,
                        right + 1.5f * dp,
                        y + h + 1.5f * dp,
                        6 * dp,
                        ACCENT);
            c.roundRect(left, y, right, y + h, 5 * dp, FIELD);
            c.text(
                    i + 1 + (done ? " ✓" : ""),
                    left + margin + dp,
                    y + f * 1.1f,
                    f,
                    done ? 0xFF7CE06A : active ? TEXT : MUTED,
                    Canvas2D.LEFT,
                    0);
            for (int r = 0; r < z.length; r++)
                for (int x = 0; x < 10; x++) {
                    char k = z[r].charAt(x);
                    float px = x0 + x * g, py = y + line + margin + r * g, gutter = g * 0.06f;
                    // Light: pieces added in this phase
                    if (k != '.')
                        c.rect(
                                px + gutter,
                                py + gutter,
                                px + g - gutter,
                                py + g - gutter,
                                k == '#'
                                        ? 0xFF4A4E5A
                                        : clearer >= 0 && k == Piece.NAMES.charAt(clearer)
                                                ? PiecePainter.COLORS[clearer]
                                                : 0xFFB4BACA);
                }
            y += h + gap;
        }
    }

    private void drawMessages(Canvas2D c, long t) {
        float mx = fx + 5 * cell,
                a = Math.min(1, (TEXT_MS - (t - textTime)) / 800f),
                v = Math.min(1, (TEXT_MS - (t - fullTime)) / 800f);
        float h = Math.min(1, (hintDuration - (t - hintTime)) / 400f), f = dp * fontScale;
        if (h > 0)
            drawLines(
                    c,
                    (hintGood ? "✓ " : "↺ ") + hint,
                    11,
                    28,
                    PiecePainter.withAlpha(hintGood ? 0xFF7CE06A : 0xFFFF8A8F, h));
        if (v > 0) {
            c.text(
                    cleared,
                    mx,
                    fy - 11 * cell,
                    26 * f,
                    PiecePainter.withAlpha(TEXT, v),
                    Canvas2D.CENTERED,
                    0);
            return;
        }
        float l = Math.min(1, (TEXT_MS - (t - levelTime)) / 800f);
        if (l > 0 && e.effects)
            c.text(
                    level,
                    mx,
                    fy - 11 * cell,
                    34 * f * Math.min(1, 9.4f * cell / Math.max(1, c.width(level, 34 * f))),
                    PiecePainter.withAlpha(ACCENT, l),
                    Canvas2D.CENTERED,
                    6 * dp);
        if (a <= 0 || !e.effects) return;
        if (game.attack() != null && game.attack().generated() > generated) {
            plus = "+" + (game.attack().generated() - generated);
            generated = game.attack().generated();
        }
        float y = fy - 15.5f * cell, g = title.length() > 14 ? 24 : 28, s = 4 * dp;
        g *= Math.min(1, 9.4f * cell / Math.max(1, c.width(title, g * f)));
        c.text(
                title,
                mx,
                y,
                g * f,
                PiecePainter.withAlpha(title.contains("T-SPIN") ? 0xFFE58BF2 : TEXT, a),
                Canvas2D.CENTERED,
                s);
        c.text(
                extraText,
                mx,
                y + 22 * dp,
                16 * f,
                PiecePainter.withAlpha(0xFFF2CC30, a),
                Canvas2D.CENTERED,
                s);
        c.text(
                plus,
                mx,
                y + (extraText.isEmpty() ? 22 : 42) * dp,
                16 * f,
                PiecePainter.withAlpha(TEXT, a),
                Canvas2D.CENTERED,
                s);
    }

    /** Centered text (\n breaks lines), row cells above the floor, shrunk to the board width. */
    public void drawLines(Canvas2D c, String s, float row, float g, int color) {
        String[] z = s.split("\n");
        float f = dp * fontScale, wide = 1;
        for (String i : z) wide = Math.max(wide, c.width(i, g * f));
        g *= Math.min(1, 9.4f * cell / wide);
        for (int i = 0; i < z.length; i++)
            c.text(
                    z[i],
                    fx + 5 * cell,
                    fy - row * cell + i * g * 1.3f * f,
                    g * f,
                    color,
                    Canvas2D.CENTERED,
                    6 * dp);
    }

    /** Incoming rows: red arrives with the next piece, darker is still on its way. */
    public static void drawGarbage(
            Canvas2D c, Game s, float left, float bottom, float width, float g) {
        c.rect(left, bottom - 20 * g, left + width, bottom, FIELD);
        if (s.attack() == null) return;
        int all = Math.min(20, s.attack().pending()), now = s.attack().ready(s.time());
        for (int i = 0; i < all; i++)
            c.rect(
                    left,
                    bottom - (i + 1) * g + 1,
                    left + width,
                    bottom - i * g - 1,
                    i < now ? 0xFFE8384F : 0xFF7A4A28);
    }
}

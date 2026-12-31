package io.github.maxkax.tetrazen;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import io.github.maxkax.tetrazen.core.Board;
import io.github.maxkax.tetrazen.core.Duel;
import io.github.maxkax.tetrazen.core.Game;
import io.github.maxkax.tetrazen.core.KeyBindings;
import io.github.maxkax.tetrazen.core.Mode;
import io.github.maxkax.tetrazen.core.ReplayPlayer;
import io.github.maxkax.tetrazen.core.Rewind;
import io.github.maxkax.tetrazen.core.Training;
import io.github.maxkax.tetrazen.core.ZenLevel;
import io.github.maxkax.tetrazen.net.LanDuel;
import io.github.maxkax.tetrazen.render.BoardRenderer;
import io.github.maxkax.tetrazen.render.Canvas2D;
import io.github.maxkax.tetrazen.render.PiecePainter;
import io.github.maxkax.tetrazen.render.Settings;
import io.github.maxkax.tetrazen.render.Sounds;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

final class GameView extends View implements Game.Listener, TouchGestures.Target {
    interface Frame {
        void pause();

        void newRound();

        void finished();

        /** Called before each frame. Training checks the round here and may swap the game. */
        default void checkRound() {}

        /** The round is over and the ending starts. finished() follows later. */
        default void onGameOver() {}

        /** Keys bound to the action, empty when playing by touch. */
        String keysFor(int action);
    }

    private static final int T_180 = 0,
            T_HOLD = 1,
            T_LEFT = 2,
            T_RIGHT = 3,
            T_MENU = 4,
            T_RESTART = 5,
            BUTTONS = 6;
    private static final int FIELD = BoardRenderer.FIELD,
            TEXT = BoardRenderer.TEXT,
            MUTED = BoardRenderer.MUTED;

    /** Width of the garbage bar and size of the opponent's board relative to ours. */
    private static final float GARBAGE_BAR = 8, OPPONENT_SCALE = 0.36f;

    /** Width of the column to the right of the board in dp. */
    private static final float COLUMN = 62, COLUMN_MAX = 84;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final AndroidCanvas canvas = new AndroidCanvas();
    private final BoardRenderer renderer = new BoardRenderer(), opponent = new BoardRenderer();
    private final TouchGestures gestures = new TouchGestures(this);
    private final float dp;
    private final Frame frame;
    private Game game;
    private Settings e;
    private boolean running, asking;
    private int countdown;

    /** Held directions left and right, from keys and touch. */
    private final int[] heldDirections = new int[2];

    private int softKeys;
    private boolean softGesture;
    private Training training;

    /** At most one of these is set. */
    private Duel duel;

    private ReplayPlayer player;
    private boolean matchShown;
    float speed = 1;

    /** Space below the board for the replay controls in dp. */
    float footerDp = 92;

    private String[] names = {"", ""};
    private int[] wins = {0, 0};
    private float gx, gy, gz;
    private String headerTitle = "", headerText = "";
    private List<String> headerLines = new ArrayList<>();
    private float headerSize = 14;
    private final Feedback feedback;
    private final float fontFactor;

    /** Playing time since the first-round guide appeared, -1 = already shown. */
    private int guideMs;

    private static final int GUIDE_DONE = 15;
    private long lastFrame, rest;
    private int top, bottom;
    private float cell, fx, fy;
    private boolean sideways;

    /** Left edge and width of the right column, 0 = none. */
    private float sx, sb;

    private final RectF[] rects = new RectF[BUTTONS];

    /** Pointer id per button, -1 = free. */
    private final int[] pressed = {-1, -1, -1, -1, -1, -1};

    GameView(Context c, Frame frame) {
        super(c);
        this.frame = frame;
        dp = getResources().getDisplayMetrics().density;
        for (int i = 0; i < BUTTONS; i++) rects[i] = new RectF();
        setContentDescription(c.getString(R.string.field));
        feedback = new Feedback(c);
        fontFactor = Math.max(1, Math.min(1.2f, getResources().getConfiguration().fontScale));
        renderer.dp = opponent.dp = dp;
        renderer.fontScale = fontFactor;
        renderer.cleared = c.getString(R.string.cleared);
        opponent.small = true;
        guideMs = BaseActivity.generalPrefs(c).getInt("guide", 0) == GUIDE_DONE ? -1 : 0;
    }

    void set(Game s, Settings e, int countdown) {
        this.countdown = countdown;
        duel = null;
        player = null;
        bind(s);
        settings(e);
    }

    void set(Duel d, Settings e) {
        duel = d;
        matchShown = false;
        player = null;
        names = new String[] {d.name(0), d.name(1)};
        bind(d.game(0));
        opponent.set(d.game(1));
        countdown = d.countdown();
        settings(e);
    }

    /** Call again after every jump, the games are new objects then. */
    void set(ReplayPlayer w, String[] names, int[] wins, Settings e) {
        player = w;
        duel = null;
        this.names = names;
        this.wins = wins;
        countdown = 0;
        bind(w.game(0));
        if (w.cells() > 1) opponent.set(w.game(1));
        settings(e);
    }

    private void bind(Game s) {
        game = s;
        renderer.set(s);
        s.setListener(this);
    }

    private boolean twoBoards() {
        return duel != null || player != null && player.cells() > 1;
    }

    private boolean runsAlways() {
        return duel instanceof LanDuel;
    }

    /** Heading and task above the board. */
    void exercise(Training t, String title, String task) {
        training = renderer.training = t;
        headerTitle = title;
        headerText = task;
        wrapHeader();
    }

    /**
     * Wraps the task before the restart button. Two lines at most if the font doesn't get smaller
     * than 12.
     */
    private void wrapHeader() {
        float space = rects[T_RESTART].left + 8 * dp - Math.max(fx, 12 * dp);
        if (space <= 0) return;
        headerSize = 14;
        do headerLines = wrap(headerText, headerSize, space);
        while (headerLines.size() > 2 && (headerSize -= 0.5f) * fontFactor >= 12);
    }

    private List<String> wrap(String text, float g, float space) {
        List<String> z = new ArrayList<>();
        StringBuilder s = new StringBuilder();
        for (String w : text.split(" ")) {
            if (s.length() > 0 && canvas.width(s + " " + w, g * dp * fontFactor) > space) {
                z.add(s.toString());
                s.setLength(0);
            }
            s.append(s.length() == 0 ? "" : " ").append(w);
        }
        z.add(s.toString());
        return z;
    }

    void hint(String s, boolean good) {
        renderer.hint(s, good);
    }

    void ending(boolean won, String title) {
        renderer.ending(won, title, BoardRenderer.ENDING_MS);
    }

    /** Returns false if no ending is running. */
    boolean skipEnding() {
        if (!renderer.hasEnding() || !running || duel != null && duel.state() != Duel.MATCH_OVER)
            return false;
        renderer.skipEnding(true);
        return true;
    }

    void sound(int what) {
        feedback.play(what);
    }

    void release() {
        feedback.release();
    }

    /** Shows moves backwards while the game waits. A touch or key skips it. */
    void playRewind(Rewind r) {
        if (r.duration == 0 || !renderer.motion) return;
        releaseAll();
        renderer.playRewind(r);
    }

    /** Animates the change to the new board after set() put in the new game. */
    void rebuild(Board old) {
        renderer.rebuild(old);
        if (renderer.isWaiting()) releaseAll();
    }

    void settings(Settings e) {
        this.e = renderer.e = opponent.e = e;
        feedback.settings(e);
        renderer.motion = ValueAnimator.areAnimatorsEnabled();
        relayout();
        invalidate();
    }

    void setRunning(boolean on) {
        running = on;
        asking = false;
        lastFrame = 0;
        // Marathon goes on in the same game.
        if (on && duel == null) renderer.hideEnding();
        releaseAll();
        invalidate();
    }

    private void releaseAll() {
        gestures.cancel();
        Arrays.fill(pressed, -1);
        heldDirections[0] = heldDirections[1] = softKeys = 0;
        if (game == null) return;
        if (player != null) return;
        game.setDirection(0);
        game.setSoftDrop(false);
    }

    boolean asking() {
        return asking;
    }

    /** The first press asks, the second one confirms. */
    private void restartPressed() {
        if (asking) {
            frame.newRound();
            return;
        }
        running = false;
        releaseAll();
        asking = true;
        invalidate();
    }

    void dismissQuestion() {
        setRunning(true);
    }

    void margins(int top, int bottom) {
        this.top = top;
        this.bottom = bottom;
        relayout();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oldH) {
        relayout();
    }

    private void relayout() {
        int w = getWidth(), h = getHeight();
        if (w == 0 || e == null) return;
        boolean twoBoards = twoBoards(),
                above = twoBoards && e.opponentPosition == Settings.TOP_SIDE;
        // No room for another column next to the opponent.
        sideways = e.nextPosition == Settings.RIGHT && (!twoBoards || above);
        boolean hasColumn = sideways || training != null;
        float header = top + (above ? sideways ? 146 : 162 : sideways ? 54 : 114) * dp,
                footer = Math.max(bottom, 12 * dp) + footerDp * dp;
        float barWidth = twoBoards ? (GARBAGE_BAR + 3) * dp : 0,
                columns = twoBoards && !above ? 10 + 10 * OPPONENT_SCALE : 10;
        float space = w - 16 * dp - barWidth - (twoBoards && !above || hasColumn ? 8 * dp : 0);
        cell =
                (float)
                        Math.floor(
                                Math.min(
                                        (space - (hasColumn ? COLUMN * dp : 0)) / columns,
                                        (h - header - footer) / Board.VISIBLE_ROWS));
        sb = hasColumn ? Math.min(COLUMN_MAX * dp, space - 10 * cell) : 0;
        float height = cell * Board.VISIBLE_ROWS,
                totalWidth =
                        cell * columns
                                + barWidth
                                + sb
                                + (twoBoards && !above || hasColumn ? 8 * dp : 0);
        fx = (w - totalWidth) / 2 + barWidth;
        fy = header + (h - header - footer - height) / 2 + height;
        sx = fx + 10 * cell + 8 * dp;
        if (above) {
            // Next to the menu button, so our own board gets as big as possible.
            gz = 128 * dp / Board.VISIBLE_ROWS;
            gx = w - (player == null ? 56 : 64) * dp - 10 * gz;
            gy = top + 134 * dp;
        } else {
            gz = cell * OPPONENT_SCALE;
            gx = fx + 10 * cell + 8 * dp;
            gy = fy - height + 22 * dp + gz * Board.VISIBLE_ROWS;
        }
        float bh = 72 * dp,
                tb = Math.min(116 * dp, (w - 48 * dp) / (e.arrows ? 4 : 2)),
                l = 8 * dp,
                lowest = h - Math.max(bottom, 12 * dp) - bh - 12 * dp;
        // Halfway up to the board, but still in reach of the thumbs.
        float ty = lowest - Math.max(0, Math.min(40 * dp, (lowest - fy - 8 * dp) / 2));
        rects[T_180].set(w / 2f - l / 2 - tb, ty, w / 2f - l / 2, ty + bh);
        rects[T_HOLD].set(w / 2f + l / 2, ty, w / 2f + l / 2 + tb, ty + bh);
        if (e.arrows) {
            rects[T_LEFT].set(w / 2f - l * 1.5f - 2 * tb, ty, w / 2f - l * 1.5f - tb, ty + bh);
            rects[T_RIGHT].set(w / 2f + l * 1.5f + tb, ty, w / 2f + l * 1.5f + 2 * tb, ty + bh);
        } else {
            rects[T_LEFT].setEmpty();
            rects[T_RIGHT].setEmpty();
        }
        rects[T_MENU].set(w - 54 * dp, top, w, top + 48 * dp);
        rects[T_RESTART].set(w - 106 * dp, top, w - 56 * dp, top + 48 * dp);
        if (twoBoards) rects[T_RESTART].setEmpty();
        if (player != null) for (RectF t : rects) t.setEmpty();
        wrapHeader();
        gestures.width = w / dp;
        gestures.step = cell / dp * 100 / e.sensitivity;
        gestures.softDistance = e.softDistance;
        gestures.hardDistance = e.hardDistance;
        gestures.hardSpeed = e.hardSpeed;
    }

    @Override
    public boolean action(int a) {
        return isOpen() && game.action(a);
    }

    private boolean isOpen() {
        return running
                && countdown <= 0
                && !renderer.isWaiting()
                && (duel == null || duel.isOpen());
    }

    @Override
    public void softDrop(boolean on) {
        softGesture = on;
        soft();
    }

    private void soft() {
        if (game != null) game.setSoftDrop(!renderer.isWaiting() && (softGesture || softKeys > 0));
    }

    /** 0 left, 1 right. The one pressed last wins. */
    private void direction(int r, boolean on) {
        heldDirections[r] = Math.max(0, heldDirections[r] + (on ? 1 : -1));
        int next = on ? r : heldDirections[r] > 0 ? r : heldDirections[1 - r] > 0 ? 1 - r : -1;
        if (isOpen()) game.setDirection(next < 0 ? 0 : next == 0 ? -1 : 1);
    }

    void onKey(int a, boolean on) {
        if (asking) {
            if (on) {
                if (a == KeyBindings.NEW) restartPressed();
                else dismissQuestion();
            }
            return;
        }
        if (!running) return;
        if (on && renderer.hasEnding()) renderer.skipEnding(false);
        if (renderer.isWaiting()) {
            if (on) renderer.endWait();
            return;
        }
        switch (a) {
            case KeyBindings.LEFT:
                direction(0, on);
                break;
            case KeyBindings.RIGHT:
                direction(1, on);
                break;
            case KeyBindings.SOFT:
                softKeys = Math.max(0, softKeys + (on ? 1 : -1));
                soft();
                break;
            case KeyBindings.NEW:
                if (on && duel == null) restartPressed();
                break;
            case KeyBindings.HARD:
                if (on) action(Game.HARD);
                break;
            case KeyBindings.CCW:
                if (on) action(Game.ROTATE_CCW);
                break;
            case KeyBindings.CW:
                if (on) action(Game.ROTATE_CW);
                break;
            case KeyBindings.ROTATE_180:
                if (on) action(Game.ROTATE_180);
                break;
            case KeyBindings.HOLD:
                if (on) action(Game.HOLD);
                break;
        }
    }

    /** The answer has to start with a new touch. */
    private boolean answering;

    @Override
    public boolean onTouchEvent(MotionEvent m) {
        int i = m.getActionIndex(), id = m.getPointerId(i);
        float x = m.getX(i), y = m.getY(i);
        if (asking) {
            if (m.getActionMasked() == MotionEvent.ACTION_DOWN) answering = true;
            else if (m.getActionMasked() == MotionEvent.ACTION_UP && answering) {
                answering = false;
                if (rects[T_RESTART].contains(x, y)) restartPressed();
                else dismissQuestion();
            }
            return true;
        }
        if (!running || game == null || player != null) return true;
        if (renderer.hasEnding() && m.getActionMasked() == MotionEvent.ACTION_DOWN)
            renderer.skipEnding(false);
        if (renderer.isWaiting()
                && m.getActionMasked() == MotionEvent.ACTION_DOWN
                && !rects[T_MENU].contains(x, y)) {
            renderer.endWait();
            return true;
        }
        switch (m.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                gestures.cancel();
                requestUnbufferedDispatch(m);
            case MotionEvent.ACTION_POINTER_DOWN:
                for (int t = 0; t < BUTTONS; t++)
                    if (rects[t].contains(x, y)) {
                        if (pressed[t] < 0) {
                            pressed[t] = id;
                            press(t);
                        }
                        return true;
                    }
                gestures.down(id, x / dp, y / dp, m.getEventTime());
                break;
            case MotionEvent.ACTION_MOVE:
                for (int h = 0; h < m.getHistorySize(); h++)
                    for (int k = 0; k < m.getPointerCount(); k++)
                        gestures.moveTo(
                                m.getPointerId(k),
                                m.getHistoricalX(k, h) / dp,
                                m.getHistoricalY(k, h) / dp,
                                m.getHistoricalEventTime(h));
                for (int k = 0; k < m.getPointerCount(); k++)
                    gestures.moveTo(
                            m.getPointerId(k), m.getX(k) / dp, m.getY(k) / dp, m.getEventTime());
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                for (int t = 0; t < BUTTONS; t++)
                    if (pressed[t] == id) {
                        pressed[t] = -1;
                        letGo(t, x, y);
                        return true;
                    }
                gestures.liftFinger(id, x / dp, y / dp, m.getEventTime());
                break;
            case MotionEvent.ACTION_CANCEL:
                releaseAll();
                break;
        }
        return true;
    }

    private void press(int t) {
        if (t == T_180) action(Game.ROTATE_180);
        else if (t == T_HOLD) action(Game.HOLD);
        else if (t == T_LEFT) direction(0, true);
        else if (t == T_RIGHT) direction(1, true);
    }

    private void letGo(int t, float x, float y) {
        if (t == T_MENU) {
            if (rects[t].contains(x, y)) frame.pause();
        } else if (t == T_RESTART) {
            if (rects[t].contains(x, y)) {
                answering = false;
                restartPressed();
            }
        } else if (t == T_LEFT || t == T_RIGHT) direction(t - T_LEFT, false);
    }

    @Override
    public void pieceGone() {
        gestures.pieceGone();
    }

    @Override
    public void hardDrop(int type, int rotation, int x, int startRow, int endRow) {
        renderer.hardDrop(type, rotation, x, startRow, endRow);
    }

    @Override
    public void scored(int[] rows, String title, String extraText, int score) {
        renderer.scored(rows, title, extraText, score);
        feedback.lineClear(Sounds.lineClear(title, rows.length), game.combo(), game.b2bRun());
    }

    @Override
    public void event(int what) {
        if (what == Game.LOCKED) feedback.play(Sounds.DROP);
        else if (what == Game.LEVEL_UP) {
            renderer.levelUp("LEVEL " + ZenLevel.level(game.score()));
            feedback.play(Sounds.LEVEL);
        }
    }

    @Override
    public void boardFull() {
        renderer.boardFull();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (game == null || cell <= 0) return;
        canvas.on(c);
        long now = System.nanoTime();
        if (running || runsAlways()) {
            if (lastFrame != 0) {
                rest +=
                        (long)
                                (Math.min(now - lastFrame, 100000000L)
                                        * (double) (player != null ? speed : 1));
                int ms = (int) (rest / 1000000);
                rest %= 1000000;
                advance(ms);
            }
            lastFrame = now;
            if (!renderer.isWaiting()) frame.checkRound();
            if (duel == null && player == null && training == null && game.end() != Game.RUNNING) {
                if (!renderer.hasEnding()) {
                    releaseAll();
                    boolean reached = game.end() == Game.GOAL;
                    ending(
                            reached,
                            getContext()
                                    .getString(
                                            !reached
                                                    ? R.string.over
                                                    : game.mode == Mode.BLITZ
                                                            ? R.string.time_up
                                                            : R.string.goal));
                    frame.onGameOver();
                } else if (renderer.endingDone()) {
                    running = false;
                    post(frame::finished);
                }
            }
            if (duel != null
                    && !matchShown
                    && duel.state() == Duel.MATCH_OVER
                    && (!renderer.hasEnding() || renderer.endingDone())) {
                matchShown = true;
                post(frame::finished);
            }
        }
        header(c);
        renderer.draw(canvas, fx, fy, cell);
        if (sb > 0) drawColumn();
        if (running && countdown <= 0 && guideMs >= 0 && hasGuide()) drawGuide();
        if (twoBoards()) drawMatch();
        if (player == null) drawButtons(c);
        if (countdown > 0)
            text(
                    String.valueOf(countdown / 700 + 1),
                    fx + 5 * cell,
                    fy - 10 * cell,
                    96,
                    TEXT,
                    Canvas2D.CENTERED);
        if (asking) ask(c);
        if (running || runsAlways()) postInvalidateOnAnimation();
    }

    private void advance(int ms) {
        if (player != null) {
            player.step(ms);
            return;
        }
        if (duel != null) {
            int previous = duel.state();
            duel.advance(ms);
            if (duel.game(0) != game) bind(duel.game(0));
            if (duel.game(1) != opponent.game) opponent.set(duel.game(1));
            countdown = duel.state() == Duel.RUNNING ? duel.countdown() : 0;
            if (previous == Duel.RUNNING && duel.state() != Duel.RUNNING && duel.winner() >= 0)
                feedback.play(duel.winner() == 0 ? Sounds.SUCCESS : Sounds.WRONG);
            // Giving up and losing the connection have no ending animation.
            if (previous == Duel.RUNNING
                    && duel.state() != Duel.RUNNING
                    && (duel.game(0).end() != Game.RUNNING || duel.game(1).end() != Game.RUNNING)) {
                int s = duel.winner();
                renderer.ending(
                        s == 0,
                        getContext()
                                .getString(
                                        s == 0
                                                ? R.string.vs_round_won
                                                : s == 1
                                                        ? R.string.vs_round_lost
                                                        : R.string.vs_round_draw),
                        BoardRenderer.SHORT_MS);
                opponent.ending(s == 1, "", BoardRenderer.SHORT_MS);
            }
            return;
        }
        if (countdown > 0) countdown -= ms;
        else if (renderer.isWaiting()) renderer.wait(ms);
        else {
            game.step(ms);
            if (guideMs >= 0 && hasGuide()) guideMs += ms;
        }
    }

    private void text(String s, float x, float y, float g, int color, int rotation) {
        canvas.text(s, x, y, g * dp * fontFactor, color, rotation, 0);
    }

    /**
     * The header starts above the left edge of the board. Next to an opponent it needs the full
     * width.
     */
    private float headerMargin() {
        return twoBoards() && e.opponentPosition == Settings.TOP_SIDE
                ? 12 * dp
                : Math.max(fx, 12 * dp);
    }

    private void header(Canvas c) {
        float w = getWidth(), margin = headerMargin(), y = top + 18 * dp;
        if (training != null) exerciseHeader(margin);
        else if (twoBoards()) drawMatchScore(margin);
        else drawValues(w, margin, y);
        if (!rects[T_MENU].isEmpty()) menuIcon(c);
        if (!rects[T_RESTART].isEmpty()) restartIcon(c);
        if (sideways) return;

        if (twoBoards() && e.opponentPosition == Settings.TOP_SIDE) w = gx - 10 * dp + margin;
        float holdTop = top + 50 * dp, holdBottom = top + 108 * dp, hb = 64 * dp;
        p.setColor(FIELD);
        c.drawRoundRect(margin, holdTop, margin + hb, holdBottom, 6 * dp, 6 * dp, p);
        float nx = margin + hb + 8 * dp;
        c.drawRoundRect(nx, holdTop, w - margin, holdBottom, 6 * dp, 6 * dp, p);
        text("HOLD", margin + 6 * dp, holdTop + 14 * dp, 12, MUTED, Canvas2D.LEFT);
        text("NEXT", nx + 6 * dp, holdTop + 14 * dp, 12, MUTED, Canvas2D.LEFT);
        float my = (holdTop + holdBottom) / 2 + 7 * dp;
        if (game.hold() >= 0)
            PiecePainter.centered(
                    canvas, game.hold(), margin + hb / 2, my, 12 * dp, !game.isHoldFree());
        float space = (w - margin - nx - 4 * dp) / e.next, g = Math.min(12 * dp, space / 4.4f);
        for (int i = 0; i < e.next && game.next(i) >= 0; i++)
            PiecePainter.centered(
                    canvas,
                    game.next(i),
                    nx + 2 * dp + space * (i + 0.5f),
                    my,
                    i == 0 ? Math.min(g * 1.15f, space / 4.1f) : g,
                    false);
    }

    private void drawColumn() {
        float o = fy - cell * Board.VISIBLE_ROWS,
                r = sx + sb,
                m = sx + sb / 2,
                g = Math.min(14 * dp, (sb - 8 * dp) / 4.4f);
        if (sideways) {
            float step = 3 * g, header = 18 * dp, u = o + header + e.next * step;
            canvas.roundRect(sx, o, r, u, 6 * dp, FIELD);
            text("NEXT", sx + 6 * dp, o + 14 * dp, 12, MUTED, Canvas2D.LEFT);
            for (int i = 0; i < e.next && game.next(i) >= 0; i++)
                PiecePainter.centered(
                        canvas, game.next(i), m, o + header + (i + 0.45f) * step, g, false);
            o = u + 8 * dp;
            canvas.roundRect(sx, o, r, o + header + 2.6f * g, 6 * dp, FIELD);
            text("HOLD", sx + 6 * dp, o + 14 * dp, 12, MUTED, Canvas2D.LEFT);
            if (game.hold() >= 0)
                PiecePainter.centered(
                        canvas, game.hold(), m, o + header + 1.2f * g, g, !game.isHoldFree());
            o += header + 2.6f * g + 10 * dp;
        }
        if (training != null) renderer.drawShapes(canvas, sx, o, r, fy, 12);
    }

    private void drawValues(float w, float margin, float y) {
        Mode m0 = game.mode;
        boolean lines = m0 == Mode.LINES40;
        int target = game.endless() ? 0 : m0.goalLines;
        String[] values = {
            lines ? RoundStore.time(game.time(), false) : String.valueOf(game.score()),
            m0 == Mode.BLITZ
                    ? RoundStore.time(m0.timeLimitMs - game.time() + 999, false)
                    : game.lineCount() + (target > 0 ? "/" + target : ""),
            lines
                    ? String.valueOf(game.score())
                    : String.valueOf(m0 == Mode.ZEN ? ZenLevel.level(game.score()) : game.level())
        };
        int[] names = {
            lines ? R.string.time : R.string.score,
            m0 == Mode.BLITZ ? R.string.time_left : R.string.lines,
            lines ? R.string.score : R.string.level
        };
        float[] xe = {margin, w * 0.33f, w * 0.58f};
        for (int i = 0; i < 3; i++) {
            text(getContext().getString(names[i]), xe[i], y - 4 * dp, 12, MUTED, Canvas2D.LEFT);
            // Zen scores keep growing, so shrink long numbers.
            float
                    space =
                            (i < 2
                                            ? xe[i + 1]
                                            : rects[T_RESTART].isEmpty()
                                                    ? w
                                                    : rects[T_RESTART].left)
                                    - xe[i]
                                    - 10 * dp,
                    textWidth = canvas.width(values[i], 20 * dp * fontFactor);
            text(
                    values[i],
                    xe[i],
                    y + 16 * dp,
                    20 * Math.min(1, space / Math.max(1, textWidth)),
                    TEXT,
                    Canvas2D.LEFT);
        }
        if (m0 != Mode.ZEN) return;
        float b = 56 * dp, by = y + 22 * dp;
        canvas.roundRect(xe[2], by, xe[2] + b, by + 4 * dp, 2 * dp, BoardRenderer.FRAME);
        float full = b * ZenLevel.fraction(game.score());
        if (full > dp)
            canvas.roundRect(xe[2], by, xe[2] + full, by + 4 * dp, 2 * dp, BaseActivity.ACCENT);
    }

    private void drawMatchScore(float margin) {
        if (duel != null) wins = duel.wins;
        float y = top + 22 * dp,
                x = margin,
                f = dp * fontFactor,
                space =
                        (e.opponentPosition == Settings.TOP_SIDE
                                        ? gx - 10 * dp
                                        : rects[T_MENU].isEmpty()
                                                ? getWidth() - margin
                                                : rects[T_MENU].left)
                                - margin;
        String center = " " + wins[0] + " : " + wins[1] + " ";
        float g = 20, textWidth = canvas.width(names[0] + center + names[1], g * f);
        g *= Math.min(1, space / textWidth);
        text(names[0], x, y, g, BaseActivity.ACCENT, Canvas2D.LEFT);
        x += canvas.width(names[0], g * f);
        text(center, x, y, g, TEXT, Canvas2D.LEFT);
        text(names[1], x + canvas.width(center, g * f), y, g, MUTED, Canvas2D.LEFT);
        if (duel != null)
            text(
                    getContext().getString(R.string.vs_first_to, duel.winsNeeded),
                    margin,
                    y + 18 * dp,
                    13,
                    MUTED,
                    Canvas2D.LEFT);
    }

    private void drawMatch() {
        boolean above = e.opponentPosition == Settings.TOP_SIDE;
        if (!above)
            text(
                    brief(names[1], 10 * gz),
                    gx,
                    gy - gz * Board.VISIBLE_ROWS - 7 * dp,
                    14,
                    MUTED,
                    Canvas2D.LEFT);
        opponent.draw(canvas, gx, gy, gz);
        BoardRenderer.drawGarbage(
                canvas, game, fx - (GARBAGE_BAR + 3) * dp, fy, GARBAGE_BAR * dp, cell);
        int chain = game.attack().chain(), surge = game.attack().surge();
        String[] w = {
            String.valueOf(chain),
            String.valueOf(surge),
            String.format(Locale.ROOT, "%.0f", Duel.attackPerMinute(game)),
            String.format(Locale.ROOT, "%.2f", Duel.piecesPerSecond(game))
        };
        int[] n = {R.string.vs_chain, R.string.vs_surge, R.string.vs_apm, R.string.vs_pps};
        for (int i = 0; i < 4; i++) {
            // Two by two above the board, or all in one row if hold and next are up there too.
            float margin = headerMargin(), x = gx, y = gy + (24 + i * 44) * dp;
            if (above) {
                x =
                        margin
                                + (sideways
                                                ? i % 2 * 0.5f
                                                : new float[] {0, 0.24f, 0.55f, 0.76f}[i])
                                        * (gx - 10 * dp - margin);
                y = top + (sideways ? 68 + i / 2 * 44 : 126) * dp;
            }
            text(getContext().getString(n[i]), x, y, 12, MUTED, Canvas2D.LEFT);
            text(w[i], x, y + 20 * dp, 20, i == 1 && surge > 0 ? 0xFFF2CC30 : TEXT, Canvas2D.LEFT);
        }
        if (duel instanceof LanDuel && ((LanDuel) duel).isWaiting())
            renderer.drawLines(
                    canvas,
                    getContext()
                            .getString(
                                    R.string.lan_waiting,
                                    names[1],
                                    ((LanDuel) duel).patience() / 1000),
                    11,
                    22,
                    TEXT);
    }

    private String brief(String s, float space) {
        while (s.length() > 3 && canvas.width(s, 14 * dp * fontFactor) > space)
            s = s.substring(0, s.length() - 2) + "…";
        return s;
    }

    private void exerciseHeader(float margin) {
        float y = top + 11 * dp;
        text(headerTitle, margin, y, 13, BaseActivity.ACCENT, Canvas2D.LEFT);
        for (int i = 0; i < headerLines.size(); i++)
            text(
                    headerLines.get(i),
                    margin,
                    y + (i + 1) * 16 * dp,
                    headerSize,
                    TEXT,
                    Canvas2D.LEFT);
    }

    private void menuIcon(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(pressed[T_MENU] >= 0 ? TEXT : MUTED);
        RectF m = rects[T_MENU];
        for (int i = -1; i <= 1; i++)
            c.drawRoundRect(
                    m.centerX() - 10 * dp,
                    m.centerY() + i * 7 * dp - dp,
                    m.centerX() + 10 * dp,
                    m.centerY() + i * 7 * dp + dp,
                    dp,
                    dp,
                    p);
    }

    private void restartIcon(Canvas c) {
        RectF r = rects[T_RESTART];
        float x = r.centerX(), y = r.centerY(), g = 9 * dp;
        if (asking) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(BaseActivity.ACCENT);
            c.drawCircle(x, y, 18 * dp, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth((asking ? 3 : 2.2f) * dp);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(asking ? BaseActivity.BACKGROUND : pressed[T_RESTART] >= 0 ? TEXT : MUTED);
        if (asking) {
            c.drawLine(x - 8 * dp, y, x - 2 * dp, y + 6 * dp, p);
            c.drawLine(x - 2 * dp, y + 6 * dp, x + 8 * dp, y - 6 * dp, p);
        } else {
            c.drawArc(x - g, y - g, x + g, y + g, -20, 290, false, p);
            float ex = x + g * 0.94f, ey = y - g * 0.34f;
            c.drawLine(ex, ey, ex + 1.5f * dp, ey - 6 * dp, p);
            c.drawLine(ex, ey, ex - 6 * dp, ey - 1.5f * dp, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private void ask(Canvas c) {
        float mx = fx + 5 * cell, my = fy - 11 * cell;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xD00E1016);
        c.drawRect(fx, fy - Board.VISIBLE_ROWS * cell, fx + 10 * cell, fy, p);
        text(
                getContext()
                        .getString(
                                game.mode == Mode.ZEN
                                        ? R.string.clear_ask
                                        : R.string.new_round_ask),
                mx,
                my,
                28,
                TEXT,
                Canvas2D.CENTERED);
        String h = getContext().getString(R.string.new_round_hint);
        int comma = h.indexOf(", ");
        text(h.substring(0, comma + 1), mx, my + 30 * dp, 17, MUTED, Canvas2D.CENTERED);
        text(h.substring(comma + 2), mx, my + 52 * dp, 17, MUTED, Canvas2D.CENTERED);
    }

    private boolean hasGuide() {
        return training == null && duel == null && player == null && !game.mode.isTimed();
    }

    /** First-round guide, disappears by itself and never comes back. */
    private void drawGuide() {
        int[][] actions = {
            {KeyBindings.LEFT, KeyBindings.RIGHT},
            {KeyBindings.CCW, KeyBindings.CW},
            {KeyBindings.HARD},
            {KeyBindings.HOLD}
        };
        Object[] k = new Object[4];
        boolean withKeys = false;
        for (int i = 0; i < 4; i++) {
            StringBuilder t = new StringBuilder();
            for (int a : actions[i]) {
                String n = frame.keysFor(a);
                if (!n.isEmpty()) t.append(t.length() == 0 ? "" : " / ").append(n);
            }
            withKeys |= t.length() > 0;
            k[i] = t.length() == 0 ? "–" : t.toString();
        }
        String s =
                withKeys
                        ? getContext().getString(R.string.guide_keys, k)
                        : getContext().getString(R.string.guide_touch);
        if (renderer.drawGuide(canvas, s, guideMs)) return;
        guideMs = -1;
        BaseActivity.generalPrefs(getContext()).edit().putInt("guide", GUIDE_DONE).apply();
    }

    private void drawButtons(Canvas c) {
        for (int t = 0; t <= T_RIGHT; t++) {
            RectF r = rects[t];
            if (r.isEmpty() || t == T_HOLD && game.hold() < 0 && game.next(0) < 0) continue;
            boolean on = pressed[t] >= 0, disabled = t == T_HOLD && !game.isHoldFree();
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? 0xFF3A3F4E : 0xFF1E212C);
            c.drawRoundRect(r, 10 * dp, 10 * dp, p);
            if (on) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(2.5f * dp);
                p.setColor(BaseActivity.ACCENT);
                c.drawRoundRect(r, 10 * dp, 10 * dp, p);
            }
            int f = disabled ? 0xFF7A8191 : on ? BaseActivity.ACCENT : TEXT;
            if (t == T_180 || t == T_HOLD) {
                icon(c, t, r.centerX(), r.top + 25 * dp, f);
                text(
                        t == T_180 ? "180°" : "HOLD",
                        r.centerX(),
                        r.bottom - 11 * dp,
                        17,
                        f,
                        Canvas2D.CENTERED);
            } else {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(3 * dp);
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(f);
                float s = (t == T_LEFT ? 1 : -1) * 5 * dp, x = r.centerX(), y = r.centerY();
                c.drawLine(x + s, y - 9 * dp, x - s, y, p);
                c.drawLine(x - s, y, x + s, y + 9 * dp, p);
            }
        }
    }

    private void icon(Canvas c, int t, float x, float y, int color) {
        c.save();
        c.scale(1.25f, 1.25f, x, y);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(2.2f * dp);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(color);
        if (t == T_180) {
            float g = 9 * dp;
            c.drawArc(x - g, y - g + 4 * dp, x + g, y + g + 4 * dp, 180, 180, false, p);
            c.drawLine(x + g, y + 4 * dp, x + g - 4.5f * dp, y - dp, p);
            c.drawLine(x + g, y + 4 * dp, x + g + 4.5f * dp, y - dp, p);
        } else {
            float g = 9 * dp;
            c.drawLine(x, y - 10 * dp, x, y + 2 * dp, p);
            c.drawLine(x, y + 2 * dp, x - 4.5f * dp, y - 2.5f * dp, p);
            c.drawLine(x, y + 2 * dp, x + 4.5f * dp, y - 2.5f * dp, p);
            c.drawLine(x - g, y + dp, x - g, y + 8 * dp, p);
            c.drawLine(x - g, y + 8 * dp, x + g, y + 8 * dp, p);
            c.drawLine(x + g, y + 8 * dp, x + g, y + dp, p);
        }
        p.setStyle(Paint.Style.FILL);
        c.restore();
    }
}

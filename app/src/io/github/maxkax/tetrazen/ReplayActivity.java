package io.github.maxkax.tetrazen;

import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import io.github.maxkax.tetrazen.core.Game;
import io.github.maxkax.tetrazen.core.Mode;
import io.github.maxkax.tetrazen.core.Replay;
import io.github.maxkax.tetrazen.core.ReplayPlayer;
import io.github.maxkax.tetrazen.core.Replays;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public final class ReplayActivity extends BaseActivity implements GameView.Frame {
    private static final float[] SPEED = {0.25f, 0.5f, 1, 2, 4, 8};
    private static final int EXPORT = 1;
    private long id;
    private Replay replay;
    private ReplayPlayer w;
    private int round, speed = 2;
    private boolean running, dragging;
    private GameView view;
    private LinearLayout bar;
    private SeekBar time;
    private TextView status, playButton, takeOverButton, rounds;
    private final TextView[] speedButtons = new TextView[SPEED.length];

    static void show(BaseActivity c, long id) {
        c.startActivity(new Intent(c, ReplayActivity.class).putExtra("replay", id));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        id = getIntent().getLongExtra("replay", -1);
        if (b != null) {
            round = b.getInt("round");
            speed = b.getInt("speed");
        }
        int start = b == null ? 0 : b.getInt("time");
        FrameLayout f = new FrameLayout(this);
        view = new GameView(this, this);
        view.footerDp = 232;
        f.addView(view);
        bar = bar();
        FrameLayout.LayoutParams p = column();
        p.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        f.addView(bar, p);
        TextView menuButton = button("⋮", false, this::showMenu);
        menuButton.setTextSize(24);
        menuButton.setContentDescription(getString(R.string.replay_more));
        FrameLayout.LayoutParams m =
                new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.RIGHT);
        f.addView(menuButton, m);
        setContentView(f);
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setNavigationBarColor(0);
        getWindow().setNavigationBarContrastEnforced(false);
        f.setOnApplyWindowInsetsListener(
                (v, i) -> {
                    Insets s =
                            i.getInsets(
                                    WindowInsets.Type.systemBars()
                                            | WindowInsets.Type.displayCutout());
                    view.margins(s.top + dp(4), s.bottom);
                    bar.setPadding(dp(12), 0, dp(12), s.bottom + dp(8));
                    m.topMargin = s.top;
                    m.rightMargin = dp(8);
                    menuButton.setLayoutParams(m);
                    return i;
                });
        bar.setVisibility(LinearLayout.INVISIBLE);
        // Long rounds take a moment to calculate.
        new Thread(
                        () -> {
                            try {
                                Replay a = replays(this).find(id).loadFrom();
                                ReplayPlayer next = new ReplayPlayer(a.rounds.get(round));
                                next.go(start);
                                runOnUiThread(
                                        () -> {
                                            if (!isDestroyed()) {
                                                replay = a;
                                                showRound(next, b == null);
                                            }
                                        });
                            } catch (Replay.OtherVersion e) {
                                runOnUiThread(() -> error(R.string.replay_other_version));
                            } catch (IOException | RuntimeException e) {
                                runOnUiThread(() -> error(R.string.replay_broken));
                            }
                        })
                .start();
    }

    private void error(int text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
        finish();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("round", round);
        b.putInt("speed", speed);
        b.putInt("time", w == null ? 0 : w.time());
    }

    @Override
    protected void onPause() {
        super.onPause();
        setRunning(false);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        view.release();
    }

    private LinearLayout row(LinearLayout l, int top) {
        LinearLayout z = new LinearLayout(this);
        l.addView(z, fullWidth(top));
        return z;
    }

    private void add(LinearLayout z, TextView t, float fraction) {
        t.setPadding(dp(4), dp(4), dp(4), dp(4));
        t.setMinHeight(dp(48));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -1, fraction);
        if (z.getChildCount() > 0) p.leftMargin = dp(8);
        z.addView(t, p);
    }

    private LinearLayout bar() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        LinearLayout o = row(l, 0);
        o.setGravity(Gravity.CENTER_VERTICAL);
        status = text("", 14, MUTED);
        o.addView(status, new LinearLayout.LayoutParams(0, -2, 1));
        rounds = text("", 15, ACCENT);
        rounds.setPadding(dp(12), dp(4), dp(12), dp(4));
        rounds.setBackground(pressable(BUTTON));
        rounds.setFocusable(true);
        rounds.setOnClickListener(v -> switchRound((round + 1) % replay.rounds.size(), false));
        o.addView(rounds);
        time = new SeekBar(this);
        time.setContentDescription(getString(R.string.time));
        time.setPadding(dp(12), dp(8), dp(12), dp(8));
        time.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar s, int t, boolean byUser) {
                        if (byUser && w != null) jump(() -> w.go(t));
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar s) {
                        dragging = true;
                        view.setRunning(false);
                    }

                    @Override
                    public void onStopTrackingTouch(SeekBar s) {
                        dragging = false;
                        view.setRunning(running);
                    }
                });
        l.addView(time, fullWidth(0));
        LinearLayout z = row(l, dp(2));
        TextView
                back =
                        button(
                                "◀",
                                false,
                                () -> {
                                    setRunning(false);
                                    jump(w::previousPieceStep);
                                }),
                forward =
                        button(
                                "▶",
                                false,
                                () -> {
                                    setRunning(false);
                                    jump(w::nextPieceStep);
                                });
        back.setText("|◀");
        forward.setText("▶|");
        back.setContentDescription(getString(R.string.replay_back));
        forward.setContentDescription(getString(R.string.replay_forward));
        playButton = button("", false, () -> setRunning(!running));
        add(z, back, 1);
        add(z, playButton, 1.6f);
        add(z, forward, 1);
        LinearLayout t = row(l, dp(8));
        for (int i = 0; i < SPEED.length; i++) {
            int id = i;
            String s = SPEED[i] < 1 ? String.valueOf(SPEED[i]) : String.valueOf((int) SPEED[i]);
            speedButtons[i] = button(s + "x", false, () -> setSpeed(id));
            speedButtons[i].setTextSize(15);
            add(t, speedButtons[i], 1);
            speedButtons[i].setPadding(0, dp(4), 0, dp(4));
        }
        LinearLayout u = row(l, dp(8));
        takeOverButton = button(getString(R.string.replay_take_over), true, this::takeOver);
        add(u, takeOverButton, 1);
        return l;
    }

    private void setSpeed(int id) {
        speed = id;
        view.speed = SPEED[id];
        for (int i = 0; i < speedButtons.length; i++) {
            speedButtons[i].setSelected(i == id);
            speedButtons[i].setTextColor(i == id ? BACKGROUND : TEXT);
            speedButtons[i].setBackground(pressable(i == id ? ACCENT : BUTTON));
        }
    }

    private void showRound(ReplayPlayer next, boolean started) {
        w = next;
        bar.setVisibility(LinearLayout.VISIBLE);
        time.setMax(w.duration);
        rounds.setVisibility(replay.rounds.size() > 1 ? TextView.VISIBLE : TextView.GONE);
        rounds.setText(getString(R.string.replay_round, round + 1, replay.rounds.size()));
        view.set(w, replay.names, replay.wins, settings());
        setSpeed(speed);
        setRunning(started);
        playButton.requestFocus();
    }

    private void switchRound(int next, boolean started) {
        round = next;
        setRunning(false);
        showRound(new ReplayPlayer(replay.rounds.get(next)), started);
    }

    private void setRunning(boolean on) {
        if (w == null) return;
        if (on && w.atEnd()) jump(() -> w.go(0));
        running = on;
        view.setRunning(on);
        playButton.setText(on ? "❚❚" : "▶");
        playButton.setContentDescription(getString(on ? R.string.paused : R.string.replay_play));
        if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        showTime();
    }

    private void jump(Runnable r) {
        r.run();
        view.set(w, replay.names, replay.wins, settings());
        showTime();
    }

    private void showTime() {
        if (!dragging) time.setProgress(w.time());
        status.setText(
                getString(
                        R.string.replay_position,
                        RoundStore.time(w.time(), false),
                        RoundStore.time(w.duration, false),
                        w.piece(),
                        w.pieces()));
        boolean works = works();
        takeOverButton.setEnabled(works);
        takeOverButton.setAlpha(works ? 1 : 0.5f);
    }

    private boolean works() {
        for (int i = 0; i < w.cells(); i++) if (w.game(i).end() != Game.RUNNING) return false;
        return !w.atEnd();
    }

    @Override
    public void checkRound() {
        if (w == null || !running) return;
        showTime();
        if (w.atEnd()) {
            boolean more = round + 1 < replay.rounds.size();
            view.post(
                    () -> {
                        if (running && w.atEnd()) {
                            if (more) switchRound(round + 1, true);
                            else setRunning(false);
                        }
                    });
        }
    }

    @Override
    public void pause() {}

    @Override
    public void newRound() {}

    @Override
    public void finished() {}

    @Override
    public String keysFor(int action) {
        return "";
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        // Space always toggles playback, no matter which button is focused.
        if (e.getKeyCode() == KeyEvent.KEYCODE_SPACE && w != null) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0)
                setRunning(!running);
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private void takeOver() {
        setRunning(false);
        // For imported matches we can't know which side the user wants.
        if (replay.mode == Mode.VS && replay.isFromTetrio() && !replay.continued)
            new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(R.string.replay_side)
                    .setItems(replay.names, (d, i) -> takeOver(i))
                    .show();
        else takeOver(0);
    }

    private void takeOver(int side) {
        startActivity(
                new Intent(this, replay.mode == Mode.VS ? DuelActivity.class : GameActivity.class)
                        .putExtra("mode", replay.mode.name())
                        .putExtra("replay", id)
                        .putExtra("round", round)
                        .putExtra("time", w.time())
                        .putExtra("side", side));
    }

    private void showMenu() {
        Replays.Item e = replays(this).find(id);
        if (e == null || replay == null) return;
        setRunning(false);
        CharSequence[] s = {
            getString(e.favorite() ? R.string.replay_unfavorite : R.string.replay_favorite),
            getString(R.string.replay_share),
            getString(R.string.replay_save),
            getString(R.string.replay_delete)
        };
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setItems(
                        s,
                        (d, i) -> {
                            if (i == 0) replays(this).favorite(e, !e.favorite());
                            else if (i == 1) share(e);
                            else if (i == 2)
                                startActivityForResult(
                                        new Intent(Intent.ACTION_CREATE_DOCUMENT)
                                                .addCategory(Intent.CATEGORY_OPENABLE)
                                                .setType(Replay.MIME)
                                                .putExtra(
                                                        Intent.EXTRA_TITLE,
                                                        Replays.fileName(e.header)),
                                        EXPORT);
                            else
                                new AlertDialog.Builder(
                                                this, android.R.style.Theme_Material_Dialog_Alert)
                                        .setMessage(R.string.replay_delete_sure)
                                        .setPositiveButton(
                                                R.string.replay_delete,
                                                (x, y) -> {
                                                    replays(this).delete(e);
                                                    finish();
                                                })
                                        .setNegativeButton(R.string.m_cancel, null)
                                        .show();
                        })
                .show();
    }

    private void share(Replays.Item e) {
        Uri u = ReplayProvider.address(this, e);
        Intent i =
                new Intent(Intent.ACTION_SEND)
                        .setType(Replay.MIME)
                        .putExtra(Intent.EXTRA_STREAM, u)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri(null, u));
        startActivity(Intent.createChooser(i, null));
    }

    @Override
    protected void onActivityResult(int what, int result, Intent i) {
        if (what != EXPORT || result != RESULT_OK || i == null || i.getData() == null) return;
        int text = R.string.replay_saved;
        try (OutputStream o = getContentResolver().openOutputStream(i.getData(), "wt")) {
            o.write(replays(this).find(id).loadFrom().toText().getBytes(StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            text = R.string.replay_not_saved;
        }
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }
}

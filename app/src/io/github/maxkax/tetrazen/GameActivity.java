package io.github.maxkax.tetrazen;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.maxkax.tetrazen.core.Game;
import io.github.maxkax.tetrazen.core.HighScores;
import io.github.maxkax.tetrazen.core.Mode;
import io.github.maxkax.tetrazen.core.Replay;
import io.github.maxkax.tetrazen.core.ReplayPlayer;
import io.github.maxkax.tetrazen.core.ZenLevel;
import io.github.maxkax.tetrazen.render.Settings;

import java.io.IOException;
import java.util.List;
import java.util.Random;

public final class GameActivity extends PlayActivity {
    private static final int COUNTDOWN_MS = 2100, GOLD = 0xFFF2CC30;
    private Mode mode;
    private Game game;

    /**
     * Original if this round was taken over from a replay. It doesn't count and can't be resumed.
     */
    private Replay original;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String m = getIntent().getStringExtra("mode");
        mode = m == null ? Mode.ZEN : Mode.valueOf(m);
        if (getIntent().hasExtra("replay")) {
            try {
                original = replays(this).find(getIntent().getLongExtra("replay", -1)).loadFrom();
                ReplayPlayer w = new ReplayPlayer(original.rounds.get(0));
                w.go(getIntent().getIntExtra("time", 0));
                game = w.takeOverGame(0);
            } catch (IOException | RuntimeException x) {
                finish();
                return;
            }
            applySettings(settings());
            view.set(game, settings(), COUNTDOWN_MS);
            keepPlaying();
            return;
        }
        String status = RoundStore.loadFrom(this, mode);
        if (status != null)
            try {
                game = Game.fromText(mode, status, opt, new Random());
            } catch (RuntimeException x) {
                status = null;
            }
        if (status == null) {
            newRound();
            return;
        }
        if (mode == Mode.ZEN) restoreZenTotals();
        applySettings(settings());
        // Short countdown, so a resumed round doesn't come as a surprise.
        view.set(game, settings(), game.end() == Game.RUNNING ? COUNTDOWN_MS : 0);
        if (game.end() == Game.RUNNING) keepPlaying();
        else finished();
    }

    private void restoreZenTotals() {
        long[] z = RoundStore.zen(this);
        if (z[0] > game.score()) game.adopt(z[0], (int) z[1]);
    }

    @Override
    String name() {
        return getString(RoundStore.name(mode));
    }

    private void applySettings(Settings e) {
        e.applyTo(game.opt);
        game.optionsChanged();
    }

    @Override
    void modeOptions() {
        if (original != null || mode != Mode.ZEN && mode != Mode.MARATHON) return;
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        if (mode == Mode.ZEN) {
            long p = game.score();
            sheet.addView(centered(RoundStore.zenLevel(this, p), 24, ACCENT), fullWidth(dp(20)));
            sheet.addView(
                    centered(
                            getString(
                                    R.string.zen_to_next,
                                    RoundStore.number(this, ZenLevel.missing(p)),
                                    RoundStore.number(this, ZenLevel.level(p) + 1)),
                            16,
                            MUTED),
                    fullWidth(dp(2)));
        }
        sheet.addView(l, fullWidth(dp(16)));
        fillOptions(l);
    }

    private void fillOptions(LinearLayout l) {
        View f = l.findFocus();
        Object tag = f == null ? null : f.getTag();
        l.removeAllViews();
        Widgets b =
                new Widgets(
                        this,
                        l,
                        () -> {
                            refreshSettings();
                            fillOptions(l);
                        },
                        this::refreshSettings);
        if (mode == Mode.ZEN) b.zen(settings());
        else b.marathon(settings());
        if (tag != null && (f = l.findViewWithTag(tag)) != null) f.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (game != null) refreshSettings();
    }

    private void refreshSettings() {
        Settings e = settings();
        e.applyTo(opt);
        applySettings(e);
        view.settings(e);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (game == null || original != null) return;
        if (mode == Mode.ZEN) {
            RoundStore.storeZen(this, game);
            return;
        }
        // Finished rounds are recorded already. Only the open question in Marathon is kept.
        if (game.end() == Game.RUNNING || choiceOpen()) RoundStore.store(this, mode, game.toText());
    }

    @Override
    public void newRound() {
        // After a takeover a normal round starts and replaces a saved one of the same mode.
        original = null;
        if (mode == Mode.ZEN) {
            // Only the board restarts. Score, lines and level stay.
            if (game != null) RoundStore.storeZen(this, game);
            game = new Game(mode, opt, new Random());
            restoreZenTotals();
            RoundStore.storeZen(this, game);
        } else {
            game = new Game(mode, opt, new Random());
            RoundStore.store(this, mode, (String) null);
        }
        view.set(game, settings(), mode.isTimed() ? COUNTDOWN_MS : 0);
        keepPlaying();
    }

    private boolean choiceOpen() {
        return mode == Mode.MARATHON && game.end() == Game.GOAL;
    }

    @Override
    public void finished() {
        if (choiceOpen()) {
            openSheet(true);
            heading(getString(R.string.goal), result(), ACCENT);
            TextView w =
                    button(
                            getString(R.string.endless),
                            true,
                            () -> {
                                game.continueEndless();
                                keepPlaying();
                            });
            sheet.addView(w, fullWidth(dp(28)));
            sheet.addView(
                    button(getString(R.string.finish), false, this::showResult), fullWidth(dp(12)));
            w.requestFocus();
        } else showResult();
    }

    private String result() {
        return getString(
                R.string.result_line,
                RoundStore.number(this, game.score()),
                game.lineCount(),
                RoundStore.time(game.time(), false));
    }

    /** The round that is already recorded, its rank and its replay number. */
    private Game recordedGame;

    private int rank;
    private long replayId;

    /** Records the result before the ending animation, so it isn't lost when the app is closed. */
    private void record() {
        if (recordedGame == game) return;
        recordedGame = game;
        rank = 0;
        if (original != null) {
            replayId =
                    replays(this)
                            .store(Replay.of(game, System.currentTimeMillis(), true), false, false);
            return;
        }
        RoundStore.store(this, mode, (String) null);
        if (counts()) {
            HighScores b = RoundStore.bestValues(this, mode);
            rank = b.insertScore(value());
            RoundStore.store(this, mode, b);
        }
        replayId =
                game.log() == null
                        ? -1
                        : replays(this)
                                .store(
                                        Replay.of(game, System.currentTimeMillis(), false),
                                        rank > 0,
                                        false);
    }

    @Override
    public void onGameOver() {
        if (!choiceOpen()) record();
    }

    private boolean counts() {
        return game.end() == Game.GOAL || !mode.needsGoal();
    }

    private long value() {
        return mode == Mode.LINES40 ? game.time() : game.score();
    }

    private void addEndingTitle() {
        boolean reachedGoal = game.end() == Game.GOAL;
        heading(
                getString(
                        !reachedGoal
                                ? R.string.over
                                : mode == Mode.BLITZ ? R.string.time_up : R.string.goal),
                result(),
                reachedGoal ? ACCENT : MUTED);
    }

    private void showResult() {
        record();
        if (original != null) {
            showTakenOver();
            return;
        }
        openSheet(true);
        addEndingTitle();
        HighScores b = RoundStore.bestValues(this, mode);
        boolean counts = counts();
        if (counts)
            sheet.addView(
                    countUp(52, value(), w -> RoundStore.value(this, mode, w)), fullWidth(dp(12)));
        String s =
                !counts
                        ? getString(R.string.not_counted)
                        : rank == 1
                                ? getString(R.string.new_best)
                                : rank > 1 ? getString(R.string.rank, rank) : "";
        if (!s.isEmpty()) {
            TextView t = rank == 1 ? title(s, 22, GOLD) : text(s, 17, TEXT);
            t.setGravity(Gravity.CENTER);
            sheet.addView(t, fullWidth(dp(4)));
            if (rank == 1) flash(t);
        }
        List<Long> l = b.list();
        if (!l.isEmpty()) {
            TextView t = title(getString(R.string.best), 18, MUTED);
            t.setGravity(Gravity.CENTER);
            sheet.addView(t, fullWidth(dp(24)));
            for (int i = 0; i < l.size(); i++) {
                TextView z =
                        text(
                                (i + 1) + ".  " + RoundStore.value(this, mode, l.get(i)),
                                18,
                                i + 1 == rank ? ACCENT : TEXT);
                z.setGravity(Gravity.CENTER);
                sheet.addView(z, fullWidth(dp(2)));
            }
        }
        addButtons(replayId);
    }

    private void showTakenOver() {
        openSheet(true);
        addEndingTitle();
        Replay a = Replay.of(game, System.currentTimeMillis(), true);
        sheet.addView(
                centered(
                        getString(R.string.replay_result, ReplaysActivity.result(this, a)),
                        20,
                        ACCENT),
                fullWidth(dp(16)));
        sheet.addView(
                centered(
                        getString(R.string.replay_original, ReplaysActivity.result(this, original)),
                        17,
                        TEXT),
                fullWidth(dp(4)));
        sheet.addView(centered(getString(R.string.replay_continued), 16, MUTED), fullWidth(dp(4)));
        addButtons(replayId);
    }

    private void addButtons(long id) {
        TextView n = button(getString(R.string.again), true, this::newRound);
        sheet.addView(n, fullWidth(dp(28)));
        if (id >= 0)
            sheet.addView(
                    button(
                            getString(R.string.replay_watch),
                            false,
                            () -> ReplayActivity.show(this, id)),
                    fullWidth(dp(12)));
        sheet.addView(button(getString(R.string.home), false, this::mainMenu), fullWidth(dp(12)));
        n.requestFocus();
    }
}

package io.github.maxkax.tetrazen;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.maxkax.tetrazen.core.BotDuel;
import io.github.maxkax.tetrazen.core.Duel;
import io.github.maxkax.tetrazen.core.Game;
import io.github.maxkax.tetrazen.core.Replay;
import io.github.maxkax.tetrazen.core.ReplayPlayer;
import io.github.maxkax.tetrazen.net.LanDuel;
import io.github.maxkax.tetrazen.net.LanHost;
import io.github.maxkax.tetrazen.render.Settings;

import java.io.IOException;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Match against the bot or over LAN, also from a position in a replay. */
public final class DuelActivity extends PlayActivity {
    /** Match handed over by the LAN screen. */
    static LanDuel handover;

    static LanHost host;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Duel duel;
    private LanDuel lan;
    private LanHost lanHost;
    private boolean shownRematch, shownAway;
    private TextView rematchButton;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        long id = getIntent().getLongExtra("replay", -1);
        if (handover != null) {
            duel = lan = handover;
            lanHost = host;
            handover = null;
            host = null;
        } else if (getIntent().getBooleanExtra("lan", false)) {
            // The connection died with the old process.
            finish();
            return;
        } else if (id >= 0) {
            try {
                duel = fromReplay(id);
            } catch (IOException | RuntimeException x) {
                finish();
                return;
            }
        } else newMatch();
        view.set(duel, settings());
        keepPlaying();
    }

    private void newMatch() {
        Settings e = settings();
        duel =
                new BotDuel(
                        e.botLevel,
                        e.winsNeeded,
                        opt,
                        playerName(e),
                        getString(R.string.vs_ai_name, e.botLevel),
                        new SecureRandom().nextLong(),
                        worker);
    }

    private Duel fromReplay(long id) throws IOException {
        Replay a = replays(this).find(id).loadFrom();
        ReplayPlayer w = new ReplayPlayer(a.rounds.get(getIntent().getIntExtra("round", 0)));
        w.go(getIntent().getIntExtra("time", 0));
        int me = getIntent().getIntExtra("side", 0) == 1 ? 1 : 0;
        // If the opponent was a bot already, keep its level.
        Matcher m = Pattern.compile("(KI|CPU) (\\d{1,2})").matcher(a.names[1 - me]);
        int stage = m.matches() ? Integer.parseInt(m.group(2)) : settings().botLevel;
        return new BotDuel(
                stage,
                w.takeOverGame(me),
                w.takeOverGame(1 - me),
                opt,
                new String[] {a.names[me], getString(R.string.vs_ai_name, stage)},
                id,
                worker);
    }

    @Override
    String name() {
        return getString(R.string.vs);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (duel == null) return;
        Settings e = settings();
        e.applyTo(opt);
        Game s = duel.game(0);
        e.applyTo(s.opt);
        s.optionsChanged();
        view.settings(e);
        if (lan != null) lan.setAway(false);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (lan != null) lan.setAway(true);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        worker.shutdownNow();
        if (lan != null) lan.leave();
        if (lanHost != null) lanHost.close();
    }

    @Override
    public void newRound() {}

    /** A LAN game keeps running behind the sheet. */
    @Override
    public void pause() {
        if (duel == null || sheetOpen()) return;
        if (lan == null) {
            super.pause();
            return;
        }
        if (duel.state() == Duel.MATCH_OVER) return;
        pauseWithSheet(
                getString(R.string.vs),
                getString(R.string.lan_runs_on),
                getString(R.string.lan_give_up));
    }

    @Override
    public void finished() {
        openSheet(true);
        int winner = lan != null ? lan.matchWinner() : duel.wins[0] > duel.wins[1] ? 0 : 1;
        String reason = "";
        if (lan != null && lan.reason() != LanDuel.NORMAL)
            reason =
                    getString(
                            lan.reason() == LanDuel.GAVE_UP
                                    ? R.string.lan_gave_up
                                    : lan.reason() == LanDuel.GONE_AWAY
                                            ? R.string.lan_gone
                                            : R.string.lan_error);
        heading(
                getString(
                        winner == 0
                                ? R.string.vs_won
                                : winner == 1 ? R.string.vs_lost : R.string.vs_open),
                reason,
                winner == 0 ? ACCENT : winner == 1 ? MUTED : TEXT);
        TextView s = title(duel.wins[0] + " : " + duel.wins[1], 56, TEXT);
        s.setGravity(Gravity.CENTER);
        sheet.addView(s, fullWidth(dp(8)));
        row(duel.name(0), "", duel.name(1), MUTED);
        row(
                String.format(Locale.ROOT, "%.1f", duel.apm(0)),
                getString(R.string.vs_apm_long),
                String.format(Locale.ROOT, "%.1f", duel.apm(1)),
                TEXT);
        row(
                String.format(Locale.ROOT, "%.2f", duel.pps(0)),
                getString(R.string.vs_pps_long),
                String.format(Locale.ROOT, "%.2f", duel.pps(1)),
                TEXT);
        Replay a = duel.replay();
        long id = a == null ? -1 : replays(this).store(a, false, false);
        if (a != null && a.continued)
            sheet.addView(
                    centered(getString(R.string.replay_continued), 16, MUTED), fullWidth(dp(12)));
        shownRematch = shownAway = false;
        rematchButton =
                button(
                        getString(lan == null ? R.string.again : R.string.lan_rematch),
                        true,
                        this::rematch);
        sheet.addView(rematchButton, fullWidth(dp(28)));
        if (id >= 0)
            sheet.addView(
                    button(
                            getString(R.string.replay_watch),
                            false,
                            () -> ReplayActivity.show(this, id)),
                    fullWidth(dp(12)));
        sheet.addView(button(getString(R.string.home), false, this::mainMenu), fullWidth(dp(12)));
        rematchButton.requestFocus();
    }

    private void row(String left, String center, String right, int color) {
        LinearLayout z = new LinearLayout(this);
        String[] t = {left, center, right};
        for (int i = 0; i < 3; i++)
            z.addView(
                    centered(t[i], i == 1 ? 14 : 18, i == 1 ? MUTED : color),
                    new LinearLayout.LayoutParams(0, -2, 1));
        sheet.addView(z, fullWidth(dp(8)));
    }

    private void rematch() {
        if (lan != null) {
            lan.requestRematch();
            rematchButton.setText(R.string.lan_rematch_wait);
            return;
        }
        newMatch();
        view.set(duel, settings());
        keepPlaying();
    }

    @Override
    public void checkRound() {
        if (lan == null || !sheetOpen() || rematchButton == null) return;
        if (lan.state() != Duel.MATCH_OVER) {
            rematchButton = null;
            view.set(lan, settings());
            keepPlaying();
        } else if (lan.hasOpponentLeft() && !shownAway) {
            shownAway = true;
            rematchButton.setText(R.string.lan_left);
            rematchButton.setEnabled(false);
            rematchButton.setAlpha(0.6f);
        } else if (lan.opponentAsksRematch() && !shownRematch) {
            shownRematch = true;
            rematchButton.setText(R.string.lan_rematch_asked);
        }
    }
}

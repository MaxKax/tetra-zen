package io.github.maxkax.tetrazen;

import android.content.Intent;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.text.InputType;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;

import io.github.maxkax.tetrazen.core.Options;
import io.github.maxkax.tetrazen.net.Connection;
import io.github.maxkax.tetrazen.net.Lan;
import io.github.maxkax.tetrazen.net.LanDuel;
import io.github.maxkax.tetrazen.net.LanGuest;
import io.github.maxkax.tetrazen.net.LanHost;
import io.github.maxkax.tetrazen.render.Settings;

import java.io.IOException;
import java.util.List;

/** Create, find or join a LAN game. The game is visible as long as this screen is open. */
public final class LanActivity extends BaseActivity {
    private LinearLayout l, found;
    private EditText address;
    private WifiManager.MulticastLock multicastLock;
    private LanGuest.Search search;
    private LanGuest.Joining joining;
    private LanHost lanHost;
    private boolean started, visible;

    /** Counts hosting and joining, so late answers can be told apart. */
    private int attempts;

    private String shown = "";
    private final Runnable refresher = this::refresh;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        l = page();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        multicastLock =
                getApplicationContext()
                        .getSystemService(WifiManager.class)
                        .createMulticastLock("tetrazen");
        multicastLock.setReferenceCounted(false);
    }

    @Override
    protected void onStart() {
        super.onStart();
        visible = true;
        started = false;
        multicastLock.acquire();
        selection("");
    }

    @Override
    protected void onStop() {
        super.onStop();
        visible = false;
        end();
        multicastLock.release();
    }

    private void end() {
        l.removeCallbacks(refresher);
        if (search != null) search.close();
        search = null;
        if (joining != null) joining.cancel();
        joining = null;
        if (lanHost != null) lanHost.close();
        lanHost = null;
    }

    @Override
    public void onBackPressed() {
        if (lanHost != null || joining != null) selection("");
        else super.onBackPressed();
    }

    private void selection(String message) {
        end();
        l.removeAllViews();
        l.addView(title(getString(R.string.lan), 28, TEXT));
        l.addView(text(getString(R.string.lan_about), 16, MUTED), fullWidth(dp(4)));
        if (!message.isEmpty()) l.addView(text(message, 17, 0xFFFF8A8F), fullWidth(dp(16)));
        l.addView(
                button(getString(R.string.lan_create), true, this::createGame), fullWidth(dp(24)));
        l.addView(title(getString(R.string.lan_found), 20, ACCENT), fullWidth(dp(28)));
        found = new LinearLayout(this);
        found.setOrientation(LinearLayout.VERTICAL);
        l.addView(found, fullWidth(0));
        l.addView(title(getString(R.string.lan_address), 20, ACCENT), fullWidth(dp(28)));
        address =
                input(getSharedPreferences("settings", 0).getString("address", ""), "192.168.0.10");
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        address.setContentDescription(getString(R.string.lan_address));
        address.setOnEditorActionListener(
                (v, a, k) -> {
                    joinByAddress();
                    return true;
                });
        l.addView(address, fullWidth(dp(8)));
        l.addView(
                button(getString(R.string.lan_connect), false, this::joinByAddress),
                fullWidth(dp(12)));
        shown = null;
        try {
            search = new LanGuest.Search();
        } catch (IOException e) {
            search = null;
        }
        refresh();
    }

    private void refresh() {
        if (search == null) return;
        List<Lan.Target> z = search.list();
        StringBuilder list = new StringBuilder();
        for (Lan.Target a : z) list.append(a.name).append(a).append('\n');
        if (!list.toString().equals(shown)) {
            shown = list.toString();
            found.removeAllViews();
            if (z.isEmpty())
                found.addView(text(getString(R.string.lan_searching), 16, MUTED), fullWidth(dp(4)));
            for (Lan.Target a : z)
                found.addView(
                        button(a.name + "  ·  " + a, false, () -> joinHost(a)), fullWidth(dp(8)));
        }
        l.postDelayed(refresher, 500);
    }

    private void joinByAddress() {
        Lan.Target z = Lan.target(address.getText().toString());
        if (z == null) {
            address.setError(getString(R.string.lan_bad_address));
            return;
        }
        getSharedPreferences("settings", 0).edit().putString("address", z.toString()).apply();
        joinHost(z);
    }

    private void joinHost(Lan.Target z) {
        end();
        waiting(
                getString(R.string.lan_joining, z.name.isEmpty() ? z.toString() : z.name),
                getString(R.string.lan_joining_hint));
        joining = LanGuest.join(z, playerName(settings()), new GuestListener());
    }

    /** Ignores answers that arrive after the user has moved on. */
    private final class GuestListener implements LanGuest.Listener {
        private final int attempt = ++attempts;

        private boolean isCurrent() {
            return attempt == attempts && joining != null && visible;
        }

        @Override
        public void connected(Connection v) {
            runOnUiThread(
                    () -> {
                        if (isCurrent()) startDuel(v, false);
                        else v.close();
                    });
        }

        @Override
        public void declined(String reason) {
            runOnUiThread(
                    () -> {
                        if (isCurrent()) selection(getString(reasonText(reason)));
                    });
        }
    }

    private static int reasonText(String reason) {
        switch (reason) {
            case Lan.VERSION:
                return R.string.lan_other_version;
            case Lan.BUSY:
                return R.string.lan_busy;
            case Lan.DECLINED:
                return R.string.lan_declined;
            default:
                return R.string.lan_no_answer;
        }
    }

    private void waiting(String big, String small) {
        l.removeAllViews();
        l.addView(title(big, 24, TEXT), fullWidth(dp(40)));
        l.addView(text(small, 17, MUTED), fullWidth(dp(8)));
        l.addView(
                button(getString(R.string.m_cancel), false, () -> selection("")),
                fullWidth(dp(28)));
    }

    private void createGame() {
        end();
        try {
            lanHost = new LanHost(playerName(settings()), new HostListener());
            waitForGuest();
        } catch (IOException e) {
            selection(getString(R.string.lan_no_answer));
        }
    }

    private final class HostListener implements LanHost.Listener {
        private final int attempt = ++attempts;

        private boolean isCurrent() {
            return attempt == attempts && lanHost != null && visible;
        }

        @Override
        public void joinRequest(String name, String from, LanHost.Reply a) {
            runOnUiThread(
                    () -> {
                        if (isCurrent()) ask(name, from, a);
                        else a.answer(false);
                    });
        }

        @Override
        public void withdrawn() {
            runOnUiThread(
                    () -> {
                        if (isCurrent()) waitForGuest();
                    });
        }

        @Override
        public void connected(Connection v) {
            runOnUiThread(
                    () -> {
                        if (isCurrent()) startDuel(v, true);
                        else v.close();
                    });
        }
    }

    private void waitForGuest() {
        StringBuilder s = new StringBuilder();
        for (String a : Lan.addresses())
            s.append(s.length() == 0 ? "" : ", ")
                    .append(a)
                    .append(lanHost.port() == Lan.PORT ? "" : ":" + lanHost.port());
        waiting(
                getString(R.string.lan_waiting_player),
                s.length() == 0
                        ? getString(R.string.lan_no_network)
                        : getString(R.string.lan_my_address, s));
    }

    private void ask(String name, String from, LanHost.Reply a) {
        l.removeAllViews();
        l.addView(
                title(getString(R.string.lan_wants, name.isEmpty() ? from : name), 24, TEXT),
                fullWidth(dp(40)));
        l.addView(text(from, 17, MUTED), fullWidth(dp(8)));
        l.addView(
                button(
                        getString(R.string.lan_accept),
                        true,
                        () -> {
                            a.answer(true);
                            waiting(getString(R.string.lan_starting), "");
                        }),
                fullWidth(dp(28)));
        l.addView(
                button(
                        getString(R.string.lan_decline),
                        false,
                        () -> {
                            a.answer(false);
                            waitForGuest();
                        }),
                fullWidth(dp(12)));
    }

    private void startDuel(Connection v, boolean host) {
        if (started) return;
        started = true;
        Settings e = settings();
        Options o = new Options();
        e.applyTo(o);
        DuelActivity.handover = new LanDuel(v, host, e.winsNeeded, o, playerName(e));
        DuelActivity.host = lanHost;
        // The host stays open for reconnects.
        lanHost = null;
        joining = null;
        startActivity(new Intent(this, DuelActivity.class).putExtra("lan", true));
    }
}

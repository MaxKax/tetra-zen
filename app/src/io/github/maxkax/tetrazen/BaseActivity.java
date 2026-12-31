package io.github.maxkax.tetrazen;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.media.AudioManager;
import android.net.Uri;
import android.view.Gravity;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import io.github.maxkax.tetrazen.core.Replays;
import io.github.maxkax.tetrazen.render.Settings;
import io.github.maxkax.tetrazen.render.Store;

import java.io.File;
import java.util.Locale;

abstract class BaseActivity extends Activity {
    static final int BACKGROUND = 0xFF0E1016,
            TEXT = 0xFFF1F3F8,
            MUTED = 0xFFB4BACA,
            ACCENT = 0xFF35C8E8,
            BUTTON = 0xFF262A37;

    /** The first one is the fallback. */
    static final String[] LANGUAGES = {"en", "de"};

    static final int[] LANGUAGE_NAMES = {R.string.language_en, R.string.language_de};
    private String language;

    static SharedPreferences generalPrefs(Context c) {
        return c.getSharedPreferences("general", 0);
    }

    final Settings settings() {
        SharedPreferences p = getSharedPreferences("settings", 0);
        return Settings.loadFrom(
                new Store() {
                    @Override
                    public boolean flag(String n, boolean v) {
                        return p.getBoolean(n, v);
                    }

                    @Override
                    public int number(String n, int v) {
                        return p.getInt(n, v);
                    }

                    @Override
                    public String text(String n, String v) {
                        return p.getString(n, v);
                    }
                });
    }

    static Replays replays(Context c) {
        return new Replays(new File(c.getFilesDir(), "replays"));
    }

    final String playerName(Settings e) {
        return e.name.isEmpty() ? getString(R.string.name_phone) : e.name;
    }

    /** Empty means: use the device language. */
    static String language(Context c) {
        return generalPrefs(c).getString("language", "");
    }

    static String deviceLanguage() {
        String g = Resources.getSystem().getConfiguration().getLocales().get(0).getLanguage();
        for (String s : LANGUAGES) if (s.equals(g)) return s;
        return LANGUAGES[0];
    }

    @Override
    protected void attachBaseContext(Context c) {
        language = language(c);
        Configuration k = new Configuration();
        k.setLocale(Locale.forLanguageTag(language.isEmpty() ? deviceLanguage() : language));
        super.attachBaseContext(c.createConfigurationContext(k));
        loadFont(this);
    }

    @Override
    protected void onStart() {
        super.onStart();
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        Music.duck(false);
        Music.pageShown(this);
    }

    @Override
    protected void onStop() {
        super.onStop();
        Music.pageHidden();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!language.equals(language(this))) recreate();
    }

    final int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static Typeface bold;

    /** Tabular digits, so running numbers don't jitter. */
    static final String DIGITS = "tnum";

    /** Falls back to the system font for characters Exo 2 doesn't have. */
    static Typeface bold() {
        return bold;
    }

    static void loadFont(Context c) {
        if (bold != null) return;
        bold =
                new Typeface.Builder(c.getAssets(), "fonts/exo2.ttf")
                        .setFontVariationSettings("'wght' 700")
                        .setWeight(700)
                        .setFallback("sans-serif")
                        .build();
        if (bold == null) bold = Typeface.DEFAULT_BOLD;
    }

    final void mainMenu() {
        startActivity(
                new Intent(this, StartActivity.class)
                        .addFlags(
                                Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
    }

    final TextView text(CharSequence s, float g, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(g);
        t.setTextColor(color);
        return t;
    }

    final TextView title(CharSequence s, float g, int color) {
        TextView t = text(s, g, color);
        t.setTypeface(bold());
        t.setFontFeatureSettings(DIGITS);
        return t;
    }

    final TextView centered(CharSequence s, float g, int color) {
        TextView t = text(s, g, color);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    final EditText input(String value, String suggestion) {
        EditText t = new EditText(this);
        t.setText(value);
        t.setHint(suggestion);
        t.setHintTextColor(0xFF7A8191);
        t.setTextColor(TEXT);
        t.setTextSize(18);
        t.setSingleLine();
        t.setMinHeight(dp(52));
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
        t.setBackground(pressable(BUTTON));
        return t;
    }

    final void selection(LinearLayout z, String name, boolean on, String tag, Runnable task) {
        TextView k = text(name, 16, on ? BACKGROUND : TEXT);
        k.setGravity(Gravity.CENTER);
        k.setMinHeight(dp(48));
        k.setSelected(on);
        k.setTag(tag);
        k.setFocusable(true);
        k.setBackground(pressable(on ? ACCENT : BUTTON));
        k.setOnClickListener(v -> task.run());
        LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(0, -2, 1);
        if (z.getChildCount() > 0) l.leftMargin = dp(8);
        z.addView(k, l);
    }

    final Drawable surface(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(10));
        return g;
    }

    /** Shows a border while focused by keyboard or controller. */
    final Drawable pressable(int color) {
        GradientDrawable r = new GradientDrawable();
        r.setCornerRadius(dp(10));
        r.setStroke(dp(3), TEXT);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] {android.R.attr.state_focused}, r);
        s.addState(new int[] {}, new GradientDrawable());
        return new RippleDrawable(
                ColorStateList.valueOf(0x33FFFFFF),
                new LayerDrawable(new Drawable[] {surface(color), s}),
                null);
    }

    final TextView button(CharSequence s, boolean primary, Runnable task) {
        TextView t = title(s, 18, primary ? BACKGROUND : TEXT);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(56));
        t.setPadding(dp(12), dp(8), dp(12), dp(8));
        t.setBackground(pressable(primary ? ACCENT : BUTTON));
        t.setFocusable(true);
        t.setOnClickListener(v -> task.run());
        return t;
    }

    final TextView linkButton(CharSequence name, String target) {
        return button(
                name,
                false,
                () -> {
                    try {
                        startActivity(
                                new Intent(
                                        target.startsWith("mailto:")
                                                ? Intent.ACTION_SENDTO
                                                : Intent.ACTION_VIEW,
                                        Uri.parse(target)));
                    } catch (ActivityNotFoundException e) {
                        Toast.makeText(this, target.replace("mailto:", ""), Toast.LENGTH_LONG)
                                .show();
                    }
                });
    }

    static LinearLayout.LayoutParams fullWidth(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = top;
        return p;
    }

    /** Full width, or a centered column on large screens. */
    final FrameLayout.LayoutParams column() {
        int screen = getResources().getDisplayMetrics().widthPixels;
        return new FrameLayout.LayoutParams(
                screen > dp(600) ? dp(560) : -1, -2, Gravity.CENTER_HORIZONTAL);
    }

    final LinearLayout page() {
        ScrollView r = new ScrollView(this);
        r.setFillViewport(true);
        r.setFocusable(false);
        r.setDefaultFocusHighlightEnabled(false);
        r.setOnApplyWindowInsetsListener(
                (v, i) -> {
                    Insets s =
                            i.getInsets(
                                    WindowInsets.Type.systemBars()
                                            | WindowInsets.Type.displayCutout());
                    v.setPadding(0, s.top, 0, s.bottom);
                    return i;
                });
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(20), dp(12), dp(20), dp(24));
        r.addView(l, column());
        setContentView(r);
        return l;
    }
}

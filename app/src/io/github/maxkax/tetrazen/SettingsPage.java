package io.github.maxkax.tetrazen;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import io.github.maxkax.tetrazen.render.Settings;

abstract class SettingsPage extends BaseActivity {
    SharedPreferences p;
    Settings e;
    LinearLayout list;
    Widgets b;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        p = getSharedPreferences("settings", 0);
        list = page();
        b =
                new Widgets(
                        this,
                        list,
                        this::buildPage,
                        () -> {
                            e = settings();
                            Music.volume(e.music);
                            changed();
                        });
        buildPage();
    }

    abstract void content();

    void changed() {}

    /** Rebuilds the list but keeps the keyboard focus. */
    final void buildPage() {
        View f = getCurrentFocus();
        Object tag = f == null ? null : f.getTag();
        e = settings();
        Music.volume(e.music);
        list.removeAllViews();
        content();
        if (tag != null && (f = list.findViewWithTag(tag)) != null) f.requestFocus();
    }

    final void scrollToTop() {
        ((ScrollView) list.getParent()).scrollTo(0, 0);
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        buildPage();
    }
}

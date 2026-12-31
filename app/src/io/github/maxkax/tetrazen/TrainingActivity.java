package io.github.maxkax.tetrazen;

import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;

import io.github.maxkax.tetrazen.core.Lesson;

import java.util.List;

public final class TrainingActivity extends BaseActivity {
    private LinearLayout l;
    private List<Lesson> all;
    private String lastId;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        l = page();
        all = Lessons.all(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        l.removeAllViews();
        l.addView(title(getString(R.string.training), 28, TEXT));
        String group = "", language = Lessons.language(this);
        for (Lesson k : all) {
            boolean newGroup = !k.group.equals(group);
            if (newGroup)
                l.addView(title(getString(Lessons.group(k.group)), 20, ACCENT), fullWidth(dp(28)));
            group = k.group;
            LinearLayout z = new LinearLayout(this);
            z.setOrientation(LinearLayout.VERTICAL);
            z.setPadding(dp(16), dp(12), dp(16), dp(12));
            z.setBackground(pressable(BUTTON));
            z.setFocusable(true);
            z.setTag(k.id);
            z.setOnClickListener(
                    v -> {
                        lastId = k.id;
                        startActivity(new Intent(this, LessonActivity.class).putExtra("id", k.id));
                    });
            z.addView(title(k.title.in(language), 20, TEXT));
            int[] f = Lessons.progress(this, k);
            String status = (f[0] == f[1] ? "✓  " : "") + getString(R.string.done_of, f[0], f[1]);
            // Mirrored stages are optional, so show them only once one is done.
            int[] g = k.canMirror() ? Lessons.progress(this, k.mirror()) : new int[2];
            if (g[0] > 0) status = getString(R.string.t_mirrored_done, status, g[0], g[1]);
            z.addView(text(status, 15, f[0] == f[1] ? ACCENT : MUTED));
            l.addView(z, fullWidth(dp(8)));
        }
        if (lastId != null) l.findViewWithTag(lastId).requestFocus();
    }
}

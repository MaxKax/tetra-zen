package io.github.maxkax.tetrazen;

import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Links without an address are hidden. */
public final class AboutActivity extends BaseActivity {
    private static final String PROJECT = "https://github.com/MaxKax/tetra-zen";
    private static final String MAIL = "", COFFEE = "", LIBERAPAY = "";
    private LinearLayout l;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        l = page();
        l.addView(title(getString(R.string.app_name), 28, TEXT));
        String v = "";
        try {
            v = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
        }
        l.addView(text(getString(R.string.about_version, v), 15, MUTED));
        paragraph(R.string.about_text);
        heading(R.string.feedback);
        link(R.string.link_issues, PROJECT + "/issues");
        link(R.string.link_mail, MAIL.isEmpty() ? "" : "mailto:" + MAIL);
        if (!COFFEE.isEmpty() || !LIBERAPAY.isEmpty()) heading(R.string.donate);
        link(R.string.link_coffee, COFFEE);
        link(R.string.link_liberapay, LIBERAPAY);
        heading(R.string.license);
        paragraph(R.string.license_text);
        link(R.string.link_source, PROJECT);
        link(R.string.link_license, "https://www.gnu.org/licenses/gpl-3.0.html");
        heading(R.string.sources);
        paragraph(R.string.sources_text);
        paragraph(R.string.triangle_text);
        link(R.string.link_triangle, "https://github.com/halp1/triangle");
        paragraph(R.string.music_text);
        link(R.string.link_music, PROJECT + "/blob/main/CREDITS.md#music");
        paragraph(R.string.font_text);
        link(R.string.link_font, "https://github.com/googlefonts/Exo-2.0");
    }

    private void heading(int name) {
        l.addView(title(getString(name), 20, ACCENT), fullWidth(dp(28)));
    }

    private void paragraph(int content) {
        TextView t = text(getString(content), 16, MUTED);
        t.setLineSpacing(dp(3), 1);
        l.addView(t, fullWidth(dp(8)));
    }

    private void link(int name, String target) {
        if (target.isEmpty()) return;
        l.addView(linkButton(getString(name), target), fullWidth(dp(10)));
    }
}

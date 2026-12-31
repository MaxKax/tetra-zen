import io.github.maxkax.tetrazen.render.Canvas2D;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

final class SwingCanvas implements Canvas2D {
    static final Font BOLD = new Font(Font.SANS_SERIF, Font.BOLD, 1),
            NORMAL = new Font(Font.SANS_SERIF, Font.PLAIN, 1);
    private Graphics2D g;
    private Shape oldClip;
    private final Rectangle2D.Float r = new Rectangle2D.Float();

    SwingCanvas on(Graphics2D g) {
        this.g = g;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(
                RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return this;
    }

    @Override
    public void rect(float l, float o, float re, float u, int color) {
        g.setColor(new Color(color, true));
        r.setRect(l, o, re - l, u - o);
        g.fill(r);
    }

    @Override
    public void roundRect(float l, float o, float re, float u, float radius, int color) {
        g.setColor(new Color(color, true));
        g.fill(new RoundRectangle2D.Float(l, o, re - l, u - o, 2 * radius, 2 * radius));
    }

    @Override
    public float width(String s, float gr) {
        return (float) BOLD.deriveFont(gr).getStringBounds(s, g.getFontRenderContext()).getWidth();
    }

    @Override
    public void text(String s, float x, float y, float gr, int color, int align, float textShadow) {
        if (s.isEmpty()) return;
        g.setFont(BOLD.deriveFont(gr));
        if (align != LEFT) x -= width(s, gr) * (align == CENTERED ? 0.5f : 1);
        if (textShadow > 0) {
            g.setColor(new Color(0, 0, 0, (color >>> 24) * 2 / 5));
            float d = Math.max(1, textShadow / 3);
            for (int i = 0; i < 8; i++)
                g.drawString(
                        s,
                        x + d * (float) Math.cos(i * Math.PI / 4),
                        y + d * (float) Math.sin(i * Math.PI / 4));
        }
        g.setColor(new Color(color, true));
        g.drawString(s, x, y);
    }

    @Override
    public void pushClip(float l, float o, float re, float u) {
        oldClip = g.getClip();
        g.clip(new Rectangle2D.Float(l, o, re - l, u - o));
    }

    @Override
    public void popClip() {
        g.setClip(oldClip);
    }
}

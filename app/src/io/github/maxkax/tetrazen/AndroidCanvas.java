package io.github.maxkax.tetrazen;

import android.graphics.Canvas;
import android.graphics.Paint;

import io.github.maxkax.tetrazen.render.Canvas2D;

final class AndroidCanvas implements Canvas2D {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG),
            fontScale = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Canvas c;

    AndroidCanvas() {
        fontScale.setTypeface(BaseActivity.bold());
        fontScale.setFontFeatureSettings(BaseActivity.DIGITS);
    }

    AndroidCanvas on(Canvas c) {
        this.c = c;
        return this;
    }

    @Override
    public void rect(float l, float o, float r, float u, int color) {
        p.setColor(color);
        c.drawRect(l, o, r, u, p);
    }

    @Override
    public void roundRect(float l, float o, float r, float u, float radius, int color) {
        p.setColor(color);
        c.drawRoundRect(l, o, r, u, radius, radius, p);
    }

    @Override
    public float width(String s, float g) {
        fontScale.setTextSize(g);
        return fontScale.measureText(s);
    }

    @Override
    public void text(
            String s, float x, float y, float g, int color, int rotation, float textShadow) {
        fontScale.setTextSize(g);
        fontScale.setColor(color);
        fontScale.setTextAlign(
                rotation < 0
                        ? Paint.Align.LEFT
                        : rotation == 0 ? Paint.Align.CENTER : Paint.Align.RIGHT);
        if (textShadow > 0) fontScale.setShadowLayer(textShadow, 0, 0, color & 0xFF000000);
        c.drawText(s, x, y, fontScale);
        if (textShadow > 0) fontScale.clearShadowLayer();
    }

    @Override
    public void pushClip(float l, float o, float r, float u) {
        c.save();
        c.clipRect(l, o, r, u);
    }

    @Override
    public void popClip() {
        c.restore();
    }
}

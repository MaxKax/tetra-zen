package io.github.maxkax.tetrazen.render;

/**
 * Drawing surface without Android classes, so the tests can draw without a phone. Colors are ARGB,
 * sizes in pixels.
 */
public interface Canvas2D {
    int LEFT = -1, CENTERED = 0, RIGHT = 1;

    void rect(float left, float top, float right, float bottom, int color);

    void roundRect(float left, float top, float right, float bottom, float radius, int color);

    /**
     * Bold text of size g on the baseline y. textShadow is the softness of a dark edge, 0 = none.
     */
    void text(String s, float x, float y, float g, int color, int rotation, float textShadow);

    float width(String s, float g);

    /** Clips drawing until the next popClip. */
    void pushClip(float left, float top, float right, float bottom);

    void popClip();
}

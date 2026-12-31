package io.github.maxkax.tetrazen.render;

import io.github.maxkax.tetrazen.core.Options;

public final class Settings {
    public static final int OUTLINE = 0, FILLED = 1, BOTH = 2;
    public static final int RIGHT = 0, TOP_SIDE = 1;
    public static final int LIKE_PIECE = 0, WHITE = 1, GRAY = 2;

    /** Slider limits for soft drop, the step above means instant (0). */
    public static final int SOFT_MIN = 5, SOFT_MAX = 40;

    public boolean ghost,
            noGravity,
            arrows,
            grid,
            effects,
            pieceSounds,
            clearSounds,
            trainingSounds;

    /** Percent, 0 = off. */
    public int music, soundVolume;

    public int ghostStyle,
            ghostOpacity,
            ghostColor,
            level,
            softDrop,
            sensitivity,
            softDistance,
            hardDistance,
            hardSpeed,
            das,
            arr,
            next,
            pause,
            marathonLevel;
    public int nextPosition;

    /** VS: opponent's board to the right or above, wins needed, bot level. */
    public int opponentPosition, winsNeeded, botLevel;

    /** Empty means: use the device name. */
    public String name;

    public static Settings loadFrom(Store p) {
        Settings e = new Settings();
        e.ghost = p.flag("ghost", true);
        e.ghostStyle = p.number("ghostStyle", BOTH);
        e.ghostOpacity = p.number("ghostOpacity", 50);
        e.ghostColor = p.number("ghostColor", WHITE);
        e.noGravity = p.flag("noGravity", false);
        e.level = p.number("level", 1);
        e.softDrop = p.number("softDrop", 15);
        e.sensitivity = p.number("sensitivity", 100);
        e.softDistance = p.number("softDistance", 24);
        e.hardDistance = p.number("hardDistance", 42);
        e.hardSpeed = p.number("hardSpeed", 1400);
        e.arrows = p.flag("arrows", false);
        e.das = p.number("das", 167);
        e.arr = p.number("arr", 33);
        e.next = p.number("next", 5);
        e.nextPosition = p.number("nextPosition", RIGHT);
        e.grid = p.flag("grid", true);
        e.effects = p.flag("effects", true);
        e.music = p.number("music", 70);
        e.soundVolume = p.number("sounds", 100);
        e.pieceSounds = p.flag("pieceSounds", true);
        e.clearSounds = p.flag("clearSounds", true);
        e.trainingSounds = p.flag("trainingSounds", true);
        e.marathonLevel = p.number("marathonLevel", 1);
        e.pause = p.number("pause", 100);
        e.opponentPosition = p.number("opponentPosition", TOP_SIDE);
        e.winsNeeded = p.number("winsNeeded", 3);
        e.botLevel = p.number("botLevel", 1);
        e.name = p.text("name", "");
        return e;
    }

    public void applyTo(Options o) {
        o.noGravity = noGravity;
        o.level = level;
        o.marathonLevel = marathonLevel;
        o.softDrop = softDrop;
        o.pauseMs = pause;
        o.das = das;
        o.arr = arr;
    }
}

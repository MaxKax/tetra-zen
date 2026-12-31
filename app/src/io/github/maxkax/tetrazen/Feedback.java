package io.github.maxkax.tetrazen;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;

import io.github.maxkax.tetrazen.render.Settings;
import io.github.maxkax.tetrazen.render.Sounds;

/**
 * Sounds follow our own slider and the media volume, even in silent mode. Other music keeps
 * playing.
 */
final class Feedback {
    private final SoundPool pool;
    private final int[] sound = new int[Sounds.VOLUME.length];

    /** Chain melodies: 1 to 4 lines, each with steps from 1. */
    private static final int[][] HIGHER = {
        {R.raw.clear1_1, R.raw.clear1_2, R.raw.clear1_3, R.raw.clear1_4, R.raw.clear1_5},
        {R.raw.clear2_1, R.raw.clear2_2, R.raw.clear2_3, R.raw.clear2_4, R.raw.clear2_5},
        {R.raw.clear3_1, R.raw.clear3_2, R.raw.clear3_3, R.raw.clear3_4, R.raw.clear3_5},
        {R.raw.clear4_1, R.raw.clear4_2, R.raw.clear4_3, R.raw.clear4_4, R.raw.clear4_5}
    };

    private final int[][] higher = new int[HIGHER.length][Sounds.STAGES];
    private Settings e;

    Feedback(Context c) {
        pool =
                new SoundPool.Builder()
                        .setMaxStreams(6)
                        .setAudioAttributes(
                                new AudioAttributes.Builder()
                                        .setUsage(AudioAttributes.USAGE_GAME)
                                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                        .build())
                        .build();
        int[] file = {
            R.raw.drop,
            R.raw.clear1,
            R.raw.clear2,
            R.raw.clear3,
            R.raw.clear4,
            R.raw.perfect,
            R.raw.correct,
            R.raw.wrong,
            R.raw.success,
            R.raw.success,
            R.raw.chain
        };
        for (int i = 0; i < sound.length; i++) sound[i] = pool.load(c, file[i], 1);
        for (int r = 0; r < higher.length; r++)
            for (int s = 0; s < Sounds.STAGES; s++) higher[r][s] = pool.load(c, HIGHER[r][s], 1);
    }

    void settings(Settings e) {
        this.e = e;
    }

    void release() {
        pool.release();
    }

    void play(int what) {
        play(what, 0);
    }

    /** The melody rises during a chain, back-to-back adds a soft chord. */
    void lineClear(int what, int combo, int b2bRun) {
        if (what == Sounds.SILENT) return;
        play(what, Sounds.stage(combo, b2bRun));
        if (b2bRun > 0) play(Sounds.CHAIN);
    }

    private void play(int what, int stage) {
        if (e == null || !Sounds.isOn(e, what)) return;
        boolean rises = stage > 0 && what >= Sounds.CLEAR1 && what <= Sounds.CLEAR4;
        // High notes sound louder, so lower the volume a bit per step.
        float volume =
                Sounds.VOLUME[what]
                        * Sounds.level01(e.soundVolume)
                        * (rises ? (float) Math.pow(0.93, stage) : 1);
        pool.play(
                rises ? higher[what - Sounds.CLEAR1][stage - 1] : sound[what],
                volume,
                volume,
                1,
                0,
                1);
    }
}

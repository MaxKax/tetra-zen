package io.github.maxkax.tetrazen;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

import io.github.maxkax.tetrazen.render.Sounds;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Background music, shuffled, while any screen of the app is visible. Stays silent if another app
 * is already playing. Main thread only.
 */
final class Music {
    private static final int[] TRACKS = {
        R.raw.music_another_august,
        R.raw.music_beginning_3,
        R.raw.music_beginning_4,
        R.raw.music_beginning_5,
        R.raw.music_beginning_6,
        R.raw.music_beginning_7,
        R.raw.music_blue_moon_beach,
        R.raw.music_bluebonnet,
        R.raw.music_budding_of_consciousness,
        R.raw.music_catmint,
        R.raw.music_daydream,
        R.raw.music_first_light_particles,
        R.raw.music_forget_me_not,
        R.raw.music_harmony_in_the_mists,
        R.raw.music_lifewave,
        R.raw.music_starfield_romance,
        R.raw.music_sunset_plains,
        R.raw.music_vaporware,
        R.raw.music_yoiyami_core_theme
    };
    private static final AudioAttributes KIND =
            new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build();
    private static final float DUCKED = 0.4f;

    /**
     * How long no screen may be visible before the music stops. Bridges switching between screens.
     */
    private static final int CROSSFADE_MS = 700, STEP_MS = 30;

    private static final Handler handler = new Handler(Looper.getMainLooper());
    private static final Runnable leaving = Music::leaveApp, fader = Music::fade;
    private static final List<Integer> playlist = new ArrayList<>();
    private static Context app;
    private static AudioManager audio;
    private static AudioFocusRequest focus;
    private static MediaPlayer player;
    private static int visible, lastTrack = -1, errors;
    private static float volume, target = 1, now = 1;

    /**
     * active: a screen is visible, hasFocus: we have audio focus, interrupted: another app took it.
     */
    private static boolean active, hasFocus, interrupted, ready;

    private Music() {}

    static void pageShown(BaseActivity b) {
        visible++;
        handler.removeCallbacks(leaving);
        if (app == null) {
            app = b.getApplicationContext();
            audio = app.getSystemService(AudioManager.class);
            focus =
                    new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                            .setAudioAttributes(KIND)
                            .setOnAudioFocusChangeListener(Music::focusChanged, handler)
                            .build();
        }
        if (!active) {
            active = true;
            interrupted = false;
        }
        volume = Sounds.level01(b.settings().music);
        check();
    }

    static void pageHidden() {
        if (--visible == 0) handler.postDelayed(leaving, CROSSFADE_MS);
    }

    static void volume(int percent) {
        volume = Sounds.level01(percent);
        check();
    }

    static void duck(boolean on) {
        target = on ? DUCKED : 1;
        handler.removeCallbacks(fader);
        handler.post(fader);
    }

    private static void leaveApp() {
        active = false;
        check();
    }

    private static void focusChanged(int what) {
        if (what == AudioManager.AUDIOFOCUS_GAIN) interrupted = false;
        else if (what == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) interrupted = true;
        else if (what == AudioManager.AUDIOFOCUS_LOSS) {
            interrupted = true;
            hasFocus = false;
        }
        // Android handles short ducking itself.
        check();
    }

    private static void check() {
        if (active && volume > 0 && !interrupted) {
            if (!hasFocus) {
                if (audio.isMusicActive()
                        || audio.requestAudioFocus(focus)
                                != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                    interrupted = true;
                    return;
                }
                hasFocus = true;
            }
            applyVolume();
            if (player == null) playNext();
            else if (ready && !player.isPlaying()) player.start();
            return;
        }
        if (player != null && ready && player.isPlaying()) player.pause();
        if (hasFocus && !interrupted) {
            hasFocus = false;
            audio.abandonAudioFocusRequest(focus);
        }
    }

    private static void playNext() {
        if (playlist.isEmpty()) {
            for (int i = 0; i < TRACKS.length; i++) playlist.add(i);
            Collections.shuffle(playlist);
            // Not the same track twice in a row
            if (playlist.get(0) == lastTrack) Collections.swap(playlist, 0, TRACKS.length - 1);
        }
        lastTrack = playlist.remove(0);
        ready = false;
        if (player == null) {
            player = new MediaPlayer();
            player.setAudioAttributes(KIND);
            player.setOnPreparedListener(
                    p -> {
                        ready = true;
                        errors = 0;
                        check();
                    });
            player.setOnCompletionListener(p -> playNext());
            player.setOnErrorListener(
                    (p, what, more) -> {
                        failed();
                        return true;
                    });
        } else player.reset();
        try (AssetFileDescriptor d = app.getResources().openRawResourceFd(TRACKS[lastTrack])) {
            player.setAudioAttributes(KIND);
            player.setDataSource(d.getFileDescriptor(), d.getStartOffset(), d.getLength());
            applyVolume();
            player.prepareAsync();
        } catch (IOException | RuntimeException e) {
            failed();
        }
    }

    /** Try the next track, give up after several errors. */
    private static void failed() {
        ready = false;
        if (++errors < 3) handler.post(Music::playNext);
    }

    private static void applyVolume() {
        if (player != null) player.setVolume(volume * now, volume * now);
    }

    private static void fade() {
        now = target > now ? Math.min(target, now + 0.04f) : Math.max(target, now - 0.04f);
        applyVolume();
        if (now != target) handler.postDelayed(fader, STEP_MS);
    }
}

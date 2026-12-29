package com.josegabriel.ipod;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import java.util.ArrayList;
import java.util.List;

/** Player de música. Continua vivo enquanto o app estiver na memória. */
final class Player {
    static final class Song {
        final Uri uri;
        final String title, artist;
        Song(Uri uri, String title, String artist) {
            this.uri = uri;
            this.title = title;
            this.artist = artist;
        }
    }

    private static final Player INSTANCE = new Player();
    static Player get() { return INSTANCE; }

    private final List<Song> queue = new ArrayList<>();
    private int index;
    private int failures;
    private MediaPlayer mp;
    private boolean prepared;
    private boolean wantPlay;
    private Context context;
    private AudioManager audio;
    private AudioFocusRequest focus;

    void play(Context c, List<Song> songs, int start) {
        context = c.getApplicationContext();
        queue.clear();
        queue.addAll(songs);
        index = start;
        failures = 0;
        load();
    }

    private void load() {
        release();
        wantPlay = requestFocus();
        mp = new MediaPlayer();
        mp.setAudioAttributes(attributes());
        mp.setOnPreparedListener(p -> {
            prepared = true;
            failures = 0;
            if (wantPlay) p.start();
        });
        mp.setOnCompletionListener(p -> skip(1));
        mp.setOnErrorListener((p, what, extra) -> {
            if (++failures < queue.size()) skip(1); else release();
            return true;
        });
        try {
            mp.setDataSource(context, queue.get(index).uri);
            mp.prepareAsync();
        } catch (Exception e) {
            release();
        }
    }

    private static AudioAttributes attributes() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();
    }

    private boolean requestFocus() {
        if (audio == null) {
            audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
            focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attributes())
                    .setOnAudioFocusChangeListener(change -> {
                        if (change < 0) pause();
                    })
                    .build();
        }
        return audio.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }

    void toggle() {
        if (mp == null) {
            if (!queue.isEmpty()) load();
        } else if (!prepared) {
            wantPlay = !wantPlay;
        } else if (mp.isPlaying()) {
            mp.pause();
        } else if (requestFocus()) {
            mp.start();
        }
    }

    void pause() {
        wantPlay = false;
        if (mp != null && prepared && mp.isPlaying()) mp.pause();
    }

    void skip(int step) {
        if (queue.isEmpty()) return;
        index = Math.floorMod(index + step, queue.size());
        load();
    }

    private void release() {
        prepared = false;
        if (mp != null) mp.release();
        mp = null;
    }

    Song current() { return queue.isEmpty() ? null : queue.get(index); }
    boolean playing() { return mp != null && prepared && mp.isPlaying(); }
    int position() { return mp != null && prepared ? mp.getCurrentPosition() : 0; }
    int duration() { return mp != null && prepared ? mp.getDuration() : 0; }
    String counter() { return (index + 1) + " de " + queue.size(); }
}

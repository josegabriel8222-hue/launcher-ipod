package com.josegabriel.ipod;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;

/** O que está tocando: no próprio launcher ou em outro app. */
final class Now {
    String title, artist, header;
    Bitmap art;
    long position, duration;
    boolean playing;
    private MediaController remote;

    /** Se o usuário já liberou o acesso às notificações. */
    static boolean allowed(Context c) {
        return sessionController(c) != Access.DENIED;
    }

    private static final class Access {
        static final Object DENIED = new Object();
    }

    private static Object sessionController(Context c) {
        try {
            MediaSessionManager manager =
                    (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
            MediaController first = null;
            for (MediaController m : manager.getActiveSessions(
                    new ComponentName(c, MediaListener.class))) {
                if (m.getMetadata() == null) continue;
                if (isPlaying(m)) return m;
                if (first == null) first = m;
            }
            return first;
        } catch (SecurityException e) {
            return Access.DENIED;
        }
    }

    private static boolean isPlaying(MediaController m) {
        PlaybackState s = m.getPlaybackState();
        return s != null && s.getState() == PlaybackState.STATE_PLAYING;
    }

    /** Devolve null se não houver nada para mostrar. */
    static Now get(Context c) {
        Player p = Player.get();
        Object found = p.playing() ? null : sessionController(c);
        MediaController m = found instanceof MediaController ? (MediaController) found : null;
        Player.Song song = p.current();
        if (m != null && (song == null || isPlaying(m))) return from(c, m);
        if (song == null) return null;
        Now n = new Now();
        n.title = song.title;
        n.artist = song.artist;
        n.header = p.counter();
        n.position = p.position();
        n.duration = p.duration();
        n.playing = p.playing();
        return n;
    }

    private static Now from(Context c, MediaController m) {
        Now n = new Now();
        n.remote = m;
        MediaMetadata data = m.getMetadata();
        n.title = text(data, MediaMetadata.METADATA_KEY_TITLE,
                MediaMetadata.METADATA_KEY_DISPLAY_TITLE, "Sem título");
        n.artist = text(data, MediaMetadata.METADATA_KEY_ARTIST,
                MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, "");
        try {
            n.header = c.getPackageManager().getApplicationLabel(
                    c.getPackageManager().getApplicationInfo(m.getPackageName(), 0)).toString();
        } catch (Exception e) {
            n.header = "Outro app";
        }
        n.art = data.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (n.art == null) n.art = data.getBitmap(MediaMetadata.METADATA_KEY_ART);
        n.duration = Math.max(0, data.getLong(MediaMetadata.METADATA_KEY_DURATION));
        PlaybackState s = m.getPlaybackState();
        if (s != null) {
            n.playing = s.getState() == PlaybackState.STATE_PLAYING;
            n.position = s.getPosition();
            if (n.playing) {
                n.position += (long) ((SystemClock.elapsedRealtime() - s.getLastPositionUpdateTime())
                        * s.getPlaybackSpeed());
            }
            n.position = Math.max(0, n.position);
            if (n.duration > 0) n.position = Math.min(n.position, n.duration);
        }
        return n;
    }

    private static String text(MediaMetadata data, String key, String other, String fallback) {
        CharSequence value = data.getText(key);
        if (value == null || value.length() == 0) value = data.getText(other);
        return value == null ? fallback : value.toString();
    }

    static void toggle(Context c) {
        Now n = get(c);
        if (n == null || n.remote == null) Player.get().toggle();
        else if (n.playing) n.remote.getTransportControls().pause();
        else n.remote.getTransportControls().play();
    }

    static void skip(Context c, int step) {
        Now n = get(c);
        if (n == null || n.remote == null) Player.get().skip(step);
        else if (step > 0) n.remote.getTransportControls().skipToNext();
        else n.remote.getTransportControls().skipToPrevious();
    }
}

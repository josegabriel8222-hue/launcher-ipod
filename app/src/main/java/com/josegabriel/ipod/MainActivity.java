package com.josegabriel.ipod;

import android.Manifest;
import android.app.Activity;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

public class MainActivity extends Activity implements IpodView.Listener {
    /** Uma tela do menu. */
    private static final class Page {
        final String title;
        final Supplier<List<Item>> supplier;
        int selected;
        Page(String title, Supplier<List<Item>> supplier) {
            this.title = title;
            this.supplier = supplier;
        }
    }

    private static final Set<String> MUSIC_PACKAGES = new HashSet<>(Arrays.asList(
            "com.spotify.music", "com.google.android.apps.youtube.music", "deezer.android.app",
            "com.apple.android.music", "com.amazon.mp3", "com.soundcloud.android",
            "com.aspiro.tidal", "com.maxmpz.audioplayer", "org.videolan.vlc",
            "com.sec.android.app.music", "com.miui.player", "com.palcomp3.android",
            "br.com.suamusica.suamusica"));

    private final Deque<Page> pages = new ArrayDeque<>();
    private IpodView view;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        view = new IpodView(this, this);
        view.black = getPreferences(MODE_PRIVATE).getBoolean("black", true);
        setContentView(view);
        fullScreen();
        pages.push(new Page("iPod", this::mainMenu));
        askPermissions();
    }

    /** Desenha também atrás da barra de status e da câmera frontal. */
    private void fullScreen() {
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams params = getWindow().getAttributes();
            params.layoutInDisplayCutoutMode = Build.VERSION.SDK_INT >= 30
                    ? WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    : WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(params);
        }
        getWindow().setStatusBarColor(0);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) fullScreen();
    }

    private void askPermissions() {
        String[] wanted = Build.VERSION.SDK_INT >= 33
                ? new String[]{Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_MEDIA_VIDEO}
                : new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
        for (String permission : wanted) {
            if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(wanted, 1);
                return;
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Botão Início do celular: volta ao menu principal.
        if (intent.hasCategory(Intent.CATEGORY_HOME)) {
            while (pages.size() > 1) pages.pop();
            view.nowPlaying = false;
            refresh();
        }
    }

    private void refresh() {
        Page page = pages.peek();
        view.title = view.nowPlaying ? "Tocando agora" : page.title;
        view.items = page.supplier.get();
        page.selected = Math.max(0, Math.min(page.selected, view.items.size() - 1));
        view.selected = page.selected;
        view.invalidate();
    }

    private void open(String title, Supplier<List<Item>> supplier) {
        pages.push(new Page(title, supplier));
        refresh();
    }

    private List<Item> mainMenu() {
        List<Item> list = new ArrayList<>();
        list.add(new Item("Músicas", null, () -> {
            List<Item> songs = songs();
            open("Músicas", () -> songs);
        }));
        list.add(new Item("Vídeos", null, () -> {
            List<Item> videos = videos();
            open("Vídeos", () -> videos);
        }));
        list.add(new Item("Apps de música", null, () -> {
            List<Item> apps = apps(true);
            open("Apps de música", () -> apps);
        }));
        list.add(new Item("Todos os apps", null, () -> {
            List<Item> apps = apps(false);
            open("Todos os apps", () -> apps);
        }));
        list.add(new Item("Tocando agora", null, this::showNowPlaying));
        list.add(new Item("Cor", view.black ? "Preto" : "Prata", () -> {
            view.black = !view.black;
            getPreferences(MODE_PRIVATE).edit().putBoolean("black", view.black).apply();
            refresh();
        }));
        list.add(new Item("Escolher launcher", null,
                () -> start(new Intent(Settings.ACTION_HOME_SETTINGS))));
        list.add(new Item("Ajustes do celular", null,
                () -> start(new Intent(Settings.ACTION_SETTINGS))));
        return list;
    }

    private void showNowPlaying() {
        view.nowPlaying = true;
        refresh();
    }

    private List<Item> songs() {
        List<Player.Song> songs = new ArrayList<>();
        Uri base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        String[] columns = {MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST};
        try (Cursor c = getContentResolver().query(base, columns,
                MediaStore.Audio.Media.IS_MUSIC + " != 0", null,
                MediaStore.Audio.Media.TITLE + " COLLATE NOCASE")) {
            while (c != null && c.moveToNext()) {
                String artist = c.getString(2);
                if (artist == null || artist.equals("<unknown>")) artist = "Artista desconhecido";
                songs.add(new Player.Song(ContentUris.withAppendedId(base, c.getLong(0)),
                        String.valueOf(c.getString(1)), artist));
            }
        } catch (SecurityException e) {
            toast("Permita o acesso às músicas nas configurações do app");
        }
        List<Item> list = new ArrayList<>();
        for (int i = 0; i < songs.size(); i++) {
            int position = i;
            list.add(new Item(songs.get(i).title, songs.get(i).artist, () -> {
                Player.get().play(this, songs, position);
                showNowPlaying();
            }));
        }
        return list;
    }

    private List<Item> videos() {
        List<Item> list = new ArrayList<>();
        Uri base = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
        String[] columns = {MediaStore.Video.Media._ID, MediaStore.Video.Media.DISPLAY_NAME};
        try (Cursor c = getContentResolver().query(base, columns, null, null,
                MediaStore.Video.Media.DATE_ADDED + " DESC")) {
            while (c != null && c.moveToNext()) {
                Uri uri = ContentUris.withAppendedId(base, c.getLong(0));
                list.add(new Item(String.valueOf(c.getString(1)), null, () -> {
                    Player.get().pause();
                    start(new Intent(Intent.ACTION_VIEW).setDataAndType(uri, "video/*")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
                }));
            }
        } catch (SecurityException e) {
            toast("Permita o acesso aos vídeos nas configurações do app");
        }
        return list;
    }

    private List<Item> apps(boolean musicOnly) {
        PackageManager pm = getPackageManager();
        Set<String> music = new HashSet<>(MUSIC_PACKAGES);
        for (ResolveInfo r : pm.queryIntentServices(
                new Intent("android.media.browse.MediaBrowserService"), 0)) {
            music.add(r.serviceInfo.packageName);
        }
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<Item> list = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(launcher, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            if (musicOnly && !music.contains(pkg)
                    && !r.loadLabel(pm).toString().toLowerCase(java.util.Locale.ROOT).contains("esound")
                    && r.activityInfo.applicationInfo.category != ApplicationInfo.CATEGORY_AUDIO) {
                continue;
            }
            String name = r.activityInfo.name;
            list.add(new Item(r.loadLabel(pm).toString(), null, () -> start(new Intent(launcher)
                    .setClassName(pkg, name)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))));
        }
        list.sort((a, b) -> a.title.compareToIgnoreCase(b.title));
        return list;
    }

    private void start(Intent intent) {
        try {
            startActivity(intent);
        } catch (Exception e) {
            toast("Não consegui abrir");
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    public void onMenu() {
        if (view.nowPlaying) view.nowPlaying = false;
        else if (pages.size() > 1) pages.pop();
        refresh();
    }

    @Override
    public void onBackPressed() {
        onMenu();
    }

    @Override
    public void onSelect() {
        if (view.nowPlaying) {
            Now now = Now.get(this);
            if (!Now.allowed(this) && (now == null || !now.playing)) {
                start(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            } else {
                Now.toggle(this);
            }
        } else if (!view.items.isEmpty()) {
            view.items.get(view.selected).action.run();
        }
        view.invalidate();
    }

    @Override
    public void onScroll(int step) {
        if (view.nowPlaying || view.items.isEmpty()) return;
        Page page = pages.peek();
        page.selected = Math.max(0, Math.min(page.selected + step, view.items.size() - 1));
        view.selected = page.selected;
        view.invalidate();
    }

    @Override
    public void onPrevious() {
        Now.skip(this, -1);
        view.invalidate();
    }

    @Override
    public void onNext() {
        Now.skip(this, 1);
        view.invalidate();
    }

    @Override
    public void onPlayPause() {
        Now.toggle(this);
        view.invalidate();
    }
}

package com.josegabriel.ipod;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Desenha o iPod (tela + roda de clique) e interpreta os toques. */
final class IpodView extends View {
    interface Listener {
        void onMenu();
        void onSelect();
        void onScroll(int step);
        void onPrevious();
        void onNext();
        void onPlayPause();
    }

    private final Listener listener;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    final RectF screen = new RectF();

    String title = "iPod";
    String empty = "Nada aqui";
    List<Item> items = new ArrayList<>();
    int selected;
    boolean nowPlaying;
    boolean black = true;

    private float cx, cy, outer, inner, lastAngle, turned;
    private boolean onRing, moved;

    IpodView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setKeepScreenOn(false);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        float pad = w * 0.06f;
        screen.set(pad, h * 0.05f, w - pad, h * 0.52f);
        outer = Math.min(w * 0.40f, h * 0.20f);
        inner = outer * 0.38f;
        cx = w / 2f;
        cy = screen.bottom + (h - screen.bottom) / 2f;
    }

    @Override
    protected void onDraw(Canvas c) {
        paint.setShader(new LinearGradient(0, 0, getWidth(), getHeight(),
                black ? 0xFF2C2D31 : 0xFFE9EBEF, black ? 0xFF0B0B0D : 0xFFB9BEC6, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, getWidth(), getHeight(), paint);
        paint.setShader(null);
        drawScreen(c);
        drawWheel(c);
        if (nowPlaying) postInvalidateDelayed(500);
    }

    private void drawScreen(Canvas c) {
        float radius = screen.width() * 0.04f;
        paint.setColor(black ? 0xFF000000 : 0xFF22252A);
        RectF frame = new RectF(screen);
        frame.inset(-8, -8);
        c.drawRoundRect(frame, radius, radius, paint);

        c.save();
        c.clipRect(screen);
        paint.setColor(0xFFFFFFFF);
        c.drawRect(screen, paint);

        float row = screen.height() / 8f;
        // Na tela da música não há faixa de título: a capa ocupa tudo.
        if (!nowPlaying) {
            paint.setColor(0xFFDDE1E7);
            c.drawRect(screen.left, screen.top, screen.right, screen.top + row, paint);
            text.setTypeface(Typeface.DEFAULT_BOLD);
            draw(c, (playingNow() ? "▶ " : "") + title, screen.top, row, 0xFF111111, Paint.Align.CENTER);
        }

        if (nowPlaying) {
            drawNowPlaying(c, row);
        } else if (items.isEmpty()) {
            text.setTypeface(Typeface.DEFAULT);
            draw(c, empty, screen.top + row * 3, row, 0xFF666666, Paint.Align.CENTER);
        } else {
            int visible = 7;
            int first = Math.max(0, Math.min(selected - visible / 2, items.size() - visible));
            for (int i = first; i < Math.min(items.size(), first + visible); i++) {
                float top = screen.top + row * (i - first + 1);
                boolean on = i == selected;
                if (on) {
                    paint.setColor(0xFF2F7CF6);
                    c.drawRect(screen.left, top, screen.right, top + row, paint);
                }
                Item item = items.get(i);
                text.setTypeface(Typeface.DEFAULT_BOLD);
                String label = item.subtitle == null ? item.title : item.title + " · " + item.subtitle;
                draw(c, label, top, row, on ? 0xFFFFFFFF : 0xFF111111, Paint.Align.LEFT);
            }
        }
        c.restore();
    }

    private boolean playingNow() {
        Now n = Now.get(getContext());
        return n != null && n.playing;
    }

    private void drawNowPlaying(Canvas c, float row) {
        Now n = Now.get(getContext());
        text.setTypeface(Typeface.DEFAULT);
        if (!Now.allowed(getContext()) && (n == null || !n.playing)) {
            draw(c, "Para ver a música de outros apps,", screen.top + row * 5.9f, row,
                    0xFF2F7CF6, Paint.Align.CENTER);
            draw(c, "toque no centro da roda", screen.top + row * 6.7f, row,
                    0xFF2F7CF6, Paint.Align.CENTER);
        }
        if (n == null) {
            draw(c, "Nenhuma música", screen.top + row * 3, row, 0xFF666666, Paint.Align.CENTER);
            return;
        }
        float titleTop = screen.top + row * 2.3f;
        boolean cover = n.art != null;
        if (cover) {
            drawCover(c, n.art, row);
            titleTop = screen.top + row * 4.5f;
        } else {
            draw(c, n.header, screen.top + row, row, 0xFF666666, Paint.Align.CENTER);
        }
        text.setTypeface(Typeface.DEFAULT_BOLD);
        draw(c, n.title, titleTop, row * 0.8f, cover ? 0xFFFFFFFF : 0xFF111111, Paint.Align.CENTER);
        text.setTypeface(Typeface.DEFAULT);
        draw(c, n.artist, titleTop + row * 0.7f, row * 0.8f, cover ? 0xFFDDDDDD : 0xFF444444, Paint.Align.CENTER);

        if (n.duration <= 0 || (!n.playing && !Now.allowed(getContext()))) return;
        float left = screen.left + row * 0.6f, right = screen.right - row * 0.6f;
        float y = screen.top + row * 6;
        float done = Math.min(1f, (float) n.position / n.duration);
        paint.setColor(0xFFD5D9DF);
        c.drawRect(left, y, right, y + row * 0.2f, paint);
        paint.setColor(0xFF2F7CF6);
        c.drawRect(left, y, left + (right - left) * done, y + row * 0.2f, paint);
        draw(c, time(n.position) + " / " + time(n.duration), screen.top + row * 6.4f, row,
                cover ? 0xFFFFFFFF : 0xFF444444, Paint.Align.CENTER);
    }

    /** Capa preenchendo a tela, abaixo do título, escurecida embaixo para o texto aparecer. */
    private void drawCover(Canvas c, Bitmap art, float row) {
        RectF area = new RectF(screen);
        float scale = Math.max(area.width() / art.getWidth(), area.height() / art.getHeight());
        float w = art.getWidth() * scale, h = art.getHeight() * scale;
        RectF box = new RectF(area.centerX() - w / 2, area.centerY() - h / 2,
                area.centerX() + w / 2, area.centerY() + h / 2);
        c.save();
        c.clipRect(area);
        paint.setColor(0xFFFFFFFF);
        paint.setFilterBitmap(true);
        c.drawBitmap(art, null, box, paint);
        paint.setShader(new LinearGradient(0, screen.top + row * 3.5f, 0, screen.bottom,
                new int[]{0x00000000, 0xCC000000, 0xE6000000}, new float[]{0f, 0.4f, 1f},
                Shader.TileMode.CLAMP));
        c.drawRect(area, paint);
        paint.setShader(null);
        c.restore();
    }

    private static String time(long ms) {
        return String.format(Locale.US, "%d:%02d", ms / 60000, ms / 1000 % 60);
    }

    private void draw(Canvas c, String value, float top, float row, int color, Paint.Align align) {
        text.setTextSize(row * 0.48f);
        text.setColor(color);
        text.setTextAlign(align);
        float margin = row * 0.35f;
        CharSequence fit = TextUtils.ellipsize(value, text, screen.width() - margin * 2,
                TextUtils.TruncateAt.END);
        float x = align == Paint.Align.CENTER ? screen.centerX() : screen.left + margin;
        float y = top + row / 2f - (text.ascent() + text.descent()) / 2f;
        c.drawText(fit, 0, fit.length(), x, y, text);
    }

    private void drawWheel(Canvas c) {
        paint.setColor(black ? 0xFF17181B : 0xFFFAFAFB);
        c.drawCircle(cx, cy, outer, paint);
        paint.setColor(black ? 0xFF34363B : 0xFFC3C8CF);
        c.drawCircle(cx, cy, inner, paint);

        paint.setColor(black ? 0xFFE6E7EA : 0xFF8A9099);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextSize(outer * 0.15f);
        float mid = (outer + inner) / 2f;
        float half = paint.getTextSize() * 0.35f;
        c.drawText("MENU", cx, cy - mid + half, paint);

        float s = outer * 0.07f;
        triangle(c, cx + mid - s, cy, s);
        triangle(c, cx + mid + s, cy, s);
        triangle(c, cx - mid + s, cy, -s);
        triangle(c, cx - mid - s, cy, -s);
        triangle(c, cx - s, cy + mid, s);
        c.drawRect(cx + s * 0.4f, cy + mid - s, cx + s * 0.8f, cy + mid + s, paint);
        c.drawRect(cx + s * 1.3f, cy + mid - s, cx + s * 1.7f, cy + mid + s, paint);
    }

    private void triangle(Canvas c, float x, float y, float s) {
        Path path = new Path();
        path.moveTo(x - s, y - Math.abs(s));
        path.lineTo(x + s, y);
        path.lineTo(x - s, y + Math.abs(s));
        path.close();
        c.drawPath(path, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float dx = e.getX() - cx, dy = e.getY() - cy;
        double distance = Math.hypot(dx, dy);
        float angle = (float) Math.toDegrees(Math.atan2(dy, dx));
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                onRing = distance <= outer * 1.15f && distance > inner;
                moved = false;
                turned = 0;
                lastAngle = angle;
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!onRing) return true;
                float delta = angle - lastAngle;
                if (delta > 180) delta -= 360;
                if (delta < -180) delta += 360;
                lastAngle = angle;
                turned += delta;
                while (Math.abs(turned) >= 22) {
                    int step = turned > 0 ? 1 : -1;
                    turned -= step * 22;
                    moved = true;
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    listener.onScroll(step);
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (moved) return true;
                performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                if (distance <= inner) {
                    listener.onSelect();
                } else if (distance <= outer * 1.15f) {
                    if (Math.abs(dx) > Math.abs(dy)) {
                        if (dx > 0) listener.onNext(); else listener.onPrevious();
                    } else {
                        if (dy > 0) listener.onPlayPause(); else listener.onMenu();
                    }
                }
                invalidate();
                return true;
            default:
                return true;
        }
    }
}

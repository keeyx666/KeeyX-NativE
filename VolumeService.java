package com.x.keeyx;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.provider.Settings;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Tombol volume melayang (+ / -) di tepi layar, di atas semua aplikasi.
 * Warna: mode "app" = mengikuti tema KeeyX Editor (dikirim halaman lewat AndroidVolume.appColor),
 *        mode "custom" = warna pilihan bebas dari pengguna.
 */
public class VolumeService extends Service {
    static final String PREFS = "keeyx_volume";
    static final int DEF_C1 = 0xFF5AA2FF;     // --ac bawaan editor
    static final int DEF_C2 = 0xFF2F6FD6;     // --ac2 bawaan editor
    static final int DEF_CUSTOM = 0xFF1565C0;

    static VolumeService instance;

    private WindowManager wm;
    private AudioManager audio;
    private SharedPreferences prefs;
    private LinearLayout root;
    private View ball;
    private TextView up, down;
    private WindowManager.LayoutParams lp;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable collapse = new Runnable() { public void run() { setOpen(false); } };
    private boolean open = false;
    private boolean ready = false;
    private int lastWidth = 0, lastHeight = 0;
    private final SharedPreferences.OnSharedPreferenceChangeListener listener =
            new SharedPreferences.OnSharedPreferenceChangeListener() {
                public void onSharedPreferenceChanged(SharedPreferences p, String k) { applyStyle(); }
            };

    @Override public IBinder onBind(Intent intent) { return null; }

    /** Pengguna sudah menyalakan tombol DAN izin "tampil di atas aplikasi lain" masih ada? */
    static boolean wanted(Context c) {
        return c.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("enabled", false)
                && Settings.canDrawOverlays(c);
    }

    /** Matikan layanan tombol. TIDAK dipanggil otomatis saat aplikasi berhenti/ditutup: tombol tetap hidup sampai dimatikan dari Pengaturan. */
    static void stopNow(Context c) {
        try { c.stopService(new Intent(c, VolumeService.class)); } catch (Throwable t) {}
    }

    /** Aman dipanggil berkali-kali; dipakai tiap aplikasi dibuka supaya tombol muncul lagi. */
    static void start(Context c) {
        try {
            if (instance == null && wanted(c)) c.startForegroundService(new Intent(c, VolumeService.class));
        } catch (Throwable t) {}
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            goForeground();
            if (!wanted(this)) { stopSelf(); return START_NOT_STICKY; }
            if (!ready) attach();
            instance = this;
        } catch (Throwable t) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY; // aplikasi ditutup / proses dimatikan sistem: layanan dihidupkan lagi, tombol tetap ada
    }

    private void goForeground() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("volume", "Tombol volume", NotificationManager.IMPORTANCE_MIN));
        Notification.Builder b = new Notification.Builder(this, "volume")
                .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
                .setContentTitle("Tombol volume aktif")
                .setOngoing(true);
        Intent open = getPackageManager().getLaunchIntentForPackage(getPackageName());
        if (open != null) b.setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE));
        if (Build.VERSION.SDK_INT >= 34) startForeground(74, b.build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(74, b.build());
    }

    private void attach() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        ball = new View(this);
        up = label("+");
        down = label("−");
        ball.setOnTouchListener(new Touch(false, new Runnable() { public void run() { setOpen(true); } }));
        up.setOnTouchListener(new Touch(true, new Runnable() {
            public void run() { adjust(AudioManager.ADJUST_RAISE); } }));
        down.setOnTouchListener(new Touch(true, new Runnable() {
            public void run() { adjust(AudioManager.ADJUST_LOWER); } }));
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.addView(ball);
        root.addView(up);
        root.addView(down);

        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        lp.x = targetX();
        lp.y = initialY();
        lastWidth = screenWidth();
        lastHeight = screenHeight();
        wm.addView(root, lp);
        ready = true;
        applyStyle();
        prefs.registerOnSharedPreferenceChangeListener(listener);
    }

    // ---------- warna ----------
    private boolean followApp() { return !"custom".equals(prefs.getString("cmode", "app")); }

    private int colorA() {
        return followApp() ? prefs.getInt("c1", DEF_C1) : prefs.getInt("color", DEF_CUSTOM);
    }

    private int colorB() {
        return followApp() ? prefs.getInt("c2", DEF_C2) : prefs.getInt("color", DEF_CUSTOM);
    }

    /** Teks/cincin putih di warna gelap, gelap di warna terang (mis. tema abu-abu muda). */
    private int fg() {
        int a = colorA(), b = colorB();
        double l = (lum(a) + lum(b)) / 2.0;
        return l > 0.62 ? 0xFF111111 : Color.WHITE;
    }

    private static double lum(int c) {
        return (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0;
    }

    // ---------- 30 model: 6 bentuk x 5 gaya (model = bentuk * 5 + gaya) ----------
    private int model() { return Math.max(0, Math.min(29, prefs.getInt("model", 0))); }

    /** part: 0 = bulatan, 1 = tombol +, 2 = tombol - */
    private GradientDrawable skin(int part) {
        int shape = model() / 5, style = model() % 5;
        float s = sizePx(), r = s / 2f, q = s * 0.1f;
        float tl = r, tr = r, br = r, bl = r;
        switch (shape) {
            case 1: tl = tr = br = bl = s * 0.3f; break;                    // squircle
            case 2: tl = tr = br = bl = q; break;                           // kotak
            case 3: tr = bl = q; break;                                     // daun
            case 4: br = q; break;                                          // tetes
            case 5: if (part == 1) br = bl = q; if (part == 2) tl = tr = q; break; // kapsul belah
            default: break;                                                 // bulat
        }
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadii(new float[]{tl, tl, tr, tr, br, br, bl, bl});
        int a = colorA(), b = colorB();
        switch (style) {
            case 1: g.setColor(a); break;                                                   // polos
            case 2: g.setColor(0x73000000); g.setStroke(dp(3), a); break;                   // garis
            case 3: g.setColor((a & 0x00FFFFFF) | 0x80000000); g.setStroke(dp(2), 0xB3FFFFFF); break; // kaca
            case 4: g.setColor(0xF0101420); g.setStroke(dp(3), a); break;                   // neon
            default:                                                                        // gradasi
                g.setOrientation(GradientDrawable.Orientation.TL_BR);
                g.setColors(new int[]{a, b});
        }
        if (part == 0 && style < 2) g.setStroke(dp(4), fg());
        return g;
    }

    private int textColor() {
        int style = model() % 5;
        if (style < 2) return fg();
        return style == 4 ? colorA() : Color.WHITE;
    }

    private TextView label(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(Color.WHITE);
        v.setIncludeFontPadding(false);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }

    private void adjust(int dir) {
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, AudioManager.FLAG_SHOW_UI);
    }

    // ---------- ukuran & posisi ----------
    private int sizePx() { return dp(prefs.getInt("size", 48)); }
    private float show() { return prefs.getInt("show", 50) / 100f; }
    private boolean rightSide() { return "right".equals(prefs.getString("side", "right")); }

    private int screenWidth() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return wm.getCurrentWindowMetrics().getBounds().width();
        }
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        return m.widthPixels;
    }

    private int screenHeight() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return wm.getCurrentWindowMetrics().getBounds().height();
        }
        DisplayMetrics m = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(m);
        return m.heightPixels;
    }

    private int targetX() {
        int s = sizePx();
        int w = screenWidth();
        return rightSide() ? w - (int) (s * show()) : -(int) (s * (1f - show()));
    }

    private int stackHeight() {
        return sizePx() * 3 + dp(prefs.getInt("gap", 12));
    }

    private int initialY() {
        float ratio = prefs.getFloat("y_ratio", -1f);
        if (ratio >= 0f) return yFromRatio(ratio);
        return Math.max(0, prefs.getInt("y", screenHeight() / 3));
    }

    private int yFromRatio(float ratio) {
        int maxY = Math.max(0, screenHeight() - stackHeight());
        return (int) (Math.min(1f, Math.max(0f, ratio)) * maxY);
    }

    private float currentYRatio() {
        int maxY = Math.max(1, screenHeight() - stackHeight());
        return Math.min(1f, Math.max(0f, (float) lp.y / maxY));
    }

    private void applyStyle() {
        if (!ready) return;
        int width = screenWidth(), height = screenHeight();
        if (width != lastWidth || height != lastHeight) {
            lp.x = targetX();
            lp.y = yFromRatio(prefs.getFloat("y_ratio", 0.5f));
            lastWidth = width;
            lastHeight = height;
        }
        int s = sizePx();
        int hidden = (int) (s * (1f - show()));
        boolean bubble = prefs.getBoolean("bubble", false);
        int gap = dp(prefs.getInt("gap", 12));
        root.setAlpha((100 - prefs.getInt("transp", 0)) / 100f);
        ball.setBackground(skin(0));
        up.setBackground(skin(1));
        down.setBackground(skin(2));
        int fg = textColor();
        up.setTextColor(fg);
        down.setTextColor(fg);

        ball.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        up.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(s, s);
        dl.topMargin = gap;
        down.setLayoutParams(dl);

        for (TextView t : new TextView[]{up, down}) {
            t.setTextSize(TypedValue.COMPLEX_UNIT_PX, s * 0.5f);
            t.setGravity(Gravity.CENTER);
            if (rightSide()) t.setPadding(0, 0, hidden, 0); else t.setPadding(hidden, 0, 0, 0);
        }

        ball.setVisibility(bubble && !open ? View.VISIBLE : View.GONE);
        boolean controlsVisible = !bubble || open;
        up.setVisibility(controlsVisible ? View.VISIBLE : View.GONE);
        down.setVisibility(controlsVisible ? View.VISIBLE : View.GONE);
        lp.x = targetX();
        lp.y = Math.min(Math.max(0, lp.y), Math.max(0, screenHeight() - stackHeight()));
        if (root.isAttachedToWindow()) wm.updateViewLayout(root, lp);
    }

    private void setOpen(boolean o) {
        open = o;
        applyStyle();
        if (o) {
            TextView[] ts = {up, down};
            for (int i = 0; i < ts.length; i++) {
                TextView t = ts[i];
                t.setAlpha(0f);
                t.setScaleX(0.6f);
                t.setScaleY(0.6f);
                t.animate().alpha(1f).scaleX(1f).scaleY(1f)
                        .setStartDelay(i * 50L).setDuration(240)
                        .setInterpolator(new OvershootInterpolator(1.5f)).start();
            }
        }
        armCollapse();
    }

    private void armCollapse() {
        h.removeCallbacks(collapse);
        if (open) h.postDelayed(collapse, 3000);
    }

    /** Sentuh: ketuk = aksi, tahan = ulang, geser = pindah lalu menempel ke tepi. */
    private class Touch implements View.OnTouchListener {
        private final boolean repeat;
        private final Runnable action;
        private float sx, sy;
        private int px, py;
        private boolean moved, held;
        private final Runnable rep = new Runnable() {
            public void run() {
                held = true;
                action.run();
                ball.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                h.postDelayed(this, 120);
            }
        };

        Touch(boolean repeat, Runnable action) { this.repeat = repeat; this.action = action; }

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    sx = e.getRawX(); sy = e.getRawY();
                    px = lp.x; py = lp.y;
                    moved = false; held = false;
                    v.animate().cancel();
                    v.animate().scaleX(0.86f).scaleY(0.86f).alpha(0.85f).setStartDelay(0).setDuration(90).start();
                    h.removeCallbacks(collapse);
                    if (repeat) h.postDelayed(rep, 450);
                    break;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - sx, dy = e.getRawY() - sy;
                    if (!moved && !held && Math.abs(dx) + Math.abs(dy) > dp(10)) {
                        moved = true;
                        h.removeCallbacks(rep);
                    }
                    if (moved) {
                        lp.x = px + (int) dx;
                        lp.y = Math.min(Math.max(0, py + (int) dy), Math.max(0, screenHeight() - stackHeight()));
                        wm.updateViewLayout(root, lp);
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().cancel();
                    v.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(0).setDuration(180)
                            .setInterpolator(new OvershootInterpolator(2.5f)).start();
                    h.removeCallbacks(rep);
                    if (moved) snap();
                    else if (!held && e.getActionMasked() == MotionEvent.ACTION_UP) {
                        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        action.run();
                    }
                    armCollapse();
                    break;
            }
            return true;
        }
    }

    private void snap() {
        int w = screenWidth();
        String side = (lp.x + sizePx() / 2 < w / 2) ? "left" : "right";
        prefs.edit().putString("side", side).putFloat("y_ratio", currentYRatio()).putInt("y", lp.y).apply();
        int from = lp.x, to = targetX();
        lp.x = from;
        ValueAnimator a = ValueAnimator.ofInt(from, to);
        a.setDuration(200);
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator va) {
                lp.x = (Integer) va.getAnimatedValue();
                if (root.isAttachedToWindow()) wm.updateViewLayout(root, lp);
            }
        });
        a.start();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (ready) {
            lastWidth = 0;
            lastHeight = 0;
            applyStyle();
        }
    }

    @Override
    public void onDestroy() {
        instance = null;
        h.removeCallbacksAndMessages(null);
        if (ready) {
            prefs.unregisterOnSharedPreferenceChangeListener(listener);
            if (root.isAttachedToWindow()) wm.removeView(root);
            ready = false;
        }
        super.onDestroy();
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}

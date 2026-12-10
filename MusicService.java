package com.x.keeyx;

import android.animation.ValueAnimator;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.PixelFormat;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.view.animation.DecelerateInterpolator;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/** Menjaga aplikasi tetap hidup saat musik diputar + tombol musik melayang. */
public class MusicService extends Service {
  static MusicService instance;
  static boolean playing = true;
  static volatile boolean en;
  static boolean background = false;
  static String doc = "";
  static String data = "null";
  static int position = 0;
  static int duration = 0;
  static int bubbleDp = 44; // ukuran piringan melayang (dp), diatur dari editor

  private final Handler main = new Handler(Looper.getMainLooper());
  private PowerManager.WakeLock lock;
  private CassetteView bubble;  // piringan melayang: View native (bukan WebView)
  private WebView menu;
  private WebView spare;        // popup yang sudah disiapkan, dipakai ulang supaya langsung muncul
  private String spareDoc;
  private boolean spareLoaded;
  private String origin = "0% 100%"; // titik asal animasi popup: arah kaset
  private int lastH;            // tinggi popup terakhir (cegah loncat ukuran)
  private WindowManager.LayoutParams menuParams, bubbleParams;
  private long closedOutside;
  private ValueAnimator snapAnim;
  private MediaSession session; // tombol earphone
  private boolean typing;       // sedang mencari lagu di popup
  private int baseY, baseH;     // posisi popup sebelum keyboard muncul
  private boolean kbFloating; // keyboard melayang: tidak memakai ruang bawah layar, popup tidak perlu digeser
  private int imeH;             // tinggi keyboard yang sebenarnya (dari sistem), 0 = belum diketahui
  private int imeTop;           // batas atas keyboard di layar (px), dihitung dari bagian keyboard yang menimpa popup; 0 = belum diketahui
  private boolean imeShown;     // sistem melaporkan keyboard sedang tampil
  private boolean probing;      // sedang mengukur tinggi keyboard (jendela popup sesaat disembunyikan)
  private int wantH;            // tinggi isi popup terakhir yang dilaporkan halaman
  private ValueAnimator menuAnim; // gerak popup naik/turun (satu frame per vsync = ikut Hz layar)
  private boolean dragging;     // kaset sedang digeser: ukuran popup dikunci, hanya posisi yang diperbarui (halus)
  private boolean dragLock, dragAbove; // saat digeser: popup tetap di sisi (atas/bawah) yang sama, tidak melompat saat piringan melewati tengah layar
  private boolean side;         // layar pendek (landscape): popup ditaruh di samping piringan
  // false = kartu musik sistem di layar kunci/notifikasi disembunyikan (tombol earphone ikut tidak aktif); true = tampil lagi
  private static final boolean SHOW_MEDIA_CARD = true;
  private float peek = 0.12f; // bagian piringan yang menyelip keluar layar (bisa diatur di pengaturan, 0 - 0.5)

  @Override
  public IBinder onBind(Intent i) { return null; }

  @Override
  public void onCreate() {
    super.onCreate();
    instance = this;
    createChannel(this);
    Notification.Builder b = Build.VERSION.SDK_INT >= 26
        ? new Notification.Builder(this, "music")
        : new Notification.Builder(this).setPriority(Notification.PRIORITY_MIN);
    PendingIntent open = PendingIntent.getActivity(this, 0, openIntent(),
        Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
    Notification n = b.setSmallIcon(android.R.drawable.ic_media_play)
        .setContentTitle(en ? "Music is on" : "Musik aktif")
        .setContentIntent(open)
        .setOngoing(true)
        .setVisibility(Notification.VISIBILITY_SECRET)
        .build();
    try {
      if (Build.VERSION.SDK_INT >= 29) startForeground(73, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
      else startForeground(73, n);
    } catch (Throwable e) { // Android 12+/HyperOS/MIUI menolak layanan latar dari kondisi tertentu: berhenti rapi, aplikasi tidak ikut crash
      instance = null;
      stopSelf();
      return;
    }
    PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
    lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "73ml:music");
    lock.setReferenceCounted(false);
    session = new MediaSession(this, "73ml");
    watchHz();
    session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
    session.setCallback(new MediaSession.Callback() {
      @Override public void onPlay() { MainActivity.command("play"); }
      @Override public void onPause() { MainActivity.command("pause"); }
      @Override public void onStop() { MainActivity.command("pause"); }
      @Override public void onSkipToNext() { MainActivity.command("muNext"); }
      @Override public void onSkipToPrevious() { MainActivity.command("muPrev"); }
    }, main);
    session.setActive(SHOW_MEDIA_CARD);
    refresh();
  }

  static void createChannel(Context c) {
    if (Build.VERSION.SDK_INT < 26) return;
    NotificationChannel ch = new NotificationChannel("music", "Musik", NotificationManager.IMPORTANCE_MIN);
    c.getSystemService(NotificationManager.class).createNotificationChannel(ch);
  }

  @Override
  public int onStartCommand(Intent i, int flags, int startId) {
    refresh();
    return START_NOT_STICKY;
  }

  // Layar tembus pandang: hanya membuka file manager lalu mengirim lagu ke aplikasi di belakang
  public static class PickActivity extends android.app.Activity {
    @Override
    protected void onCreate(android.os.Bundle state) {
      super.onCreate(state);
      if (state != null) return;
      try {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, 1);
      } catch (Exception e) {
        android.widget.Toast.makeText(this, "File manager tidak tersedia", android.widget.Toast.LENGTH_SHORT).show();
        finish();
      }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
      super.onActivityResult(req, res, data);
      if (res != RESULT_OK || data == null) {
        finish();
        return;
      }
      final java.util.ArrayList<android.net.Uri> uris = new java.util.ArrayList<>();
      if (data.getClipData() != null) {
        for (int k = 0; k < data.getClipData().getItemCount(); k++) uris.add(data.getClipData().getItemAt(k).getUri());
      } else if (data.getData() != null) {
        uris.add(data.getData());
      }
      // Langsung kembali ke aplikasi sebelumnya; penyalinan berjalan di belakang
      moveTaskToBack(true);
      new Thread(() -> {
        final org.json.JSONArray arr = copy(uris);
        runOnUiThread(() -> {
          if (arr.length() > 0) MainActivity.command("add:" + arr.toString());
          finish();
        });
      }).start();
    }

    // Disalin ke cache, karena izin baca file hilang begitu layar ini ditutup
    private org.json.JSONArray copy(java.util.List<android.net.Uri> uris) {
      org.json.JSONArray arr = new org.json.JSONArray();
      java.io.File dir = new java.io.File(getCacheDir(), "pick");
      dir.mkdirs();
      java.io.File[] old = dir.listFiles();
      if (old != null) for (java.io.File f : old) f.delete();
      long stamp = System.currentTimeMillis();
      int n = 0;
      for (android.net.Uri u : uris) {
        try {
          String name = "Lagu";
          try (android.database.Cursor c = getContentResolver().query(u,
              new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && c.getString(0) != null) name = c.getString(0);
          }
          java.io.File f = new java.io.File(dir, stamp + "-" + (n++));
          try (java.io.InputStream in = getContentResolver().openInputStream(u);
               java.io.OutputStream out = new java.io.FileOutputStream(f)) {
            byte[] buf = new byte[65536];
            int len;
            while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
          }
          String type = getContentResolver().getType(u);
          arr.put(new org.json.JSONObject()
              .put("u", android.net.Uri.fromFile(f).toString())
              .put("n", name)
              .put("t", type == null ? "" : type));
        } catch (Exception e) {}
      }
      return arr;
    }
  }

  private Intent openIntent() {
    return new Intent(this, MainActivity.class)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
  }

  void refresh() {
    if (session != null) {
      session.setPlaybackState(new PlaybackState.Builder()
          .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
              | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS)
          .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED,
              PlaybackState.PLAYBACK_POSITION_UNKNOWN, playing ? 1f : 0f)
          .build());
    }
    if (lock != null) {
      if (playing) lock.acquire(4L * 60 * 60 * 1000); // batas 4 jam: cegah wake lock menggantung
      else if (lock.isHeld()) lock.release();
    }
    boolean show = background && (Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this));
    if (show && bubble == null && doc.length() > 0) addBubble();
    if (!show) {
      removeBubble();
      removeMenu();
    }
  }

  // Kirim keadaan terbaru ke tombol dan menu melayang
  void sync() {
    int want = 44;
    try { want = new org.json.JSONObject(data).optInt("bs", 44); } catch (Throwable t) {}
    want = Math.max(26, Math.min(76, want));
    float wantPeek = peekPref();
    if (want != bubbleDp || wantPeek != peek) {
      bubbleDp = want;
      peek = wantPeek;
      if (bubble != null) { // ukuran jendela berubah: pasang ulang piringan
        removeBubble();
        removeMenu();
        refresh();
      }
    }
    if (bubble != null) bubble.update(data);
    apply(menu);
    fillNative();
  }

  void time() {
    timeNative();
    if (menu != null) menu.evaluateJavascript("window.ovTime&&ovTime(" + position + "," + duration + ")", null);
  }

  // Data untuk popup: tanpa gambar kaset (hanya dipakai piringan native), supaya tidak dikirim ke WebView tiap sinkron
  private static String lightSrc, light;
  private static String menuData() {
    String d = data;
    if (d == lightSrc && light != null) return light;
    String out = d;
    try {
      org.json.JSONObject o = new org.json.JSONObject(d);
      if (o.has("dpng")) { o.remove("dpng"); out = o.toString(); }
    } catch (Throwable t) {}
    lightSrc = d;
    light = out;
    return out;
  }

  private void apply(WebView v) {
    if (v == null) return;
    if (v == menu) v.evaluateJavascript("window.ovO='" + origin + "'", null);
    v.evaluateJavascript("window.ovApply&&ovApply(" + menuData() + ")", null);
    v.evaluateJavascript("window.ovTime&&ovTime(" + position + "," + duration + ")", null);
  }

  /** Perintah dari halaman melayang. */
  private class Bridge {
    @JavascriptInterface
    public void cmd(final String c) {
      main.post(new Runnable() {
        public void run() { MainActivity.command(c); }
      });
    }

    @JavascriptInterface
    public void close() {
      main.post(new Runnable() {
        public void run() { closeMenu(); }
      });
    }

    @JavascriptInterface
    public void open() {
      main.post(new Runnable() {
        public void run() {
          MainActivity.command("open");
          removeMenu();
          startActivity(openIntent());
        }
      });
    }

    // Kotak cari disentuh: jendela popup harus bisa fokus supaya keyboard muncul
    @JavascriptInterface
    public void type(final boolean on) {
      main.post(new Runnable() {
        public void run() { setTyping(on); }
      });
    }

    // Tombol power di popup: matikan musik dan keluar
    @JavascriptInterface
    public void power() {
      main.post(new Runnable() {
        public void run() {
          try { removeMenu(); } catch (Throwable t) {}
          try { MainActivity.shutdown(); } catch (Throwable t) {}
          // Cadangan: kalau jalur normal gagal (layar aplikasi sudah tertutup, dll.),
          // matikan layanan, notifikasi, dan proses secara langsung.
          main.postDelayed(new Runnable() {
            public void run() {
              try { stopForeground(true); } catch (Throwable t) {}
              try {
                android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) nm.cancelAll();
              } catch (Throwable t) {}
              try { stopSelf(); } catch (Throwable t) {}
              if (VolumeService.instance != null) return; // tombol volume masih hidup: proses jangan dibunuh
              try { android.os.Process.killProcess(android.os.Process.myPid()); } catch (Throwable t) {}
              System.exit(0);
            }
          }, 1200);
        }
      });
    }

    // Tombol ikon di samping ✕: buka aplikasi saja
    @JavascriptInterface
    public void app() {
      main.post(new Runnable() {
        public void run() {
          removeMenu();
          startActivity(openIntent());
        }
      });
    }

    // Tambah lagu dari menu melayang: langsung buka file manager, tanpa membuka aplikasi
    @JavascriptInterface
    public void add() {
      main.post(new Runnable() {
        public void run() {
          removeMenu();
          startActivity(new Intent(MusicService.this, PickActivity.class)
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        }
      });
    }

    @JavascriptInterface
    public void size(final int height) {
      main.post(new Runnable() {
        public void run() {
          if (menu == null || height <= 0) return;
          int h = (int) Math.ceil(height * getResources().getDisplayMetrics().density);
          if (!typing && lastH != h) {
            lastH = h;
            getSharedPreferences("music", MODE_PRIVATE).edit().putInt(heightKey(), h).apply();
          }
          wantH = h;
          if (typing) { retargetMenu(h); return; } // sedang mengetik: tetap di atas keyboard
          if (menuAnim != null) menuAnim.cancel();
          int ox = menuParams.x, oy = menuParams.y, oh = menuParams.height;
          place(h);
          // ukuran/posisi tidak berubah: jangan sentuh jendela (cegah kedip & patah-patah saat animasi)
          if (menuParams.x == ox && menuParams.y == oy && menuParams.height == oh) return;
          ((WindowManager) getSystemService(WINDOW_SERVICE)).updateViewLayout(menu, menuParams);
        }
      });
    }
  }

  // Tinggi popup terakhir disimpan per orientasi, supaya jendela langsung berukuran benar saat dibuka
  // lh_l2: tinggi landscape lama berasal dari layout dua kolom, jadi kunci diganti agar tidak dipakai lagi
  private String heightKey() {
    DisplayMetrics dm = realMetrics();
    return dm.widthPixels > dm.heightPixels ? "lh_l2" : "lh_p";
  }

  // Kurva halus (mirip animasi sistem): cepat di awal, mendarat lembut; dipakai semua animasi jendela
  private static final android.view.animation.Interpolator SMOOTH_IN = new android.view.animation.PathInterpolator(0.2f, 0.8f, 0.2f, 1f);
  private static final android.view.animation.Interpolator SMOOTH_OUT = new android.view.animation.PathInterpolator(0.4f, 0f, 1f, 1f);

  private long animMs(long ms) {
    float k = Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
    return (long) (ms * k); // ikut skala animasi HP (0 = mati)
  }

  // Tombol Kembali: saat popup terbuka (dan jendelanya fokus), Kembali menutup popup.
  // dispatchKeyEventPreIme dipanggil sebelum keyboard, jadi Kembali menutup popup meski keyboard sedang tampil.
  private class OvWebView extends WebView {
    OvWebView(Context c) { super(c); }

    // Mode lanskap: tanpa ini keyboard bisa tampil layar penuh (editor ekstrak) dan menutupi popup,
    // sehingga popup tidak bisa menempel di atas keyboard.
    @Override
    public android.view.inputmethod.InputConnection onCreateInputConnection(android.view.inputmethod.EditorInfo outAttrs) {
      android.view.inputmethod.InputConnection ic = super.onCreateInputConnection(outAttrs);
      if (outAttrs != null) outAttrs.imeOptions |= android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI
          | android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN;
      return ic;
    }

    @Override
    public boolean dispatchKeyEventPreIme(KeyEvent e) {
      if (e.getKeyCode() == KeyEvent.KEYCODE_BACK && this == menu) {
        if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) closeMenu();
        return true;
      }
      return super.dispatchKeyEventPreIme(e);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
      if (e.getKeyCode() == KeyEvent.KEYCODE_BACK && this == menu) {
        if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) closeMenu();
        return true;
      }
      return super.dispatchKeyEvent(e);
    }
  }

  // Tinggi jendela keyboard dari sistem (API tersembunyi, bisa gagal -> 0)
  private int imeWindowHeight() {
    try {
      InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
      java.lang.reflect.Method m = InputMethodManager.class.getMethod("getInputMethodWindowVisibleHeight");
      return (Integer) m.invoke(im);
    } catch (Throwable t) {
      return 0;
    }
  }

  private WebView page(final String mode) {
    final WebView v = new OvWebView(this);
    v.setBackgroundColor(0);
    v.setOverScrollMode(View.OVER_SCROLL_NEVER);
    // tanpa bayangan/outline dari sistem di sekitar jendela (kotak gelap di kaset & popup)
    if (Build.VERSION.SDK_INT >= 21) {
      v.setElevation(0f);
      // Jendela dipotong mengikuti bentuk isinya (kartu bulat / piringan bulat). Tema biasa: latar halaman solid;
      // tema glass: latar transparan mengikuti tema aplikasi (lihat ovDoc). Force-dark dimatikan di bawah agar tidak muncul kotak gelap.
      final float dpi = getResources().getDisplayMetrics().density;
      final boolean disc = "bubble".equals(mode);
      v.setOutlineProvider(new android.view.ViewOutlineProvider() {
        public void getOutline(View vw, android.graphics.Outline o) {
          if (disc) o.setOval(0, 0, vw.getWidth(), vw.getHeight());
          else o.setRoundRect(0, 0, vw.getWidth(), vw.getHeight(), 14 * dpi);
        }
      });
      v.setClipToOutline(true);
    }
    if (Build.VERSION.SDK_INT >= 26) v.setDefaultFocusHighlightEnabled(false); // lapisan gelap saat jendela fokus
    // Mode gelap paksa (MIUI/Android 10+) mewarnai latar WebView transparan jadi kotak hitam semi-transparan: matikan
    if (Build.VERSION.SDK_INT >= 29) {
      try { v.setForceDarkAllowed(false); } catch (Throwable t) {}
      try { v.getSettings().setForceDark(android.webkit.WebSettings.FORCE_DARK_OFF); } catch (Throwable t) {}
    }
    if (Build.VERSION.SDK_INT >= 33) {
      try { v.getSettings().setAlgorithmicDarkeningAllowed(false); } catch (Throwable t) {}
    }
    v.getSettings().setJavaScriptEnabled(true);
    try { v.getSettings().setTextZoom(100); } catch (Throwable t) {} // font sistem besar tidak merusak popup
    v.getSettings().setDomStorageEnabled(true);
    v.setVerticalScrollBarEnabled(false);
    v.setHorizontalScrollBarEnabled(false);
    v.setFocusable(true);
    v.setFocusableInTouchMode(true);
    // WebView popup tetap mendapat prioritas renderer saat aplikasi utama di background.
    if (Build.VERSION.SDK_INT >= 26) {
      try { v.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false); } catch (Throwable t) {}
    }
    v.addJavascriptInterface(new Bridge(), "Ov");
    v.setWebViewClient(new WebViewClient() {
      @Override
      public void onPageFinished(WebView view, String url) {
        view.evaluateJavascript("ovMode('" + mode + "')", null);
        apply(view);
        if (view == spare) spareLoaded = true;
      }
    });
    v.loadDataWithBaseURL("https://localhost/", doc, "text/html", "utf-8", null);
    return v;
  }

  private WindowManager.LayoutParams params(int w, int h, int extra) {
    WindowManager.LayoutParams lp = paramsBase(w, h, extra);
    applyHz(this, lp);
    try { // PRIVATE_FLAG_NO_MOVE_ANIMATION: sistem jangan menganimasikan sendiri saat jendela digeser
      java.lang.reflect.Field f = WindowManager.LayoutParams.class.getField("privateFlags");
      f.setInt(lp, f.getInt(lp) | 0x40);
    } catch (Throwable t) {}
    return lp;
  }

  // Refresh rate mengikuti pengaturan HP: baca peak_refresh_rate sistem (kalau ada),
  // kalau tidak ada pakai refresh rate layar yang sedang aktif. Lalu minta mode layar yang cocok.
  static void applyHz(android.content.Context c, WindowManager.LayoutParams lp) {
    if (Build.VERSION.SDK_INT < 23) return;
    try {
      android.view.Display d = ((WindowManager) c.getSystemService(android.content.Context.WINDOW_SERVICE)).getDefaultDisplay();
      float target = 0f;
      // 1) pilihan pengguna di pengaturan layar (Xiaomi: user_refresh_rate, Samsung: refresh_rate_mode 0 = standar 60Hz)
      try {
        String u = android.provider.Settings.Secure.getString(c.getContentResolver(), "user_refresh_rate");
        if (u != null) target = Float.parseFloat(u.trim());
      } catch (Throwable t) {}
      if (!(target > 0f)) {
        try {
          if (android.provider.Settings.Secure.getInt(c.getContentResolver(), "refresh_rate_mode", -1) == 0) target = 60f;
        } catch (Throwable t) {}
      }
      // 2) batas atas/bawah dari sistem (Android: peak_refresh_rate / min_refresh_rate)
      if (!(target > 0f)) {
        try {
          float peak = android.provider.Settings.System.getFloat(c.getContentResolver(), "peak_refresh_rate", 0f);
          float min = android.provider.Settings.System.getFloat(c.getContentResolver(), "min_refresh_rate", 0f);
          target = Math.max(peak, min);
        } catch (Throwable t) {}
      }
      // 3) tidak ada pengaturan: minta rate tertinggi layar; sistem sendiri yang membatasi sesuai pilihan pengguna
      if (target <= 0f || Float.isInfinite(target) || Float.isNaN(target)) target = 1000f;
      if (force60) target = 60f; // uji performa
      android.view.Display.Mode cur = d.getMode();
      android.view.Display.Mode best = null;
      for (android.view.Display.Mode m : d.getSupportedModes()) {
        if (m.getPhysicalWidth() != cur.getPhysicalWidth() || m.getPhysicalHeight() != cur.getPhysicalHeight()) continue;
        if (best == null || Math.abs(m.getRefreshRate() - target) < Math.abs(best.getRefreshRate() - target)) best = m;
      }
      if (best != null) {
        lp.preferredDisplayModeId = best.getModeId();
        lp.preferredRefreshRate = best.getRefreshRate();
        // Android 11+: kunci rentang supaya sistem tidak menurunkan ke 60Hz saat layar penuh konten (daftar pemain)
        if (Build.VERSION.SDK_INT >= 30) {
          try {
            java.lang.reflect.Field fa = WindowManager.LayoutParams.class.getField("preferredMinDisplayRefreshRate");
            java.lang.reflect.Field fb = WindowManager.LayoutParams.class.getField("preferredMaxDisplayRefreshRate");
            fa.setFloat(lp, best.getRefreshRate());
            fb.setFloat(lp, best.getRefreshRate());
          } catch (Throwable t) {}
        }
        hzBest = best.getRefreshRate();
      }
    } catch (Throwable t) {}
  }

  // Pengguna bisa mengganti 60/90/120Hz saat popup sudah tampil: pasang ulang petunjuk rate ke jendela yang ada
  private android.hardware.display.DisplayManager.DisplayListener hzListener;

  private void watchHz() {
    if (Build.VERSION.SDK_INT < 23 || hzListener != null) return;
    try {
      hzListener = new android.hardware.display.DisplayManager.DisplayListener() {
        public void onDisplayAdded(int id) {}
        public void onDisplayRemoved(int id) {}
        public void onDisplayChanged(int id) { refreshHz(); }
      };
      ((android.hardware.display.DisplayManager) getSystemService(DISPLAY_SERVICE)).registerDisplayListener(hzListener, main);
    } catch (Throwable t) { hzListener = null; }
  }

  private void unwatchHz() {
    if (hzListener == null) return;
    try { ((android.hardware.display.DisplayManager) getSystemService(DISPLAY_SERVICE)).unregisterDisplayListener(hzListener); } catch (Throwable t) {}
    hzListener = null;
  }

  private void refreshHz() {
    refreshHz(bubble, bubbleParams);
    refreshHz(menu, menuParams);
  }

  private void refreshHz(View v, WindowManager.LayoutParams lp) {
    if (v == null || lp == null || !v.isAttachedToWindow()) return;
    float r = lp.preferredRefreshRate;
    int m = lp.preferredDisplayModeId;
    applyHz(this, lp);
    if (r == lp.preferredRefreshRate && m == lp.preferredDisplayModeId) return;
    try { ((WindowManager) getSystemService(WINDOW_SERVICE)).updateViewLayout(v, lp); } catch (Exception e) {}
    pinViewHz(v);
  }

  static volatile float hzBest = 0f;
  static volatile boolean force60 = false;

  // WebView menggambar lewat surface sendiri; tanpa petunjuk, Android menilai daftar statis = 60Hz.
  // Android 15+: minta rate eksplisit di View. Di bawahnya: petunjuk lewat window (applyHz) sudah cukup.
  static void pinViewHz(android.view.View v) {
    if (v instanceof OvWebView || v instanceof CassetteView) voteSurface((android.view.ViewGroup) v);
    if (v == null || hzBest <= 0f || Build.VERSION.SDK_INT < 35) return;
    try {
      java.lang.reflect.Method m = android.view.View.class.getMethod("setRequestedFrameRate", float.class);
      m.invoke(v, hzBest);
    } catch (Throwable t) {}
  }

  // Jendela melayang (TYPE_APPLICATION_OVERLAY) sering diabaikan saat sistem memilih refresh rate, jadi animasi popup/piringan
  // jatuh ke 60Hz walau sistem 90/120Hz. Solusi (Android 11+): SurfaceView 1x1 transparan di dalam jendela yang memberi suara
  // frame rate (Surface.setFrameRate) sebesar rate pilihan sistem (hzBest, dari applyHz). Sistem menggabungkan suara layer anak
  // ke jendelanya, jadi seluruh jendela mengikuti refresh rate sistem.
  private static final String HZ_TAG = "hzvote";
  private static volatile android.view.Surface hzSurface;

  static void voteSurface(final android.view.ViewGroup g) {
    if (g == null || Build.VERSION.SDK_INT < 30 || hzBest <= 0f) return;
    try {
      android.view.SurfaceView sv = (android.view.SurfaceView) g.findViewWithTag(HZ_TAG);
      if (sv == null) {
        sv = new android.view.SurfaceView(g.getContext());
        sv.setTag(HZ_TAG);
        sv.setFocusable(false);
        sv.setClickable(false);
        sv.getHolder().setFormat(PixelFormat.TRANSPARENT);
        final android.view.SurfaceView fsv = sv;
        sv.getHolder().addCallback(new android.view.SurfaceHolder.Callback() {
          public void surfaceCreated(android.view.SurfaceHolder h) { castVote(h.getSurface()); }
          public void surfaceChanged(android.view.SurfaceHolder h, int f, int w, int hh) { castVote(h.getSurface()); }
          public void surfaceDestroyed(android.view.SurfaceHolder h) {}
        });
        g.addView(sv, new android.widget.AbsoluteLayout.LayoutParams(1, 1, 0, 0));
      } else {
        castVote(sv.getHolder().getSurface());
      }
    } catch (Throwable t) {}
  }

  private static void castVote(android.view.Surface sf) {
    if (sf == null || !sf.isValid() || hzBest <= 0f || Build.VERSION.SDK_INT < 30) return;
    try {
      sf.setFrameRate(hzBest, android.view.Surface.FRAME_RATE_COMPATIBILITY_DEFAULT);
    } catch (Throwable t) {}
  }

  private WindowManager.LayoutParams paramsBase(int w, int h, int extra) {
    WindowManager.LayoutParams lp = new WindowManager.LayoutParams(w, h,
        Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            : WindowManager.LayoutParams.TYPE_PHONE,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | extra,
        PixelFormat.TRANSLUCENT);
    // jendela melayang tidak boleh menggelapkan / mengaburkan apa pun di belakangnya
    lp.flags &= ~WindowManager.LayoutParams.FLAG_DIM_BEHIND;
    lp.dimAmount = 0f;
    return lp;
  }

  // Ukuran layar saat ini (ikut berubah saat diputar landscape/portrait)
  private DisplayMetrics realMetrics() {
    DisplayMetrics dm = new DisplayMetrics();
    try {
      ((WindowManager) getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(dm);
    } catch (Exception e) {
      return getResources().getDisplayMetrics();
    }
    return dm;
  }

  // Layar diputar: pasang ulang piringan supaya posisinya masuk ke layar yang baru
  @Override
  public void onConfigurationChanged(android.content.res.Configuration c) {
    super.onConfigurationChanged(c);
    removeMenuNow();
    dropSpare(); // lebar popup berbeda antara portrait & landscape
    lastH = 0;
    if (bubble != null) {
      removeBubble();
      main.postDelayed(new Runnable() {
        public void run() { refresh(); }
      }, 300);
    }
  }

  private void setTyping(boolean on) {
    if (menu == null || typing == on) return;
    typing = on;
    final WebView v = menu;
    final InputMethodManager im = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
    if (on) {
      baseY = menuParams.y;
      baseH = menuParams.height;
      // keyboard tidak boleh menggeser jendela popup
      menuParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING;
      menuParams.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
    } else {
      im.hideSoftInputFromWindow(v.getWindowToken(), 0);
      // jendela tetap fokus supaya tombol Kembali masih menutup popup
    }
    try { ((WindowManager) getSystemService(WINDOW_SERVICE)).updateViewLayout(v, menuParams); } catch (Exception e) {}
    if (on) {
      retargetMenu(menuParams.height);
    } else {
      probing = false;
      v.setAlpha(1f);
      imeH = 0;
      imeTop = 0;
      imeShown = false;
      kbFloating = false;
      animateMenu(baseY, baseH);
    }
    if (on) main.postDelayed(new Runnable() {
      public void run() {
        if (menu != v || !typing) return;
        v.requestFocus();
        v.requestApplyInsets();
        v.evaluateJavascript("var f=document.getElementById('muFind');f&&f.focus()", null);
        im.showSoftInput(v, 0);
      }
    }, 200);
    if (on) main.postDelayed(new Runnable() {
      public void run() { probeIme(false); }
    }, 420);
    // Pemeriksaan kedua (keyboard lambat muncul): kalau batas keyboard masih belum diketahui, ukur ulang.
    // Bila tetap tidak ada keyboard di dasar layar, berarti keyboard melayang: popup kembali ke tempat semula.
    if (on) main.postDelayed(new Runnable() {
      public void run() {
        if (menu != v || !typing || imeTop > 0 || kbFloating || probing) return;
        if (imeWindowHeight() > (int) (80 * getResources().getDisplayMetrics().density)) return;
        probeIme(true);
      }
    }, 900);
  }

  // Posisi menu sama seperti di editor: menempel di atas atau di bawah tombol
  private void place(int wanted) {
    DisplayMetrics dm = realMetrics();
    int gap = (int) (8 * dm.density), edge = (int) (12 * dm.density);
    int top = bubbleParams.y, size = bubbleParams.height;
    boolean above = top + size / 2 > dm.heightPixels / 2;
    if (!dragging) dragLock = false;
    else {
      if (!dragLock) { dragLock = true; dragAbove = above; }
      above = dragAbove;
    }
    int room = above ? top - gap - edge : dm.heightPixels - top - size - gap - edge;
    if (side) {
      // Tidak muat di atas/bawah piringan: pakai hampir seluruh tinggi layar, di samping piringan
      boolean left = bubbleParams.x + size / 2 < dm.widthPixels / 2;
      int fullRoom = dm.heightPixels - 2 * edge;
      menuParams.height = Math.min(wanted, fullRoom);
      int wantX = left ? bubbleParams.x + size + gap : bubbleParams.x - gap - menuParams.width;
      menuParams.x = Math.max(edge, Math.min(dm.widthPixels - menuParams.width - edge, wantX));
      menuParams.y = Math.max(edge, Math.min(dm.heightPixels - edge - menuParams.height, top + size / 2 - menuParams.height / 2));
    } else {
      // saat digeser, tinggi dikunci: mengubah ukuran WebView tiap frame itulah yang membuat gerakan patah-patah
      menuParams.height = dragging && menuParams.height > 0 ? menuParams.height
          : Math.min(wanted, Math.max((int) (200 * dm.density), room));
      menuParams.x = Math.max(edge, Math.min(dm.widthPixels - menuParams.width - edge, bubbleParams.x));
      menuParams.y = above ? Math.max(0, top - gap - menuParams.height) : top + size + gap;
      if (dragging) menuParams.y = Math.max(0, Math.min(dm.heightPixels - menuParams.height, menuParams.y));
    }
    // Mengetik: popup selalu menempel tepat di atas keyboard (mode atas/bawah maupun samping).
    if (typing && !kbFloating) {
      boolean land = dm.widthPixels > dm.heightPixels;
      int tgap = (int) (6 * dm.density);
      int tedge = land ? (int) (6 * dm.density) : edge;               // lanskap: layar pendek, margin atas dikecilkan
      int minH = (int) ((land ? 72 : 120) * dm.density);
      int keyboardTop = keyboardTop(dm);
      int avail = Math.max(minH, keyboardTop - tgap - tedge);
      menuParams.height = Math.min(wanted, avail);
      menuParams.y = Math.max(tedge, keyboardTop - tgap - menuParams.height);
      if (land) { // lanskap: popup tetap di samping piringan tapi tidak boleh keluar layar
        menuParams.x = Math.max(edge, Math.min(dm.widthPixels - menuParams.width - edge, menuParams.x));
      }
    }
  }

  // Batas atas keyboard: pakai tinggi asli dari sistem; kalau belum ada, perkiraan menurut orientasi
  private int keyboardTop(DisplayMetrics dm) {
    if (imeTop > 0 && imeTop < dm.heightPixels) return imeTop;
    int w = imeWindowHeight();
    if (w > (int) (80 * dm.density) && w < dm.heightPixels) return dm.heightPixels - w;
    int sv = savedKb(dm);
    if (sv > 0) return sv;
    return (int) (dm.heightPixels * (dm.widthPixels > dm.heightPixels ? 0.50f : 0.62f));
  }

  // Batas atas keyboard yang pernah terukur (per orientasi): popup langsung pas di atas keyboard sejak ketukan pertama
  private String kbKey(DisplayMetrics dm) {
    return dm.widthPixels > dm.heightPixels ? "kb_l" : "kb_p";
  }

  private int savedKb(DisplayMetrics dm) {
    int v = getSharedPreferences("music", MODE_PRIVATE).getInt(kbKey(dm), 0);
    return v > (int) (48 * dm.density) && v < dm.heightPixels ? v : 0;
  }

  private void saveKb(DisplayMetrics dm, int top) {
    getSharedPreferences("music", MODE_PRIVATE).edit().putInt(kbKey(dm), top).apply();
  }

  // Ukur tinggi keyboard dengan pasti: jendela popup (yang sedang jadi target keyboard) sesaat diturunkan ke dasar layar
  // dalam keadaan transparan, sehingga sistem melaporkan tinggi keyboard seluruhnya. Lalu popup kembali dan meluncur ke atas keyboard.
  private void probeIme(final boolean last) {
    if (menu == null || !typing || imeTop > 0 || kbFloating || probing) return;
    final WebView v = menu;
    final DisplayMetrics dm = realMetrics();
    int w = imeWindowHeight();
    if (w > (int) (80 * dm.density) && w < dm.heightPixels) {
      imeTop = dm.heightPixels - w;
      saveKb(dm, imeTop);
      retargetMenu(wantH > 0 ? wantH : menuParams.height);
      return;
    }
    // Selalu diukur (juga bila ukuran keyboard pernah disimpan): hanya dengan cara ini keyboard melayang bisa dikenali.
    // Ukuran yang disimpan tetap dipakai untuk posisi awal, jadi popup biasanya tidak bergeser lagi.
    probing = true;
    if (menuAnim != null) menuAnim.cancel();
    final WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    final int oy = menuParams.y;
    v.setAlpha(0f);
    menuParams.y = Math.max(0, dm.heightPixels - menuParams.height);
    try { wm.updateViewLayout(v, menuParams); } catch (Exception e) {}
    v.requestApplyInsets();
    main.postDelayed(new Runnable() {
      public void run() {
        probing = false;
        if (menu != v) return;
        menuParams.y = oy;
        try { wm.updateViewLayout(v, menuParams); } catch (Exception e) {}
        v.setAlpha(1f);
        if (!typing) return;
        if (imeTop > 0) { retargetMenu(wantH > 0 ? wantH : menuParams.height); return; }
        // Popup di dasar layar tapi sistem tidak melaporkan keyboard yang menimpa: keyboard melayang
        // (keyboard tampil tapi tidak memakai ruang bawah layar). Popup tidak perlu dipindah/dipotong.
        if (imeShown || last) {
          kbFloating = true;
          retargetMenu(wantH > 0 ? wantH : menuParams.height);
        }
      }
    }, 170);
  }

  // Sistem hanya melaporkan bagian keyboard yang MENIMPA jendela popup (bukan tinggi keyboard seluruhnya).
  // Batas atas keyboard = batas bawah popup - bagian yang menimpa. Kalau popup sudah di atas keyboard, nilainya 0.
  private void watchIme(final WebView v) {
    v.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
      public android.view.WindowInsets onApplyWindowInsets(View view, android.view.WindowInsets in) {
        int h = 0;
        boolean vis = false;
        try {
          if (Build.VERSION.SDK_INT >= 30) {
            vis = in.isVisible(android.view.WindowInsets.Type.ime());
            if (vis) h = in.getInsets(android.view.WindowInsets.Type.ime()).bottom;
          } else {
            h = in.getSystemWindowInsetBottom();
            vis = h > 0;
          }
        } catch (Throwable t) {}
        if (view == menu && typing) {
          float d = getResources().getDisplayMetrics().density;
          if (vis) imeShown = true;
          imeH = h;
          if (h > (int) (24 * d)) {
            DisplayMetrics dm = realMetrics();
            int top = menuParams.y + menuParams.height - h;
            // hanya turun-naik bila keyboard memang lebih tinggi dari perkiraan (cegah goyang)
            if (top > (int) (48 * d) && top < dm.heightPixels && (imeTop == 0 || top < imeTop - 4)) {
              imeTop = top;
              saveKb(dm, top);
              kbFloating = false;
              if (!probing) retargetMenu(wantH > 0 ? wantH : menuParams.height);
            }
          }
        }
        return view.onApplyWindowInsets(in);
      }
    });
  }

  // Hitung posisi baru lalu geser popup ke sana dengan animasi
  private void retargetMenu(int wanted) {
    if (menu == null) return;
    int fy = menuParams.y, fh = menuParams.height;
    place(wanted);
    int ty = menuParams.y, th = menuParams.height;
    menuParams.y = fy;
    menuParams.height = fh;
    animateMenu(ty, th);
  }

  private void animateMenu(final int toY, final int toH) {
    if (menuAnim != null) menuAnim.cancel();
    final int fromY = menuParams.y, fromH = menuParams.height;
    final WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    final WebView v = menu;
    if (v == null || (fromY == toY && fromH == toH)) return;
    long ms = animMs(220);
    if (ms <= 0) {
      menuParams.y = toY;
      menuParams.height = toH;
      try { wm.updateViewLayout(v, menuParams); } catch (Exception e) {}
      return;
    }
    menuAnim = ValueAnimator.ofFloat(0f, 1f);
    menuAnim.setDuration(ms);
    menuAnim.setInterpolator(SMOOTH_IN);
    menuAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
      public void onAnimationUpdate(ValueAnimator a) {
        if (menu != v) { a.cancel(); return; }
        float f = (Float) a.getAnimatedValue();
        menuParams.y = fromY + (int) ((toY - fromY) * f);
        menuParams.height = fromH + (int) ((toH - fromH) * f);
        try { wm.updateViewLayout(v, menuParams); } catch (Exception e) {}
      }
    });
    refreshHz();  // rate layar sesuai pengaturan HP saat popup bergeser
    menuAnim.start();
  }

  private int menuWidth() {
    float dp = getResources().getDisplayMetrics().density;
    DisplayMetrics dm = realMetrics();
    // Sama dengan popup utama di aplikasi (#muPanel: min(320px, 100vw - 24px)), portrait maupun landscape.
    // Lebar < 480 membuat CSS dua kolom landscape di popup tidak aktif, jadi tampilannya satu kolom seperti popup utama.
    return Math.min((int) (320 * dp), dm.widthPixels - (int) (24 * dp));
  }

  // Muat halaman popup lebih dulu (belum ditampilkan), jadi saat kaset diketuk tidak perlu memuat lagi
  private void prepareMenuWeb() {
    if (spare != null && doc.equals(spareDoc)) return;
    if (menu != null) return;
    dropSpare();
    spareDoc = doc;
    spareLoaded = false;
    spare = page("menu");
    int w = menuWidth(), h = (int) (480 * getResources().getDisplayMetrics().density);
    spare.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
    spare.layout(0, 0, w, h);
  }

  // Lepas jendela popup tanpa membuang halamannya
  private void detach(WebView v) {
    if (v.getParent() == null) return;
    try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeViewImmediate(v); } catch (Exception e) {}
  }

  private void dropSpare() {
    if (spare == null) return;
    detach(spare);
    spare.destroy();
    spare = null;
  }

  // Kalau ruang atas/bawah piringan kurang dari 480dp dan ada tempat di samping, taruh di samping
  private void pickSide(int width) {
    float dp = getResources().getDisplayMetrics().density;
    DisplayMetrics dm = realMetrics();
    int gap = (int) (8 * dp), edge = (int) (12 * dp), top = bubbleParams.y, size = bubbleParams.height;
    boolean above = top + size / 2 > dm.heightPixels / 2;
    int room = above ? top - gap - edge : dm.heightPixels - top - size - gap - edge;
    boolean left = bubbleParams.x + size / 2 < dm.widthPixels / 2;
    int sideRoom = left ? dm.widthPixels - (bubbleParams.x + size + gap) - edge : bubbleParams.x - gap - edge;
    // landscape: layar pendek, pakai seluruh tinggi di samping piringan
    side = dm.widthPixels > dm.heightPixels || (room < (int) (480 * dp) && sideRoom >= width);
  }

  // Popup terbuka ikut bergerak bersama piringan, seperti di dalam aplikasi
  private void followBubble() {
    nPlace(); if (menu == null || dragging) return; // popup tersembunyi saat digeser: jendelanya tidak ikut dipindah tiap frame
    final boolean hidden = menu.getAlpha() < 1f;
    if (hidden) { // geseran selesai: taruh popup di tempat barunya, lalu munculkan lagi
      final WebView fv = menu;
      fv.post(new Runnable() {
        public void run() { if (menu == fv) { fv.animate().cancel(); fv.animate().alpha(1f).setDuration(140).start(); } }
      });
    }
    if (typing) return;
    if (menuAnim != null) menuAnim.cancel();
    if (!dragging) pickSide(menuParams.width); // saat digeser, sisi popup dikunci (tidak melompat)
    final boolean wasLocked = dragLock;
    final int ox = menuParams.x, oy = menuParams.y, oh = menuParams.height;
    place(lastH > 0 ? lastH : (int) (480 * getResources().getDisplayMetrics().density));
    if (menuParams.x == ox && menuParams.y == oy && menuParams.height == oh) return; // tidak ada perubahan: jangan sentuh jendela
    final WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    // Geseran selesai dan sisi popup berubah: meluncur ke tempat barunya, tidak melompat
    if (wasLocked && !hidden && !dragging && menuParams.height == oh && menu != null && menu.isAttachedToWindow()) {
      final WebView mv = menu;
      final int nx = menuParams.x, ny = menuParams.y;
      menuParams.x = ox;
      menuParams.y = oy;
      menuAnim = ValueAnimator.ofFloat(0f, 1f);
      menuAnim.setDuration(animMs(220));
      menuAnim.setInterpolator(SMOOTH_IN);
      menuAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
        public void onAnimationUpdate(ValueAnimator a) {
          if (menu != mv || !mv.isAttachedToWindow()) return;
          float f = (Float) a.getAnimatedValue();
          menuParams.x = ox + (int) ((nx - ox) * f);
          menuParams.y = oy + (int) ((ny - oy) * f);
          try { wm.updateViewLayout(mv, menuParams); } catch (Exception e) {}
        }
      });
      menuAnim.start();
      return;
    }
    try { wm.updateViewLayout(menu, menuParams); } catch (Exception e) {}
  }

  // Sentuhan di piringan bukan "ketuk di luar": popup jangan ditutup
  private boolean onBubble(MotionEvent e) {
    if (bubble == null) return false;
    int[] at = new int[2];
    bubble.getLocationOnScreen(at);
    float x = e.getRawX(), y = e.getRawY();
    return x >= at[0] && x < at[0] + bubble.getWidth() && y >= at[1] && y < at[1] + bubble.getHeight();
  }

  private void showMenuWeb() {
    if (menu != null) {
      closeMenu();
      return;
    }
    typing = false;
    imeH = 0;
    imeTop = 0;
    imeShown = false;
    kbFloating = false;
    float dp = getResources().getDisplayMetrics().density;
    int width = menuWidth();
    menuParams = params(width, (int) (440 * dp), 0);
    menuParams.gravity = Gravity.TOP | Gravity.LEFT;
    // Jendela popup fokus & modal: sentuhan di luar ditangkap popup, TIDAK diteruskan ke aplikasi di bawah
    menuParams.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
    menuParams.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING;
    pickSide(width);
    if (lastH <= 0) lastH = getSharedPreferences("music", MODE_PRIVATE).getInt(heightKey(), 0);
    place(lastH > 0 ? lastH : (int) (480 * dp));
    prepareMenu();
    final WebView v = spare;
    detach(v); // diketuk lagi saat animasi tutup belum selesai
    final boolean loaded = spareLoaded;
    v.animate().cancel();
    v.setAlpha(0f); // dimunculkan oleh animateIn
    // Ketuk di luar menu = tutup. Sentuhan pada piringan diteruskan supaya tetap bisa digeser/ditahan
    v.setOnTouchListener(new View.OnTouchListener() {
      private boolean outside, toBubble;
      public boolean onTouch(View view, MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
          outside = e.getX() < 0 || e.getY() < 0 || e.getX() >= view.getWidth() || e.getY() >= view.getHeight();
          toBubble = outside && onBubble(e);
        }
        if (!outside) return false;
        if (toBubble) {
          if (bubble != null) bubble.dispatchTouchEvent(e);
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
          closedOutside = SystemClock.uptimeMillis();
          closeMenu();
        }
        return true;
      }
    });
    try {
      watchIme(v);
      ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(v, menuParams);
      menu = v;
      v.requestFocus();
      pinViewHz(v);
      main.postDelayed(new Runnable() { public void run() { if (menu == v) refreshHz(); } }, 150);
      main.postDelayed(new Runnable() { public void run() { if (menu == v) refreshHz(); } }, 600);
      boolean left = bubbleParams.x + bubbleParams.width / 2 < realMetrics().widthPixels / 2;
      int pct = (bubbleParams.y + bubbleParams.height / 2 - menuParams.y) * 100 / Math.max(1, menuParams.height);
      origin = (left ? "0% " : "100% ") + Math.max(0, Math.min(100, pct)) + "%";
      v.evaluateJavascript("window.ovO='" + origin + "'", null);
      if (loaded) {
        apply(v);
        v.evaluateJavascript("window.ovShow&&ovShow()", null);
      }
      // mulai animasi setelah isi siap digambar (cadangan 250 ms)
      final boolean[] started = {false};
      final Runnable in = new Runnable() {
        public void run() {
          if (started[0] || menu != v) return;
          started[0] = true;
          animateIn(v);
        }
      };
      if (loaded && Build.VERSION.SDK_INT >= 23) v.postVisualStateCallback(0, new WebView.VisualStateCallback() {
        public void onComplete(long id) { v.postOnAnimation(in); }
      });
      main.postDelayed(in, 250);
    } catch (Exception e) {
      dropSpare();
    }
  }

  // Animasi native (RenderThread): mengikuti refresh rate layar, seluruh jendela memudar bersama
  private void pivot(View v) {
    boolean left = origin.startsWith("0%");
    int pct = 50;
    try { pct = Integer.parseInt(origin.substring(origin.indexOf(' ') + 1).replace("%", "")); } catch (Exception e) {}
    v.setPivotX(left ? 0 : menuParams.width);
    v.setPivotY(menuParams.height * pct / 100f);
  }

  private void animateIn(final View v) {
    pivot(v);
    v.setScaleX(.9f);
    v.setScaleY(.9f);
    refreshHz();      // rate layar sesuai pengaturan HP tepat saat animasi mulai
    pinViewHz(v);
    // tunggu 2 frame supaya pekerjaan awal (layout/gambar pertama) tidak memakan frame animasi
    v.postOnAnimation(new Runnable() {
      public void run() {
        v.postOnAnimation(new Runnable() {
          public void run() {
            v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(animMs(260))
                .setInterpolator(SMOOTH_IN).start();
          }
        });
      }
    });
  }

  // Tutup menu dengan animasi; jendela dibuang setelah animasi selesai
  private void closeMenuWeb() {
    if (menu == null) return;
    final WebView v = menu;
    if (menuAnim != null) menuAnim.cancel();
    menu = null;
    if (typing) { // tutup saat mengetik: keyboard ikut ditutup
      try { ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(v.getWindowToken(), 0); } catch (Exception e) {}
      typing = false;
      imeH = 0;
      imeTop = 0;
      imeShown = false;
      kbFloating = false;
    }
    final WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    menuParams.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE; // fokus langsung kembali ke aplikasi
    try { wm.updateViewLayout(v, menuParams); } catch (Exception e) {}
    pivot(v);
    final Runnable end = new Runnable() {
      public void run() { if (menu != v) detach(v); }
    };
    pinViewHz(v);
    v.animate().alpha(0f).scaleX(.9f).scaleY(.9f).setDuration(animMs(200))
        .setInterpolator(SMOOTH_OUT).withEndAction(end).start();
    main.postDelayed(end, animMs(200) + 100); // cadangan
  }

  // Menutup popup SELALU dengan animasi (buka aplikasi, tambah lagu, power, dll.)
  private void removeMenuWeb() {
    if (menu == null) return;
    closeMenu();
  }

  // Tanpa animasi: hanya untuk layar diputar / service dimatikan
  private void removeMenuNow() {
    removeMenu();
    if (menu == null) return;
    WebView v = menu;
    if (menuAnim != null) menuAnim.cancel();
    menu = null;
    detach(v);
  }

  private float peekPref() {
    int def = getSharedPreferences("music", MODE_PRIVATE).getInt("pk", 12);
    int v = def;
    try { v = new org.json.JSONObject(data).optInt("pk", def); } catch (Throwable t) {}
    v = Math.max(0, Math.min(50, v));
    if (v != def) getSharedPreferences("music", MODE_PRIVATE).edit().putInt("pk", v).apply();
    return v / 100f;
  }

  // ===== Popup musik NATIVE (tanpa WebView / JavaScript) =====
  private android.widget.LinearLayout nmenu;
  private android.widget.TextView nCount, nTitle, nCur, nDur, nPlay, nMode, nSleep;
  private android.widget.SeekBar nSeek, nVol;
  private android.widget.ArrayAdapter<String> nList;
  private final java.util.ArrayList<String[]> nAll = new java.util.ArrayList<String[]>(), nShown = new java.util.ArrayList<String[]>();
  private String nQuery = "", nKey = "";
  private boolean nSeeking;

  private int ndp(float v) { return (int) (v * getResources().getDisplayMetrics().density); }

  private android.widget.TextView nBtn(android.widget.LinearLayout row, String text, final Runnable r) {
    android.widget.TextView b = new android.widget.TextView(this);
    b.setText(text);
    b.setTextColor(0xFFFFFFFF);
    b.setTextSize(15);
    b.setGravity(Gravity.CENTER);
    b.setPadding(ndp(4), ndp(10), ndp(4), ndp(10));
    b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
    row.addView(b, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
    return b;
  }

  private Runnable nCmd(final String c) {
    return new Runnable() { public void run() { MainActivity.command(c); } };
  }

  private android.widget.LinearLayout nRow() {
    android.widget.LinearLayout r = new android.widget.LinearLayout(this);
    r.setGravity(Gravity.CENTER_VERTICAL);
    nmenu.addView(r, new android.widget.LinearLayout.LayoutParams(-1, -2));
    return r;
  }

  private android.widget.TextView nText(int color) {
    android.widget.TextView t = new android.widget.TextView(this);
    t.setTextColor(color);
    t.setSingleLine(true);
    return t;
  }

  private void showMenu() {
    if (nmenu != null) return;
    nmenu = new android.widget.LinearLayout(this) {
      @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
          if (e.getAction() == KeyEvent.ACTION_UP) closeMenu();
          return true;
        }
        return super.dispatchKeyEvent(e);
      }
      @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getAction() == MotionEvent.ACTION_OUTSIDE) { closedOutside = SystemClock.uptimeMillis(); closeMenu(); return true; }
        return super.onTouchEvent(e);
      }
    };
    nmenu.setOrientation(android.widget.LinearLayout.VERTICAL);
    nmenu.setPadding(ndp(14), ndp(10), ndp(14), ndp(10));
    android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
    bg.setColor(0xEE141A2A);
    bg.setCornerRadius(ndp(20));
    nmenu.setBackground(bg);

    android.widget.LinearLayout top = nRow();
    nBtn(top, "\u23FB", new Runnable() { public void run() { nAsk(en ? "Stop the music and exit? Unsaved changes will be lost." : "Matikan musik lalu keluar? Perubahan yang belum disimpan akan hilang.", new Runnable() { public void run() { new Bridge().power(); } }); } });
    android.widget.TextView head = nText(0xFFFFFFFF);
    head.setText("KeeyX EditoR");
    head.setTypeface(null, android.graphics.Typeface.BOLD);
    head.setGravity(Gravity.CENTER);
    top.addView(head, new android.widget.LinearLayout.LayoutParams(0, -2, 4f));
    nBtn(top, "\u2197", new Runnable() { public void run() { new Bridge().app(); } });
    nBtn(top, "\u2715", new Runnable() { public void run() { closeMenu(); } });
    nTitle = nText(0xFFCCD4E6);
    nTitle.setGravity(Gravity.CENTER);
    nRow().addView(nTitle, new android.widget.LinearLayout.LayoutParams(-1, -2));

    android.widget.LinearLayout sk = nRow();
    nCur = nText(0xFFAAB4C8);
    nDur = nText(0xFFAAB4C8);
    nSeek = new android.widget.SeekBar(this);
    sk.addView(nCur);
    sk.addView(nSeek, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
    sk.addView(nDur);
    nSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
      public void onProgressChanged(android.widget.SeekBar b, int v, boolean user) { if (user) nCur.setText(nClock(v)); }
      public void onStartTrackingTouch(android.widget.SeekBar b) { nSeeking = true; }
      public void onStopTrackingTouch(android.widget.SeekBar b) { nSeeking = false; MainActivity.command("seek:" + b.getProgress()); }
    });

    android.widget.LinearLayout ctl = nRow();
    nBtn(ctl, "\u23EE", nCmd("muPrev"));
    nPlay = nBtn(ctl, "\u25B6", nCmd("muToggle"));
    nBtn(ctl, "\u23ED", nCmd("muNext"));
    nBtn(ctl, "\u23F9", nCmd("muStop"));
    nMode = nBtn(ctl, "\u21C4", nCmd("muMode"));

    nVol = new android.widget.SeekBar(this);
    nVol.setMax(100);
    android.widget.LinearLayout vr = nRow();
    nBtn(vr, "\uD83D\uDD0A", nCmd("muMute"));
    vr.addView(nVol, new android.widget.LinearLayout.LayoutParams(0, -2, 6f));
    nCount = nText(0xFFAAB4C8);
    nRow().addView(nCount);
    nVol.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
      public void onProgressChanged(android.widget.SeekBar b, int v, boolean user) { if (user) MainActivity.command("vol:" + Math.max(1, v)); }
      public void onStartTrackingTouch(android.widget.SeekBar b) {}
      public void onStopTrackingTouch(android.widget.SeekBar b) {}
    });

    final android.widget.EditText find = new android.widget.EditText(this);
    find.setHint(en ? "Search songs" : "Cari lagu");
    find.setSingleLine(true);
    find.setTextColor(0xFFFFFFFF);
    find.setHintTextColor(0x88FFFFFF);
    find.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI | android.view.inputmethod.EditorInfo.IME_FLAG_NO_FULLSCREEN);
    android.widget.LinearLayout fr = nRow();
    fr.addView(find, new android.widget.LinearLayout.LayoutParams(0, -2, 3f));
    nSleep = nBtn(fr, "Timer", nCmd("muSleep"));
    find.setOnFocusChangeListener(new View.OnFocusChangeListener() { public void onFocusChange(View v, boolean f) { nTyping = f; nPlace(); } });
    find.addTextChangedListener(new android.text.TextWatcher() {
      public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
      public void onTextChanged(CharSequence c, int a, int b, int d) { nQuery = c.toString().trim().toLowerCase(); nFilter(); }
      public void afterTextChanged(android.text.Editable e) {}
    });

    nList = new android.widget.ArrayAdapter<String>(this, 0) {
      @Override public View getView(final int pos, View old, android.view.ViewGroup parent) {
        android.widget.LinearLayout row = new android.widget.LinearLayout(MusicService.this);
        android.widget.TextView t = nText("1".equals(nShown.get(pos)[2]) ? nAccent : 0xFFFFFFFF);
        t.setText((pos + 1) + ".  " + getItem(pos));
        t.setPadding(0, ndp(10), 0, ndp(10));
        row.addView(t, new android.widget.LinearLayout.LayoutParams(0, -2, 1f));
        android.widget.TextView x = nText(0xFFFF8A8A);
        x.setText("\u2715");
        x.setPadding(ndp(12), ndp(10), ndp(6), ndp(10));
        x.setFocusable(false);
        row.addView(x);
        final String id = nShown.get(pos)[0];
        x.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
          nAsk((en ? "Remove from playlist: " : "Hapus dari playlist: ") + getItem(pos) + "?", new Runnable() { public void run() { MainActivity.command("del:" + id); } });
        } });
        row.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { MainActivity.command("song:" + id); } });
        return row;
      }
    };
    android.widget.ListView list = new android.widget.ListView(this);
    list.setAdapter(nList);
    nmenu.addView(list, new android.widget.LinearLayout.LayoutParams(-1, 0, 1f));
    android.widget.LinearLayout bottom = nRow();
    nBtn(bottom, en ? "+ Add" : "+ Tambah", new Runnable() { public void run() { new Bridge().add(); } });
    nBtn(bottom, en ? "Clear" : "Kosongkan", new Runnable() { public void run() { nAsk(en ? "Clear the whole playlist?" : "Kosongkan seluruh playlist?", new Runnable() { public void run() { MainActivity.command("clear"); } }); } });

    DisplayMetrics dm = realMetrics();
    boolean land = dm.widthPixels > dm.heightPixels;
    WindowManager.LayoutParams lp = params(Math.min(ndp(340), dm.widthPixels - ndp(24)),
        (int) (dm.heightPixels * (land ? 0.9f : 0.65f)),
        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH);
    lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE; // kotak cari butuh keyboard
    boolean left = bubbleParams == null || bubbleParams.x < dm.widthPixels / 2;
    lp.gravity = Gravity.BOTTOM | (land ? (left ? Gravity.LEFT : Gravity.RIGHT) : Gravity.CENTER_HORIZONTAL);
    lp.x = land ? ndp(70) : 0;
    lp.y = ndp(8);
    lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
    nQuery = "";
    nKey = "";
    try {
      ((WindowManager) getSystemService(WINDOW_SERVICE)).addView(nmenu, lp);
    } catch (Exception e) {
      nmenu = null;
      return;
    }
    fillNative();
    timeNative();
    nPlace();
    list.setSelection(nCurrent());
    nmenu.setAlpha(0f);
    nmenu.setScaleX(0.9f);
    nmenu.setScaleY(0.9f);
    nmenu.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(animMs(260)).setInterpolator(SMOOTH_IN).start();
  }

  private int nAccent = 0xFF5AA2FF;
  private boolean nTyping;

  private int nCurrent() {
    for (int i = 0; i < nShown.size(); i++) if ("1".equals(nShown.get(i)[2])) return i;
    return 0;
  }

  // Menempel di atas / bawah piringan seperti popup lama; saat mengetik di atas keyboard
  private void nPlace() {
    if (nmenu == null || dragging || bubbleParams == null) return;
    WindowManager.LayoutParams lp = (WindowManager.LayoutParams) nmenu.getLayoutParams();
    DisplayMetrics dm = realMetrics();
    int d = (int) (bubbleDp * getResources().getDisplayMetrics().density), gap = ndp(8);
    boolean low = bubbleParams.y > dm.heightPixels / 2, left = bubbleParams.x < dm.widthPixels / 2;
    boolean land = dm.widthPixels > dm.heightPixels;
    int room = low ? bubbleParams.y - gap * 4 : dm.heightPixels - bubbleParams.y - d - gap * 4;
    if (land) room = (int) (dm.heightPixels * 0.9f);
    lp.height = nTyping ? (int) (dm.heightPixels * 0.5f) : Math.max(ndp(260), Math.min(ndp(520), room));
    lp.gravity = (nTyping || low || land ? Gravity.BOTTOM : Gravity.TOP) | (left ? Gravity.LEFT : Gravity.RIGHT);
    lp.x = land ? d + gap : ndp(12);
    lp.y = nTyping || land ? gap : low ? dm.heightPixels - bubbleParams.y + gap : bubbleParams.y + d + gap;
    nmenu.setAlpha(1f);
    try { ((WindowManager) getSystemService(WINDOW_SERVICE)).updateViewLayout(nmenu, lp); } catch (Exception e) {}
  }

  private void nAsk(String text, final Runnable yes) {
    android.app.AlertDialog d = new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        .setMessage(text).setNegativeButton(en ? "Cancel" : "Batal", null)
        .setPositiveButton("OK", new android.content.DialogInterface.OnClickListener() {
          public void onClick(android.content.DialogInterface i, int w) { yes.run(); }
        }).create();
    d.getWindow().setType(Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE);
    d.show();
  }

  private String nClock(int s) { return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60); }

  private void timeNative() {
    if (nmenu == null || nSeeking) return;
    nSeek.setMax(Math.max(1, (int) duration));
    nSeek.setProgress((int) position);
    nCur.setText(nClock((int) position));
    nDur.setText(nClock((int) duration));
  }

  private void fillNative() {
    if (nmenu == null) return;
    try {
      org.json.JSONObject o = new org.json.JSONObject(data);
      nAccent = nColor(o.optString("ac"), 0xFF5AA2FF);
      ((android.graphics.drawable.GradientDrawable) nmenu.getBackground()).setColor(nColor(o.optString("cd"), 0xFF141A2A) | 0xE6000000);
      nSeek.getProgressDrawable().setTint(nAccent);
      nSeek.getThumb().setTint(nAccent);
      nCount.setText("Playlist \u2022 " + (o.optJSONArray("ls") == null ? 0 : o.optJSONArray("ls").length()));
      nPlay.setText(o.optString("btn").contains("spin") ? "\u23F8" : "\u25B6");
      nVol.setProgress((int) o.optDouble("vol", 50));
      nMode.setText(o.optString("ml", "\u21C4"));
      nSleep.setText(o.optString("sl", "\u23F2"));
      org.json.JSONArray a = o.optJSONArray("ls");
      if (a == null || a.toString().equals(nKey)) return;
      nKey = a.toString();
      nAll.clear();
      nTitle.setText("");
      for (int i = 0; i < a.length(); i++) {
        org.json.JSONArray r = a.getJSONArray(i);
        nAll.add(new String[] { r.getString(0), r.getString(1), r.getString(2) });
        if ("1".equals(r.getString(2))) nTitle.setText(r.getString(1));
      }
      nFilter();
    } catch (Throwable t) {}
  }

  private static int nColor(String c, int def) {
    try {
      c = c.trim();
      if (c.startsWith("rgb")) {
        String[] p = c.substring(c.indexOf('(') + 1, c.indexOf(')')).split(",");
        return android.graphics.Color.rgb(Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()), Integer.parseInt(p[2].trim()));
      }
      return android.graphics.Color.parseColor(c);
    } catch (Throwable t) { return def; }
  }

  private void nFilter() {
    nShown.clear();
    nList.setNotifyOnChange(false);
    nList.clear();
    for (String[] r : nAll) {
      if (nQuery.length() > 0 && !r[1].toLowerCase().contains(nQuery)) continue;
      nShown.add(r);
      nList.add(r[1]);
    }
    nList.notifyDataSetChanged();
  }

  private void closeMenu() { removeMenu(); }

  private void removeMenu() {
    if (nmenu == null) return;
    final View v = nmenu;
    nmenu = null;
    nSeeking = false;
    nTyping = false;
    v.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(animMs(180)).withEndAction(new Runnable() {
      public void run() { try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(v); } catch (Exception e) {} }
    }).start();
  }

  private void prepareMenu() {} // popup native tidak perlu disiapkan lebih dulu

  private void addBubble() {
    peek = peekPref();
    final WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    final SharedPreferences prefs = getSharedPreferences("music", MODE_PRIVATE);
    final float dp = getResources().getDisplayMetrics().density;
    final CassetteView v = new CassetteView(this);
    v.update(data);
    int size = (int) (bubbleDp * dp); // sama dengan piringan: tanpa tepi transparan
    final WindowManager.LayoutParams p = params(size, size, WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
    p.gravity = Gravity.TOP | Gravity.LEFT;
    final int pad = 0; // jarak piringan dari tepi jendela (margin CSS, kini 0)
    final int disc = size - 2 * pad;
    final DisplayMetrics rm = realMetrics();
    final int scrW = rm.widthPixels;
    final int savedX = prefs.getInt("bx", (int) (14 * dp));
    final int targetX = (savedX + disc / 2 < scrW / 2 ? -(int) (disc * peek) : scrW - disc + (int) (disc * peek)) - pad;
    final int targetY = Math.max(0, Math.min(rm.heightPixels - size, prefs.getInt("by", (int) (rm.heightPixels * 0.79f) - disc / 2) - pad));
    final int[] offset = new int[2];
    p.x = targetX;
    p.y = targetY;
    bubbleParams = p;

    // Ketuk = menu musik, geser = pindahkan, tahan = buka aplikasi
    v.setOnTouchListener(new View.OnTouchListener() {
      private float downX, downY;
      private int startX, startY;
      private boolean moved, held, wasOpen;
      // Geser halus: posisi jendela diperbarui sekali per frame layar (Choreographer = ikut refresh rate sistem)
      private int toX, toY;
      private boolean framePending;
      private final android.view.Choreographer.FrameCallback frame = new android.view.Choreographer.FrameCallback() {
        public void doFrame(long t) {
          framePending = false;
          applyMove();
        }
      };

      private void applyMove() {
        if (bubble != v || !v.isAttachedToWindow()) return;
        if (p.x == toX && p.y == toY) return;
        p.x = toX;
        p.y = toY;
        try { wm.updateViewLayout(v, p); } catch (Exception ex) {}
        followBubble();
      }

      private void cancelFrame() {
        if (!framePending) return;
        android.view.Choreographer.getInstance().removeFrameCallback(frame);
        framePending = false;
      }
      private final Runnable hold = new Runnable() {
        public void run() {
          held = true;
          removeMenu();
          startActivity(openIntent());
        }
      };

      @Override
      public boolean onTouch(View view, MotionEvent e) {
        switch (e.getActionMasked()) {
          case MotionEvent.ACTION_DOWN:
            downX = e.getRawX();
            downY = e.getRawY();
            if (snapAnim != null) snapAnim.cancel();
            cancelFrame();
            refreshHz();
            startX = p.x;
            startY = p.y;
            moved = false;
            held = false;
            wasOpen = nmenu != null || SystemClock.uptimeMillis() - closedOutside < 300;
            main.postDelayed(hold, 600);
            return true;
          case MotionEvent.ACTION_MOVE:
            float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
            if (!moved && Math.hypot(dx, dy) > 8 * dp) {
              moved = true;
              dragging = true;
              if (nmenu != null) nmenu.setAlpha(0f);
              // Popup disembunyikan selama piringan digeser: menggeser dua jendela overlay tiap frame membuatnya patah-patah
              if (menu != null) { menu.animate().cancel(); menu.animate().alpha(0f).setDuration(80).start(); }
              main.removeCallbacks(hold);
              if (typing && menu != null) menu.evaluateJavascript("window.typeOff&&typeOff()", null);
            }
            if (moved && view.isAttachedToWindow()) {
              toX = startX + (int) dx;
              toY = startY + (int) dy;
              applyMove(); // MotionEvent sudah dikirim sekali per frame oleh sistem: langsung pindahkan, tanpa telat 1 frame
            }
            return true;
          case MotionEvent.ACTION_UP:
            main.removeCallbacks(hold);
            if (moved) { cancelFrame(); applyMove(); }
            if (!moved) dragging = false; // ketukan biasa setelah geseran yang dibatalkan: lepas kunci ukuran
            if (moved) snapBubble(view, p, pad, disc, offset, prefs);
            else if (!held) {
              if (wasOpen) closeMenu();
              else showMenu();
            }
            return true;
          case MotionEvent.ACTION_CANCEL:
            main.removeCallbacks(hold);
            if (moved) { cancelFrame(); applyMove(); dragging = false; followBubble(); }
            return true;
        }
        return true;
      }
    });
    try {
      wm.addView(v, p);
      bubble = v;
      pinViewHz(v);
      main.postDelayed(new Runnable() {
        public void run() { if (bubble == v) prepareMenu(); }
      }, 300);
      // Koreksi bila sistem menggeser jendela (status bar / poni)
      v.post(new Runnable() {
        public void run() {
          if (bubble != v || !v.isAttachedToWindow()) return;
          int[] at = new int[2];
          v.getLocationOnScreen(at);
          offset[0] = at[0] - p.x;
          offset[1] = at[1] - p.y;
          p.x = targetX - offset[0];
          p.y = targetY - offset[1];
          wm.updateViewLayout(v, p);
        }
      });
    } catch (Exception e) {
      v.stop();
    }
  }

  // Lepas geseran: piringan meluncur & menempel ke sisi kiri/kanan terdekat
  private void snapBubble(final View v, final WindowManager.LayoutParams p, final int pad, int disc,
                          final int[] offset, final SharedPreferences prefs) {
    final WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
    DisplayMetrics dm = realMetrics();
    int hide = (int) (disc * peek);
    boolean left = p.x + offset[0] + pad + disc / 2 < dm.widthPixels / 2;
    final int discX = left ? -hide : dm.widthPixels - disc + hide;
    final int toX = discX - pad - offset[0];
    final int toY = Math.max(-offset[1], Math.min(dm.heightPixels - p.height - offset[1], p.y));
    final int fromX = p.x, fromY = p.y;
    if (snapAnim != null) snapAnim.cancel();
    snapAnim = ValueAnimator.ofFloat(0f, 1f);
    snapAnim.setDuration(animMs(400));
    snapAnim.setInterpolator(SMOOTH_IN);
    snapAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
      public void onAnimationUpdate(ValueAnimator a) {
        if (bubble != v || !v.isAttachedToWindow()) return;
        float f = (Float) a.getAnimatedValue();
        p.x = fromX + (int) ((toX - fromX) * f);
        p.y = fromY + (int) ((toY - fromY) * f);
        try { wm.updateViewLayout(v, p); } catch (Exception e) {}
        followBubble();
      }
    });
    snapAnim.addListener(new android.animation.AnimatorListenerAdapter() {
      boolean cancelled;
      @Override public void onAnimationCancel(android.animation.Animator an) { cancelled = true; }
      @Override public void onAnimationEnd(android.animation.Animator an) {
        if (cancelled) return;   // digeser lagi: tetap dikunci
        dragging = false;        // sudah menempel: hitung ulang ukuran popup sekali saja
        followBubble();
      }
    });
    refreshHz();  // rate layar sesuai pengaturan HP saat kaset meluncur ke tepi
    pinViewHz(v);
    snapAnim.start();
    // setelah menempel di tepi: ukur ulang tinggi popup di tempat barunya
    main.postDelayed(new Runnable() {
      public void run() { if (menu != null && !typing) menu.evaluateJavascript("window.ovSize&&ovSize()", null); }
    }, animMs(400) + 40);
    int y = toY + offset[1] + pad;
    prefs.edit().putInt("bx", discX).putInt("by", y).apply();
    MainActivity.moved(discX, y);
  }

  private void removeBubble() {
    if (snapAnim != null) snapAnim.cancel();
    if (bubble == null) return;
    CassetteView v = bubble;
    bubble = null;
    v.stop();
    try { ((WindowManager) getSystemService(WINDOW_SERVICE)).removeView(v); } catch (Exception e) {}
  }

  @Override
  public void onDestroy() {
    unwatchHz();
    if (menuAnim != null) menuAnim.cancel();
    main.removeCallbacksAndMessages(null);
    if (session != null) { try { session.setActive(false); } catch (Throwable t) {} session.release(); }
    session = null;
    try { stopForeground(true); } catch (Throwable t) {}
    try { ((android.app.NotificationManager) getSystemService(NOTIFICATION_SERVICE)).cancel(73); } catch (Throwable t) {}
    removeBubble();
    removeMenuNow();
    dropSpare();
    if (lock != null && lock.isHeld()) lock.release();
    instance = null;
    super.onDestroy();
  }

  // ===== Piringan melayang native =====
  // Dulu piringan adalah satu WebView utuh yang memutar kaset & equalizer lewat JavaScript tiap frame, sehingga
  // geser/meluncur patah-patah. Sekarang digambar langsung di Canvas: gambar kaset (PNG/WebP dari editor, warna aksen
  // sudah terisi) diputar, ring equalizer 32 batang digambar sendiri. Satu frame = satu onDraw ringan.
  static final class CassetteView extends android.widget.FrameLayout implements android.view.Choreographer.FrameCallback {
    private static final float REV_MS = 2400f; // satu putaran penuh pada kecepatan normal (sama dengan editor)
    private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private final android.graphics.Paint bmpPaint = new android.graphics.Paint(
        android.graphics.Paint.ANTI_ALIAS_FLAG | android.graphics.Paint.FILTER_BITMAP_FLAG);
    private final android.graphics.RectF rect = new android.graphics.RectF();
    private final float dpx;
    private android.graphics.Bitmap disc;
    private String discSrc = "";
    private int ac = 0xff5aa2ff, ac2 = 0xff2f6fd6;
    private int eqN = 32;                 // gaya equalizer ring (dari editor): jumlah batang
    private float eqW = 1.8f, eqLen = 6f; // lebar & panjang batang (viewBox 44)
    private char eqC = 'a';               // warna: a=aksen, d=dua warna, w=putih, h=pelangi
    private boolean want;          // musik diputar
    private float animScale = 1f;  // skala animasi HP (0 = animasi mati)
    private float rate, deg;       // kecepatan putar (0..1/skala) & sudut kaset
    private float onA;             // 0..1: ring, equalizer & bingkai aksen
    private long lastNs;
    private boolean ticking;

    CassetteView(Context c) {
      super(c);
      dpx = c.getResources().getDisplayMetrics().density;
      setWillNotDraw(false);
      setClipChildren(false);
      setFocusable(false);
    }

    void update(String json) {
      try {
        org.json.JSONObject o = new org.json.JSONObject(json);
        want = o.optString("btn", "").contains(" on");
        double as = o.optDouble("as", 1);
        animScale = Double.isNaN(as) ? 1f : (float) Math.max(0, as);
        ac = color(o.optString("ac", ""), ac);
        ac2 = color(o.optString("ac2", ""), ac2);
        org.json.JSONArray ep = o.optJSONArray("eqp");
        if (ep != null && ep.length() >= 4) {
          eqN = Math.max(1, Math.min(120, ep.optInt(0, 32)));
          eqW = (float) Math.max(0.5, Math.min(8, ep.optDouble(1, 1.8)));
          eqLen = (float) Math.max(1, Math.min(16, ep.optDouble(2, 6)));
          String cm = ep.optString(3, "a");
          eqC = cm.isEmpty() ? 'a' : cm.charAt(0);
        }
        String src = o.optString("dpng", "");
        if (src.length() > 0 && !src.equals(discSrc)) {
          int k = src.indexOf(',');
          byte[] b = android.util.Base64.decode(k >= 0 ? src.substring(k + 1) : src, android.util.Base64.DEFAULT);
          android.graphics.Bitmap bm = android.graphics.BitmapFactory.decodeByteArray(b, 0, b.length);
          if (bm != null) {
            bm.setHasMipMap(true); // diperkecil dengan halus
            disc = bm;
            discSrc = src;
          }
        }
      } catch (Throwable t) {}
      if (animScale <= 0f) { onA = want ? 1f : 0f; rate = 0f; }
      kick();
      invalidate();
    }

    void stop() {
      ticking = false;
      android.view.Choreographer.getInstance().removeFrameCallback(this);
    }

    private void kick() {
      if (ticking || !isAttachedToWindow() || !needsFrames()) return;
      ticking = true;
      lastNs = 0;
      android.view.Choreographer.getInstance().postFrameCallback(this);
    }

    private float targetRate() { return want && animScale > 0f ? 1f / animScale : 0f; }

    private boolean needsFrames() {
      return want || rate > 0f || onA != (want ? 1f : 0f);
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); kick(); }
    @Override protected void onDetachedFromWindow() { stop(); super.onDetachedFromWindow(); }

    @Override
    public void doFrame(long ns) {
      if (!ticking) return;
      float dt = lastNs == 0 ? 0f : Math.min(0.1f, (ns - lastNs) / 1e9f);
      lastNs = ns;
      // kecepatan putar mendekati target dengan halus (mulai 2.2/s, berhenti 1.5/s), sama dengan editor
      float T = targetRate();
      rate += (T - rate) * (1f - (float) Math.exp(-dt * (want ? 2.2f : 1.5f)));
      if (want ? Math.abs(T - rate) < 0.003f : rate < 0.012f) rate = T;
      deg = (deg + 360f * dt * rate * 1000f / REV_MS) % 360f;
      // ring muncul/hilang dalam ±0.3 dtk
      float A = want ? 1f : 0f;
      if (animScale <= 0f) onA = A;
      else {
        float step = dt / (0.3f * animScale);
        onA = A > onA ? Math.min(A, onA + step) : Math.max(A, onA - step);
      }
      invalidate();
      if (needsFrames()) android.view.Choreographer.getInstance().postFrameCallback(this);
      else ticking = false;
    }

    @Override
    protected void onDraw(android.graphics.Canvas c) {
      final float w = getWidth(), h = getHeight();
      if (w <= 0 || h <= 0) return;
      final float cx = w / 2f, cy = h / 2f, k = w / 44f;
      paint.setStyle(android.graphics.Paint.Style.FILL);
      paint.setColor(0xff14161c);
      c.drawCircle(cx, cy, w / 2f, paint);

      // bingkai aksen saat diputar (1px garis + 2px cincin tipis di dalamnya)
      if (onA > 0f) {
        paint.setStyle(android.graphics.Paint.Style.STROKE);
        paint.setStrokeWidth(2f * dpx);
        paint.setColor(withAlpha(ac, 0.26f * onA));
        c.drawCircle(cx, cy, w / 2f - 2f * dpx, paint);
        paint.setStrokeWidth(1f * dpx);
        paint.setColor(withAlpha(ac2, onA));
        c.drawCircle(cx, cy, w / 2f - 0.5f * dpx, paint);
        paint.setStyle(android.graphics.Paint.Style.FILL);
      }

      // kaset berputar
      float r = 20f * k;
      c.save();
      c.rotate(deg, cx, cy);
      if (disc != null) {
        rect.set(cx - r, cy - r, cx + r, cy + r);
        c.drawBitmap(disc, null, rect, bmpPaint);
      } else { // gambar dari editor belum tiba: piringan hitam sederhana
        paint.setColor(0xff0b0b0b);
        c.drawCircle(cx, cy, r * 0.96f, paint);
        paint.setStyle(android.graphics.Paint.Style.STROKE);
        paint.setStrokeWidth(0.55f * k);
        paint.setColor(0xff3a3a3a);
        for (float g = 10.2f; g <= 17.3f; g += 1.4f) c.drawCircle(cx, cy, g * k, paint);
        paint.setStyle(android.graphics.Paint.Style.FILL);
        paint.setColor(0xfff4f4f4);
        c.drawCircle(cx, cy, 7.2f * k, paint);
        paint.setColor(0xff222222);
        c.drawCircle(cx, cy, 1f * k, paint);
      }
      c.restore();

      if (onA <= 0f) return;
      final float t = android.os.SystemClock.uptimeMillis() / 1000f;
      paint.setColor(withAlpha(ac, onA));

      // ring equalizer: jumlah, lebar, panjang & warna mengikuti gaya yang dipilih di editor (viewBox 44)
      float u = (w - 2f * dpx) / 44f, o = dpx;
      int n = eqN;
      for (int i = 0; i < n; i++) {
        float sy = want ? 0.2f + 0.8f * Math.abs(0.6f * (float) Math.sin(t * (4.2f + (i % 5) * 1.1f) + i * 0.7f)
            + 0.4f * (float) Math.sin(t * (7.3f + (i % 3) * 0.9f) + i * 1.9f)) : 0.2f;
        float len = eqLen * u;
        float bottom = o + len, top = bottom - len * sy;
        int col;
        if (eqC == 'w') col = 0xe6ffffff;
        else if (eqC == 'd') col = (i % 2 == 1) ? ac2 : ac;
        else if (eqC == 'h') col = android.graphics.Color.HSVToColor(new float[] { i * 360f / n, 0.9f, 0.95f });
        else col = ac;
        paint.setColor(withAlpha(col, onA));
        float half = eqW * u / 2f;
        c.save();
        c.rotate(i * 360f / n, cx, cy);
        rect.set(cx - half, top, cx + half, bottom);
        float rr = Math.min(half, (bottom - top) / 2f);
        c.drawRoundRect(rect, rr, rr, paint);
        c.restore();
      }
    }

    private static int withAlpha(int col, float a) {
      int al = Math.round(((col >>> 24) & 0xff) * Math.max(0f, Math.min(1f, a)));
      return (al << 24) | (col & 0x00ffffff);
    }

    // Warna CSS: #rgb, #rrggbb, #rrggbbaa, rgb()/rgba()
    static int color(String s, int def) {
      if (s == null) return def;
      s = s.trim();
      try {
        if (s.startsWith("#")) {
          String hx = s.substring(1);
          if (hx.length() == 3 || hx.length() == 4) {
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < hx.length(); i++) b.append(hx.charAt(i)).append(hx.charAt(i));
            hx = b.toString();
          }
          if (hx.length() == 6) return 0xff000000 | (int) Long.parseLong(hx, 16);
          if (hx.length() == 8) { // CSS: RRGGBBAA
            long v = Long.parseLong(hx, 16);
            return (int) (((v & 0xff) << 24) | (v >>> 8));
          }
          return def;
        }
        if (s.startsWith("rgb")) {
          String[] p = s.substring(s.indexOf('(') + 1, s.lastIndexOf(')')).trim().split("[,/\\s]+");
          int rr = Math.round(Float.parseFloat(p[0])), gg = Math.round(Float.parseFloat(p[1])), bb = Math.round(Float.parseFloat(p[2]));
          float a = 1f;
          if (p.length > 3) a = p[3].endsWith("%") ? Float.parseFloat(p[3].replace("%", "")) / 100f : Float.parseFloat(p[3]);
          return (Math.round(Math.max(0f, Math.min(1f, a)) * 255) << 24) | ((rr & 0xff) << 16) | ((gg & 0xff) << 8) | (bb & 0xff);
        }
      } catch (Throwable t) {}
      return def;
    }
  }
}

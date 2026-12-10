package com.x.keeyx;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Base64;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.channels.FileChannel;
import java.util.Arrays;
import java.util.function.Consumer;

/** Pemutar musik native. Tampilan & playlist tetap di halaman; suara diputar oleh Android. */
public class NativePlayer {
  private final Context ctx;
  private final Consumer<String> js;
  private final AudioManager am;
  private final File dir;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final AudioFocusRequest focus;
  private MediaPlayer mp;
  private int id;
  private boolean ready, wanted, hasFocus, waitGain;
  // 0 sampai halaman mengirim volume pengguna (npVolume). Dulu 1f = volume penuh: kalau suara sempat keluar sebelum
  // volume pengguna tiba (aplikasi baru dibuka), terdengar lonjakan ~30 dB. Halaman selalu mengirim volume sebelum memutar.
  private float volume = 0f;
  // Satu sesi audio tetap untuk semua lagu: efek suara (EQ, bass, penguat) dibuat sekali dan tidak dibangun ulang
  // tiap pindah lagu. Efek yang baru dibuat belum "stabil" (pembatas penguat mulai dari nol), itulah yang membuat
  // volume melonjak sesaat setiap ganti lagu. 0 = belum dibuat, -1 = HP tidak mendukung: kembali ke cara lama (sesi per lagu).
  private int quiet, need, lastSec = -1, endedTries;

  /** Hapus semua salinan lagu sementara (dipakai saat pemutar musik dicopot). */
  void clearCache() {
    for (File d : new File[] { dir, new File(ctx.getCacheDir(), "pick") }) {
      File[] all = d.listFiles();
      if (all != null) for (File f : all) f.delete();
    }
  }

  NativePlayer(Context c, Consumer<String> js) {
    this.ctx = c.getApplicationContext();
    this.js = js;
    am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
    dir = new File(ctx.getCacheDir(), "np");
    dir.mkdirs();
    focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attrs())
        .setOnAudioFocusChangeListener(this::onFocus, main)
        .build();
    am.registerAudioDeviceCallback(devices, main);
    // earphone dicabut: jeda
    ctx.registerReceiver(noisy, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
    ctx.registerReceiver(batt, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
  }

  // headset/bluetooth dicolok atau dilepas: minta halaman memperbarui ikon
  private final AudioDeviceCallback devices = new AudioDeviceCallback() {
    @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d) { changed(); }
    @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d) { changed(); }
  };

  private boolean ducked;

  // Fade-in saat mulai/lanjut putar: efek suara (penguat +21 dB, bass, dll.) baru dibuat bersamaan dengan lagu mulai,
  // jadi tanpa fade terdengar lonjakan volume sesaat. Mulai dari senyap, naik pelan ke volume pengguna.
  private static final long FADE_MS = 900;
  private static final long HOLD_MS = 220; // beri waktu audio route/efek stabil sebelum volume dinaikkan
  private boolean fading;
  private long fadeT0, fadeLast, fadeAcc;
  // Penguat suara (sumber lonjakan): ikut dinaikkan pelan saat fade-in, bukan hanya volume pemutar.
  // Gerbang penguat: tertutup dari mulai fade-in sampai selesai. Efek yang baru dibuat juga mulai tertutup.
  private long holdMs = HOLD_MS; // lama senyap sebelum naik; dibuat lebih panjang saat efek baru dibangun ulang
  private final Runnable fadeStep = new Runnable() {
    @Override public void run() {
      try {
        if (mp == null || !ready) { fading = false; return; }
        float tgt = ducked ? volume * 0.25f : volume;
        // Waktu fade dihitung dari langkah yang benar-benar berjalan, maksimal 40 ms per langkah. Saat aplikasi baru dibuka
        // thread utama sibuk (WebView, database, putar otomatis) dan bisa macet ratusan ms; kalau dihitung dari jam dinding,
        // langkah berikutnya melompat ke volume & penguat penuh sekaligus = lonjakan.
        long now = android.os.SystemClock.uptimeMillis();
        fadeAcc += Math.min(Math.max(now - fadeLast, 0L), 40L);
        fadeLast = now;
        long el = fadeAcc - holdMs;
        if (el < 0) { mp.setVolume(0f, 0f);main.postDelayed(this, 25); return; }
        float t = el / (float) FADE_MS;
        if (t >= 1f) { fading = false; mp.setVolume(tgt, tgt);return; }
        float k = t * t; // kurva halus: pelan di awal
        mp.setVolume(tgt * k, tgt * k);

        main.postDelayed(this, 25);
      } catch (Throwable e) { fading = false; }
    }
  };
  private void fadeIn() { fadeIn(HOLD_MS); }
  private void fadeIn(long hold) {
    main.removeCallbacks(fadeStep);
    fading = true;
    holdMs = hold;
    fadeT0 = android.os.SystemClock.uptimeMillis();
    fadeLast = fadeT0;
    fadeAcc = 0;
    try { if (mp != null && ready) mp.setVolume(0f, 0f); } catch (Throwable e) {}

    main.post(fadeStep);
  }
  // Hanya menghentikan fade. Penguat tetap di posisinya (tertutup); pemutaran berikutnya selalu lewat fade-in.
  private void stopFade() { main.removeCallbacks(fadeStep); fading = false; }
  // Naikkan volume kembali. Jangan langsung ke volume penuh saat lagu sedang diputar: itu yang terdengar sebagai lonjakan.
  // Kalau lagu sedang aktif, naikkan pelan lewat fade-in seperti saat mulai putar.
  private final Runnable unmute = () -> {
    try {
      if (mp == null || !ready) return;
      if (wanted) { if (!fading) fadeIn(); return; }
      float v = ducked ? volume * 0.25f : volume;
      mp.setVolume(v, v);
    } catch (Throwable t) {}
  };

  // Perubahan output (speaker HP, headset kabel, headset Bluetooth, speaker Bluetooth)
  // perlu waktu lebih lama untuk menstabilkan jalur DSP perangkat. Jangan langsung
  // mengembalikan level; gunakan fade yang sama pada semua jenis keluaran.

  private final Runnable notifyOut = () -> NativePlayer.this.js.accept("window.__muOut&&window.__muOut()");

  private void changed() {
    main.post(() -> {
      // pembaruan ikon digabung (baterai bisa berkali-kali berubah)
      main.removeCallbacks(notifyOut);
      main.postDelayed(notifyOut, 300);
    });
  }

  /** Baterai perangkat audio bluetooth yang tersambung (0-100), -1 kalau tidak diketahui.
   *  getBatteryLevel bukan API publik, jadi sebagian HP / perangkat tidak memberikannya. */
  int battery() {
    try {
      for (android.bluetooth.BluetoothDevice d :
          android.bluetooth.BluetoothAdapter.getDefaultAdapter().getBondedDevices()) {
        if (d.getBluetoothClass().getMajorDeviceClass()
            != android.bluetooth.BluetoothClass.Device.Major.AUDIO_VIDEO) continue;
        if (!(Boolean) d.getClass().getMethod("isConnected").invoke(d)) continue;
        int level = (Integer) d.getClass().getMethod("getBatteryLevel").invoke(d);
        if (level >= 0 && level <= 100) return level;
      }
    } catch (Throwable t) {}
    return -1;
  }

  /** Baterai HP seperti di status bar: 0-100, ditambah 1000 kalau sedang mengisi daya. -1 kalau gagal. */
  int phoneBattery() {
    try {
      Intent i = ctx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
      if (i == null) return -1;
      int l = i.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
      int sc = i.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
      if (l < 0 || sc <= 0) return -1;
      boolean plug = i.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) > 0;
      return l * 100 / sc + (plug ? 1000 : 0);
    } catch (Throwable t) { return -1; }
  }

  // baterai HP berubah: minta halaman memperbarui ikon
  private final BroadcastReceiver batt = new BroadcastReceiver() {
    @Override public void onReceive(Context c, Intent i) { changed(); }
  };

  private static AudioAttributes attrs() {
    return new AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build();
  }

  private final BroadcastReceiver noisy = new BroadcastReceiver() {
    @Override public void onReceive(Context c, Intent i) {
      if (wanted) MainActivity.command("pause");
    }
  };

  // ---- file lagu (dipanggil dari thread jembatan JS) ----
  private static String safe(String s) { return s.replaceAll("[^A-Za-z0-9_-]", "_"); }

  boolean has(String key, long size) {
    File f = new File(dir, safe(key));
    if (!f.exists() || f.length() != size) return false;
    f.setLastModified(System.currentTimeMillis());
    return true;
  }

  boolean write(String key, int owner, String b64, boolean first) {
    try (FileOutputStream out = new FileOutputStream(new File(dir, safe(key) + "." + owner + ".tmp"), !first)) {
      out.write(Base64.decode(b64, Base64.DEFAULT));
      return true;
    } catch (Exception e) {
      return false;
    }
  }

  /** Salin langsung file hasil pilihan (cache/pick) ke cache pemutar, tanpa lewat base64/JS. false = pakai jalur lama. */
  boolean copy(String key, String path, long size) {
    try {
      String p = path.startsWith("file:") ? android.net.Uri.parse(path).getPath() : path;
      if (p == null) return false;
      File src = new File(p).getCanonicalFile();
      File allowed = new File(ctx.getCacheDir(), "pick").getCanonicalFile();
      if (!src.getPath().startsWith(allowed.getPath() + File.separator)) return false; // hanya file dari pemilih lagu
      if (!src.isFile() || src.length() != size) return false;
      File tmp = new File(dir, safe(key) + ".0.tmp");
      try (FileInputStream in = new FileInputStream(src); FileOutputStream out = new FileOutputStream(tmp, false)) {
        FileChannel a = in.getChannel(), b = out.getChannel();
        long pos = 0, n = a.size();
        while (pos < n) {
          long w = a.transferTo(pos, n - pos, b);
          if (w <= 0) break;
          pos += w;
        }
        if (pos != n) { tmp.delete(); return false; }
      }
      return done(key, 0);
    } catch (Exception e) {
      return false;
    }
  }

  /** Nama file lagu yang sedang dibuka pemutar: jangan pernah dihapus oleh pembersih cache. */
  private volatile String curKey = "";

  boolean done(String key, int owner) {
    boolean ok = new File(dir, safe(key) + "." + owner + ".tmp").renameTo(new File(dir, safe(key)));
    // simpan 4 lagu terakhir saja supaya memori HP tidak penuh
    File[] all = dir.listFiles((d, n) -> !n.endsWith(".tmp"));
    if (all != null && all.length > 4) {
      Arrays.sort(all, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
      String keep = curKey;
      for (int i = 4; i < all.length; i++) if (!all[i].getName().equals(keep)) all[i].delete();
    }
    return ok;
  }

  // ---- kontrol (boleh dipanggil dari thread mana saja) ----
  void open(final int newId, final String key) { open2(newId, key, null); }

  private android.net.wifi.WifiManager.WifiLock wifi;
  private void wifiOn() {
    try {
      if (wifi == null) {
        android.net.wifi.WifiManager w = (android.net.wifi.WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (w != null) { wifi = w.createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "keeyx:stream"); wifi.setReferenceCounted(false); }
      }
      if (wifi != null && !wifi.isHeld()) wifi.acquire();
    } catch (Throwable t) {}
  }
  private void wifiOff() { try { if (wifi != null && wifi.isHeld()) wifi.release(); } catch (Throwable t) {} }

  private void open2(final int newId, final String key, final String url) {
    main.post(() -> {
      free();
      id = newId;
      try {
        final MediaPlayer p = new MediaPlayer();
        mp = p;
        // MediaPlayer baru bervolume 1.0 sampai onPrepared. Bisukan sejak dibuat, dan tutup penguat sesi tetap
        // (+27 dB dari lagu sebelumnya masih menempel di sesi) sebelum ada suara yang bisa lewat.
        p.setVolume(0f, 0f);

        p.setAudioAttributes(attrs());
        p.setWakeMode(ctx, PowerManager.PARTIAL_WAKE_LOCK);
        p.setOnPreparedListener(x -> {
          if (mp != p) return;
          ready = true;
          // tetap senyap sampai play(): play() menaikkan volume pelan (cegah lonjakan saat ganti lagu)
          p.setVolume(0f, 0f);
          emit("meta");
        });
        p.setOnCompletionListener(x -> {
          if (mp != p) return;
          wanted = false;
          endedTries = 0;
          endedAgain.run();
        });
        p.setOnErrorListener((x, what, extra) -> {
          if (mp == p) {
            boolean wasReady = ready;
            ready = false;
            wanted = false;
            // kode asli dikirim ke halaman supaya terlihat di pesan gagal (what/extra, siap/belum, file ada/tidak)
            File cf = new File(dir, curKey);
            emitRaw("error:" + what + "/" + extra + (wasReady ? ":play" : ":prep") + (cf.exists() ? ":file" : ":nofile"));
          }
          return true;
        });
        curKey = safe(key);
        if (url != null) { wifiOn(); p.setDataSource(url); }
        else p.setDataSource(new File(dir, safe(key)).getAbsolutePath());
        p.prepareAsync();
      } catch (Exception e) {
        emitRaw("error:ex:" + e.getClass().getSimpleName());
      }
    });
  }

  void play(final int which) {
    main.post(() -> {
      if (which != id || mp == null || !ready) return;
      stopWaiting();
      main.removeCallbacks(endedAgain);
      if (!hasFocus) hasFocus = am.requestAudioFocus(focus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
      if (!hasFocus) { // mis. sedang menelepon
        emit("denied");
        return;
      }
      // Sudah bersuara dan stabil (mis. perintah play terkirim ulang saat aplikasi dibuka): jangan dibisukan lalu
      // dinaikkan lagi dari nol, itu terdengar seperti volume naik turun / melonjak.
      boolean already = wanted && mp.isPlaying() && !fading;
      wanted = true;
      lastSec = -1;
      // Efek baru dibuat (pertama kali setelah aplikasi dibuka / keluaran berganti): mesin efek & limiter belum stabil,
      // jadi tahan senyap lebih lama sebelum volume dinaikkan.
      if (!already) {
        // Kunci output ke senyap tepat sebelum start. Volume pengguna sudah diterima
        // sejak objek pemutar dibuat; fade baru dimulai setelah MediaPlayer berjalan.
        try { mp.setVolume(0f, 0f); } catch (Throwable ignored) {}
        mp.start();
        fadeIn(HOLD_MS);
      } else {
        mp.start();
      }
      emit("playing");
      main.removeCallbacks(tick);
      main.post(tick);
    });
  }

  void pause(final int which) {
    main.post(() -> {
      if (which != id || mp == null) return;
      wanted = false;
      stopFade();
      if (ready && mp.isPlaying()) mp.pause();
      // jeda: tutup penguat; play berikutnya selalu lewat fade-in

    });
  }

  void seek(final int which, final int ms) {
    main.post(() -> {
      if (which == id && mp != null && ready) { main.removeCallbacks(endedAgain); lastSec = -1; mp.seekTo((long) ms, MediaPlayer.SEEK_CLOSEST); }
    });
  }

  void volume(final float v) {
    main.post(() -> {
      volume = v;
      if (mp != null && ready && !fading) { float w = ducked ? v * 0.25f : v; mp.setVolume(w, w); }
    });
  }

  /** 0 = speaker HP, 1 = headset kabel/USB, 2 = bluetooth. */
  int output() {
    int found = 0;
    for (AudioDeviceInfo d : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
      int t = d.getType();
      if (t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || t == 26 || t == 27) return 2; // 26/27 = BLE audio
      if (t == AudioDeviceInfo.TYPE_WIRED_HEADSET || t == AudioDeviceInfo.TYPE_WIRED_HEADPHONES
          || t == 22) found = 1; // 22 = headset USB
    }
    return found;
  }

  void release(final int which) {
    main.post(() -> {
      if (which == id) free();
    });
  }

  /** Musik dihentikan total: lepaskan juga fokus audio. */
  void stop() {
    main.post(() -> {
      free();
      stopWaiting();
      am.abandonAudioFocusRequest(focus);
      hasFocus = false;
    });
  }

  void destroy() {
    am.unregisterAudioDeviceCallback(devices);
    main.removeCallbacksAndMessages(null);
    free();
    am.abandonAudioFocusRequest(focus);
    try { ctx.unregisterReceiver(noisy); } catch (Exception e) {}
    try { ctx.unregisterReceiver(batt); } catch (Exception e) {}
  }

  private void free() {
    main.removeCallbacks(tick);
    main.removeCallbacks(endedAgain);
    stopFade();
    lastSec = -1;
    ready = false;
    wanted = false;

    if (mp != null) mp.release();
    mp = null;
    wifiOff();
  }

  /** Grup keluaran: 0 speaker HP, 1 speaker bluetooth, 2 headset (kabel atau bluetooth). */

  private void emitRaw(String type) {
    js.accept("window.__npEv&&window.__npEv(" + id + ",'" + type.replace("'", "") + "',0,0)");
  }

  private void emit(String type) {
    int pos = 0, dur = 0;
    if (mp != null && ready) {
      pos = mp.getCurrentPosition();
      dur = mp.getDuration();
    }
    js.accept("window.__npEv&&window.__npEv(" + id + ",'" + type + "'," + pos + "," + dur + ")");
  }

  private final Runnable tick = new Runnable() {
    public void run() {
      if (mp == null || !ready || !mp.isPlaying()) return;
      // JS hanya memperbarui tampilan per detik, jadi kirim hanya saat detik berganti (4x lebih jarang)
      int sec = mp.getCurrentPosition() / 1000;
      if (sec != lastSec) {
        lastSec = sec;
        emit("time");
      }
      main.postDelayed(this, 250);
    }
  };

  // Pesan "lagu selesai" bisa hilang kalau halaman sedang tersendat di latar belakang.
  // Kirim ulang sampai halaman merespons (open/play/seek membatalkan pengiriman ulang).
  private final Runnable endedAgain = new Runnable() {
    public void run() {
      if (mp == null || !ready) return;
      emit("ended");
      if (++endedTries < 5) main.postDelayed(this, 2000);
    }
  };

  // ---- aplikasi lain memakai suara ----
  // Android memberi tahu saat aplikasi lain mengambil/melepas audio focus.
  // Untuk aplikasi yang tidak mengirim AUDIOFOCUS_GAIN saat video dijeda,
  // waitQuiet menjadi fallback berbasis status audio aktif sistem.
  private void onFocus(int change) {
    if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
      // Suara singkat (notifikasi, suara sentuh, navigasi): JANGAN jeda dan JANGAN ubah volume sendiri.
      // Android meredam otomatis dengan fade halus. Mengubah volume langsung (loncat) terdengar sebagai tersendat.
      return;
    }
    if (change == AudioManager.AUDIOFOCUS_GAIN && ducked) {
      ducked = false;
      main.removeCallbacks(unmute);
      main.postDelayed(unmute, 150);
    }
    if (change == AudioManager.AUDIOFOCUS_LOSS
        || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
      hasFocus = false;
      if (!wanted && !waitGain) return;
      wanted = false;
      if (mp != null && ready && mp.isPlaying()) mp.pause();
      MainActivity.command("ext:loss");
      // Simpan niat melanjutkan untuk semua jenis kehilangan fokus.
      // Sebagian Gallery tidak mengirim GAIN kembali (baik LOSS permanen maupun
      // sementara), jadi keheningan sistem selalu diperiksa.
      waitGain = true;
      quiet = 0;
      // sementara: tunggu lebih lama (~5 dtk hening) agar tidak memotong aplikasi yang masih memakai suara
      need = change == AudioManager.AUDIOFOCUS_LOSS ? 6 : 20;
      main.removeCallbacks(waitQuiet);
      main.postDelayed(waitQuiet, 1200);
    } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
      hasFocus = true;
      if (waitGain) {
        waitGain = false;
        main.removeCallbacks(waitQuiet);
        MainActivity.command("ext:gain");
      }
    }
  }

  private final Runnable waitQuiet = new Runnable() {
    public void run() {
      if (!waitGain) return;
      boolean busy = am.isMusicActive() || am.getMode() != AudioManager.MODE_NORMAL
          || !am.getActiveRecordingConfigurations().isEmpty(); // sedang merekam suara
      quiet = busy ? 0 : quiet + 1;
      if (quiet >= need) {
        waitGain = false;
        MainActivity.command("ext:gain");
      } else {
        main.postDelayed(this, 250);
      }
    }
  };

  private void stopWaiting() {
    waitGain = false;
    main.removeCallbacks(waitQuiet);
  }
}

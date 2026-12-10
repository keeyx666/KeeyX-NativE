package com.x.keeyx;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import com.x.keeyx.core.PlaybackQueue;

/** Foreground owner for audio playback; music can continue when the editor Activity is closed. */
public final class MusicPlaybackService extends Service implements NativePlayer.Listener {
    private static final String CHANNEL = "keeyx_music";
    private static final int NOTIFICATION_ID = 7310;
    public static final String ACTION_PAUSE = "com.x.keeyx.PAUSE";
    public static final String ACTION_STOP = "com.x.keeyx.STOP";

    public final class LocalBinder extends Binder {
        MusicPlaybackService service() { return MusicPlaybackService.this; }
    }

    private final IBinder binder = new LocalBinder();
    private NativePlayer player;
    private NativePlayer.Listener client;
    private boolean foreground;
    private String currentTitle = "";
    private boolean autoPlayOnPrepared;
    private final Set<String> shufflePlayedKeys = new HashSet<>();
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private final Runnable sleepTimer = () -> {
        autoPlayOnPrepared = false;
        if (player != null) player.pauseCurrent();
        stopForegroundCompat();
        NativePlayer.Listener c = client;
        if (c != null) c.onCommand("pause");
    };

    @Override public void onCreate() {
        super.onCreate();
        createChannel();
        player = new NativePlayer(getApplicationContext(), this);
    }

    @Override public IBinder onBind(Intent intent) { return binder; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_PAUSE.equals(action)) {
                autoPlayOnPrepared = false;
                player.pauseCurrent();
                stopForegroundCompat();
                NativePlayer.Listener c = client;
                if (c != null) c.onCommand("pause");
            } else if (ACTION_STOP.equals(action)) {
                autoPlayOnPrepared = false;
                player.stop();
                stopForegroundCompat();
                NativePlayer.Listener c = client;
                if (c != null) c.onCommand("stop");
                stopSelf();
            }
        }
        return START_NOT_STICKY;
    }

    NativePlayer player() { return player; }
    int currentId() { return player == null ? 0 : player.currentId(); }
    String currentKey() { return player == null ? "" : player.currentKey(); }
    boolean isReady() { return player != null && player.isReady(); }
    boolean isPlaying() { return player != null && player.isPlaying(); }
    int durationMs() { return player == null ? 0 : player.durationMs(); }
    int positionMs() { return player == null ? 0 : player.positionMs(); }
    void setClient(NativePlayer.Listener listener) { client = listener; }
    void setAutoPlayOnPrepared(boolean value) { autoPlayOnPrepared = value; }
    void cancelAutoPlay() { autoPlayOnPrepared = false; }

    void setTrackTitle(String title) {
        currentTitle = title == null ? "" : title;
        if (foreground) promoteToForeground();
    }

    void setSleepTimer(long durationMs) {
        timerHandler.removeCallbacks(sleepTimer);
        if (durationMs > 0) timerHandler.postDelayed(sleepTimer, durationMs);
    }

    void cancelSleepTimer() {
        timerHandler.removeCallbacks(sleepTimer);
    }

    void promoteToForeground() {
        if (!foreground) {
            // Re-establish started-service state when playback is resumed from a still-bound Activity.
            startService(new Intent(this, MusicPlaybackService.class));
        }
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent content = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | immutableFlag());
        Intent pause = new Intent(this, MusicPlaybackService.class).setAction(ACTION_PAUSE);
        PendingIntent pausePending = PendingIntent.getService(this, 2, pause,
                PendingIntent.FLAG_UPDATE_CURRENT | immutableFlag());
        Intent stop = new Intent(this, MusicPlaybackService.class).setAction(ACTION_STOP);
        PendingIntent stopPending = PendingIntent.getService(this, 3, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | immutableFlag());
        boolean english = getSharedPreferences("keeyx_audio", MODE_PRIVATE).getBoolean("english", false);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        Notification n = b.setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("KeeyX")
                .setContentText(currentTitle.isEmpty()
                        ? (english ? "Music is playing" : "Musik sedang diputar")
                        : currentTitle)
                .setContentIntent(content)
                .setOngoing(true)
                .addAction(android.R.drawable.ic_media_pause, english ? "Pause" : "Jeda", pausePending)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopPending)
                .build();
        startForeground(NOTIFICATION_ID, n);
        foreground = true;
    }

    void demoteFromForeground() {
        if (!foreground) return;
        stopForegroundCompat();
    }

    private void stopForegroundCompat() {
        if (!foreground) return;
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE);
        else stopForeground(true);
        foreground = false;
    }

    private int immutableFlag() {
        return Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "KeeyX Music",
                    NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Kontrol pemutar musik KeeyX");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    @Override public void onEvent(int playerId, String type, int positionMs, int durationMs) {
        NativePlayer.Listener c = client;
        if ("meta".equals(type)) {
            String key = player == null ? "" : player.currentKey();
            if (key != null && !key.isEmpty()) shufflePlayedKeys.add(key);
            if (c != null) {
                autoPlayOnPrepared = false;
                c.onEvent(playerId, type, positionMs, durationMs);
            } else if (autoPlayOnPrepared && player != null) {
                autoPlayOnPrepared = false;
                player.play(playerId);
            }
            return;
        }
        if (c != null) {
            c.onEvent(playerId, type, positionMs, durationMs);
            return;
        }
        if ("ended".equals(type)) {
            startNextFromPersistedQueue();
        } else if (type.startsWith("error") || "denied".equals(type)) {
            autoPlayOnPrepared = false;
            stopForegroundCompat();
        }
    }

    private void startNextFromPersistedQueue() {
        if (player == null) return;
        try {
            android.content.SharedPreferences prefs = getSharedPreferences("keeyx_audio", MODE_PRIVATE);
            JSONArray queue = new JSONArray(prefs.getString("playlist", "[]"));
            if (queue.length() == 0) { stopForegroundCompat(); return; }
            String currentKey = player.currentKey();
            ArrayList<String> keys = new ArrayList<>();
            ArrayList<String> names = new ArrayList<>();
            for (int i = 0; i < queue.length(); i++) {
                JSONObject item = queue.getJSONObject(i);
                String key = item.getString("key");
                keys.add(key);
                names.add(item.optString("name", key));
            }
            boolean shuffle = prefs.getBoolean("shuffle", false);
            boolean repeat = prefs.getBoolean("repeat", false);
            int nextIndex = PlaybackQueue.nextIndex(keys, currentKey, shuffle, repeat,
                    shufflePlayedKeys, new java.util.Random());
            if (nextIndex < 0) {
                autoPlayOnPrepared = false;
                stopForegroundCompat();
                return;
            }
            currentTitle = names.get(nextIndex);
            autoPlayOnPrepared = true;
            promoteToForeground();
            player.open(player.currentId() + 1, keys.get(nextIndex));
        } catch (Exception e) {
            autoPlayOnPrepared = false;
            stopForegroundCompat();
        }
    }

    @Override public void onOutputChanged() {
        NativePlayer.Listener c = client;
        if (c != null) c.onOutputChanged();
    }

    @Override public void onCommand(String command) {
        NativePlayer.Listener c = client;
        if (c != null) c.onCommand(command);
    }

    @Override public void onDestroy() {
        timerHandler.removeCallbacksAndMessages(null);
        if (player != null) player.destroy();
        player = null;
        super.onDestroy();
    }
}

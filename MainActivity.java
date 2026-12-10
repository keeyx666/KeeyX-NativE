package com.x.keeyx;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.view.Gravity;
import android.view.Display;
import android.view.WindowManager;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.InputType;
import android.widget.Toast;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

import com.x.keeyx.core.CatalogRepository;
import com.x.keeyx.core.Katalog;
import com.x.keeyx.core.SaveInspector;
import com.x.keeyx.core.SaveWorkspace;
import com.x.keeyx.core.SkillCatalog;
import com.x.keeyx.core.NativeSkillCatalog;
import com.x.keeyx.core.NationalityCatalog;
import com.x.keeyx.core.CardCatalog;
import com.x.keeyx.core.Json;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import java.util.Locale;

/**
 * KeeyX native shell and staged save editor.
 * Music selection and playback are handled by Android services, not WebView.
 */
public final class MainActivity extends Activity implements NativePlayer.Listener {
    private static final int PICK_SAVE = 4101;
    private static final int PICK_AUDIO = 4102;
    private static final int CREATE_SAVE = 4103;
    private static final int PICK_AVATAR = 4105;
    private static final int CREATE_ARCHIVE_BACKUP = 4106;
    private static final int CREATE_COMPACT_BACKUP = 4107;
    private static final int PICK_DONOR_SAVE = 4108;
    private String pendingCompactPreset;
    private final int bg = Color.rgb(16, 16, 20);
    private final int panel = Color.rgb(29, 29, 36);
    private final int muted = Color.rgb(174, 174, 188);

    private LinearLayout root, playlist;
    private TextView saveStatus, audioStatus, timeStatus, outputStatus, floatingVolumeStatus;
    private Button floatingVolumeButton;
    private Spinner floatingVolumeModel, floatingVolumeColorMode, refreshRatePicker;
    private EditText floatingVolumeColorInput;
    private final java.util.Map<Integer,Integer> refreshModeIds = new java.util.LinkedHashMap<>();
    private boolean initializingRefreshPicker;
    private LinearLayout editorPanel;
    private Spinner playerPicker, primaryPositionPicker, nationPicker, cardTypePicker, attackStylePicker, defenceStylePicker;
    private ArrayAdapter<String> playerAdapter;
    private final ArrayList<String> playerLabels = new ArrayList<>();
    private EditText customPlayerNameInput;
    private ImageView playerAvatarPreview;
    private String pendingAvatarCardId;
    private TextView cardTypeStatus;
    private NationalityCatalog.Country[] nationOptions;
    private EditText nativeSkillSearch;
    private LinearLayout nativeSkillsPanel;
    private String nativeSkillQuery = "";
    private final Map<Integer, SeekBar> playerAttributeBars = new LinkedHashMap<>();
    private final Spinner[] skillPickers = new Spinner[5];
    private boolean loadingEditorFields;
    private EditText goalInput, assistInput, gamesInput, ageInput, formInput, heightInput, weightInput, wageInput, contractInput, caInput, paInput, budgetInput, walletInput, coachNameInput;
    private Spinner footPicker;
    private final int[] attackStyleIds = {0,1,2,3,4,5,6,7,8,10,11,12,13,14,15,18,19,20,21,34};
    private final String[] attackStyleLabels = {"Tanpa gaya bermain","Goal Poacher","Dummy Runner","Fox in the Box","Prolific Winger","Classic No. 10","Hole Player","Box-to-Box","Anchor Man","Extra Frontman","Offensive Full-back","Defensive Full-back","Deep-lying Forward","Creative Playmaker","Build Up","Roaming Flank","Cross Specialist","Orchestrator","Full-back Finisher","Kiper Build-up"};
    private final int[] defenceStyleIds = {0,9,16,17,23,24,25,26,27,28,29,30,31,32,33};
    private final String[] defenceStyleLabels = {"Tanpa gaya bermain","The Destroyer","Offensive Goalkeeper","Defensive Goalkeeper","Press Back","Front Line Pressure","Front Line Poacher","Attack Outlet","All-Action Defender","Pass Disruptor","Covering Role","High-line Master","Tough Marker","Deep Defender","Kiper Penyapu"};
    private Button applyContractButton, applyShirtButton;
    private EditText shirtInput;
    private SaveWorkspace workspace;
    private byte[] donorSaveBytes;
    private String donorSaveName = "";
    private boolean exportedChanges;
    private SeekBar seek;
    private NativePlayer player;
    private MusicPlaybackService playbackService;
    private boolean serviceBound;
    private Katalog catalog;
    private LinearLayout catalogResults, leagueResults, worldPanel, historyPanel, trainingPanel, squadPanel, duplicatePanel, rawJsonPanel;
    private final ArrayList<Track> tracks = new ArrayList<>();
    private int current = -1, playerId = 0;
    private boolean prepared, dragging, shuffleEnabled, repeatEnabled, mutedAudio;
    private final Set<Integer> shufflePlayed = new HashSet<>();
    private float selectedVolume = 0.75f;
    private Button shuffleButton, repeatButton, muteButton, languageButton;
    private AlertDialog miniPlayerDialog;
    private TextView miniPlayerTitle;
    private Button miniPlayerPlay;
    private SeekBar miniPlayerSeek;
    private boolean miniDragging;
    private Button addAudioButton, playButton, prevButton, nextButton, clearButton, sleepButton;
    private TextView musicHeading;
    private boolean englishMode;

    private static final class Track {
        final String name, key;
        final long size;
        Track(String name, String key, long size) { this.name = name; this.key = key; this.size = size; }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(bg);
        getWindow().setNavigationBarColor(bg);
        buildUi();
        requestMusicNotificationPermission();
        Intent service = new Intent(this, MusicPlaybackService.class);
        startService(service);
        bindService(service, serviceConnection, BIND_AUTO_CREATE);
    }

    private void buildRefreshRateOptions() {
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Integer> rates = new ArrayList<>();
        labels.add("Ikuti sistem");
        rates.add(0);
        refreshModeIds.clear();
        try {
            Display display = getWindowManager().getDefaultDisplay();
            Display.Mode[] modes = display.getSupportedModes();
            int width = display.getMode().getPhysicalWidth();
            int height = display.getMode().getPhysicalHeight();
            java.util.TreeSet<Integer> unique = new java.util.TreeSet<>();
            for (Display.Mode mode : modes) {
                if (mode.getPhysicalWidth() != width || mode.getPhysicalHeight() != height) continue;
                int rate = Math.round(mode.getRefreshRate());
                if (rate <= 0 || unique.contains(rate)) continue;
                unique.add(rate);
                refreshModeIds.put(rate, mode.getModeId());
            }
            for (int rate : unique) {
                labels.add(rate + " Hz");
                rates.add(rate);
            }
        } catch (Exception ignored) {}
        refreshRatePicker.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
        int saved = getSharedPreferences("keeyx_display", MODE_PRIVATE).getInt("refresh_rate", 0);
        int selection = rates.indexOf(saved);
        initializingRefreshPicker = true;
        refreshRatePicker.setSelection(selection < 0 ? 0 : selection);
        refreshRatePicker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (initializingRefreshPicker || position < 0 || position >= rates.size()) return;
                int rate = rates.get(position);
                getSharedPreferences("keeyx_display", MODE_PRIVATE).edit().putInt("refresh_rate", rate).apply();
                applyPreferredRefreshRate(rate);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        initializingRefreshPicker = false;
        applyPreferredRefreshRate(saved);
    }

    private void applyPreferredRefreshRate(int rate) {
        try {
            Integer modeId = rate == 0 ? 0 : refreshModeIds.get(rate);
            if (modeId == null) return;
            WindowManager.LayoutParams params = getWindow().getAttributes();
            params.preferredDisplayModeId = modeId;
            getWindow().setAttributes(params);
        } catch (Exception ignored) {}
    }

    private void toggleFloatingVolume() {
        SharedPreferences prefs = getSharedPreferences(VolumeService.PREFS, MODE_PRIVATE);
        boolean enabled = prefs.getBoolean("enabled", false);
        if (enabled) {
            prefs.edit().putBoolean("enabled", false).apply();
            VolumeService.stopNow(this);
            refreshFloatingVolumeControls();
            return;
        }
        prefs.edit().putBoolean("enabled", true).apply();
        if (!Settings.canDrawOverlays(this)) {
            Intent permission = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            try { startActivityForResult(permission, 4104); }
            catch (Exception e) {
                floatingVolumeStatus.setText("Buka pengaturan izin tampil di atas aplikasi secara manual.");
            }
        } else {
            VolumeService.start(this);
        }
        refreshFloatingVolumeControls();
    }

    private void applyFloatingVolumeColor() {
        try {
            int color = Color.parseColor(floatingVolumeColorInput.getText().toString().trim());
            getSharedPreferences(VolumeService.PREFS, MODE_PRIVATE).edit()
                    .putString("cmode", "custom").putInt("color", color).apply();
            floatingVolumeColorMode.setSelection(1);
            floatingVolumeColorInput.setEnabled(true);
            Toast.makeText(this, "Warna tombol volume diperbarui.", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Gunakan format warna seperti #8B5CF6.", Toast.LENGTH_SHORT).show();
        }
    }

    private void refreshFloatingVolumeControls() {
        if (floatingVolumeButton == null || floatingVolumeStatus == null) return;
        SharedPreferences prefs = getSharedPreferences(VolumeService.PREFS, MODE_PRIVATE);
        SharedPreferences.Editor defaults = prefs.edit();
        if (!prefs.contains("c1")) defaults.putInt("c1", 0xff8b5cf6);
        if (!prefs.contains("c2")) defaults.putInt("c2", 0xff6d28d9);
        defaults.apply();
        boolean enabled = prefs.getBoolean("enabled", false);
        boolean permission = Settings.canDrawOverlays(this);
        floatingVolumeButton.setText(enabled ? "Matikan tombol volume melayang" : "Aktifkan tombol volume melayang");
        floatingVolumeStatus.setText(enabled
                ? (permission ? "Tombol volume disetel aktif." : "Izin overlay belum diberikan.")
                : "Tombol volume nonaktif.");
        floatingVolumeModel.setEnabled(enabled);
        int model = Math.max(0, Math.min(29, prefs.getInt("model", 0)));
        if (floatingVolumeModel.getSelectedItemPosition() != model) floatingVolumeModel.setSelection(model);
        int colorMode = "custom".equals(prefs.getString("cmode", "app")) ? 1 : 0;
        if (floatingVolumeColorMode.getSelectedItemPosition() != colorMode) floatingVolumeColorMode.setSelection(colorMode);
        int color = prefs.getInt("color", 0xff8b5cf6);
        floatingVolumeColorInput.setText(String.format(Locale.ROOT, "#%06X", color & 0x00ffffff));
        floatingVolumeColorInput.setEnabled(colorMode == 1);
    }

    private void requestMusicNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7311);
        }
    }

    private final ServiceConnection serviceConnection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, android.os.IBinder binder) {
            MusicPlaybackService.LocalBinder b = (MusicPlaybackService.LocalBinder) binder;
            playbackService = b.service();
            player = playbackService.player();
            playbackService.setClient(MainActivity.this);
            player.volume(mutedAudio ? 0f : selectedVolume);
            updateOutputStatus();
            serviceBound = true;
            restorePlaylist();
            restorePlaybackState();
            refreshPlaylist();
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            serviceBound = false;
            playbackService = null;
            player = null;
        }
    };

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(26), dp(20), dp(28));
        root.setBackgroundColor(bg);
        scroll.addView(root);

        root.addView(text("KeeyX", 30, Color.WHITE, true));
        addText("Your Football Save, Your Control.", 14, muted, 4);
        addText("NATIVE ANDROID", 12, 0xff8e9cff, 25);

        root.addView(sectionTitle("SAVE GAME"));
        Button openSave = button("Pilih file .imlsave");
        openSave.setOnClickListener(v -> chooseSave());
        root.addView(openSave, params());
        saveStatus = text("Belum ada save dibuka. File hanya dibaca; tidak ada perubahan otomatis.", 13, muted, false);
        addTop(saveStatus, 10);
        editorPanel = new LinearLayout(this);
        editorPanel.setOrientation(LinearLayout.VERTICAL);
        editorPanel.setPadding(dp(14), dp(12), dp(14), dp(14));
        editorPanel.setBackgroundColor(panel);
        editorPanel.setVisibility(View.GONE);
        addTop(editorPanel, 12);

        musicHeading = sectionTitle("PEMUTAR MUSIK");
        root.addView(musicHeading);
        englishMode = getSharedPreferences("keeyx_audio", MODE_PRIVATE).getBoolean("english", false);
        audioStatus = text("Belum ada lagu. Tambahkan file audio dari perangkat.", 14, Color.WHITE, false);
        addTop(audioStatus, 6);
        outputStatus = text("Output audio: memeriksa…", 11, muted, false);
        addTop(outputStatus, 3);
        addAudioButton = button("＋ Tambah lagu");
        addAudioButton.setOnClickListener(v -> chooseAudio());
        addTop(addAudioButton, 12);
        Button miniPlayerButton = button("Buka popup musik");
        miniPlayerButton.setOnClickListener(v -> showMiniPlayer());
        addTop(miniPlayerButton, 5);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        prevButton = button("⏮");
        playButton = button("Putar / Jeda");
        nextButton = button("⏭");
        prevButton.setOnClickListener(v -> previous());
        playButton.setOnClickListener(v -> togglePlayback());
        nextButton.setOnClickListener(v -> next());
        controls.addView(prevButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        controls.addView(playButton, new LinearLayout.LayoutParams(0, dp(48), 2));
        controls.addView(nextButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        addTop(controls, 8);
        LinearLayout modes = new LinearLayout(this);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        shuffleButton = button("Acak: mati");
        repeatButton = button("Ulang: mati");
        muteButton = button("Mute");
        languageButton = button("ID / EN");
        shuffleButton.setOnClickListener(v -> {
            shuffleEnabled = !shuffleEnabled;
            shufflePlayed.clear();
            if (shuffleEnabled && current >= 0) shufflePlayed.add(current);
            shuffleButton.setText(tr("Acak: ", "Shuffle: ") + (shuffleEnabled ? tr("aktif", "on") : tr("mati", "off")));
            persistAudioModes();
        });
        repeatButton.setOnClickListener(v -> {
            repeatEnabled = !repeatEnabled;
            repeatButton.setText(tr("Ulang: ", "Repeat: ") + (repeatEnabled ? tr("aktif", "on") : tr("mati", "off")));
            persistAudioModes();
        });
        muteButton.setOnClickListener(v -> {
            mutedAudio = !mutedAudio;
            if (player != null) player.volume(mutedAudio ? 0f : selectedVolume);
            muteButton.setText(mutedAudio ? tr("Bunyikan", "Unmute") : "Mute");
        });
        modes.addView(shuffleButton, new LinearLayout.LayoutParams(0, dp(44), 1));
        modes.addView(repeatButton, new LinearLayout.LayoutParams(0, dp(44), 1));
        modes.addView(muteButton, new LinearLayout.LayoutParams(0, dp(44), 1));
        modes.addView(languageButton, new LinearLayout.LayoutParams(0, dp(44), 1));
        languageButton.setOnClickListener(v -> {
            englishMode = !englishMode;
            getSharedPreferences("keeyx_audio", MODE_PRIVATE).edit().putBoolean("english", englishMode).apply();
            applyMusicLanguage();
        });
        addTop(modes, 4);
        clearButton = button("Bersihkan playlist");
        clearButton.setOnClickListener(v -> clearPlaylist());
        addTop(clearButton, 4);
        sleepButton = button("Atur timer tidur");
        sleepButton.setOnClickListener(v -> showSleepTimer());
        addTop(sleepButton, 4);

        seek = new SeekBar(this);
        seek.setMax(1000);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int progress, boolean fromUser) {}
            @Override public void onStartTrackingTouch(SeekBar b) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar b) {
                dragging = false;
                if (current >= 0 && prepared && player != null) player.seek(playerId, b.getProgress() * durationMs / 1000);
            }
        });
        addTop(seek, 4);
        timeStatus = text("00:00 / 00:00", 12, muted, false);
        addTop(timeStatus, 0);
        TextView volumeLabel = text(tr("Volume musik: 75%", "Music volume: 75%"), 12, muted, false);
        addTop(volumeLabel, 8);
        SeekBar volumeBar = new SeekBar(this);
        volumeBar.setMax(100);
        volumeBar.setProgress(75);
        volumeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int progress, boolean fromUser) {
                if (fromUser) {
                    selectedVolume = progress / 100f;
                    if (player != null) player.volume(mutedAudio ? 0f : selectedVolume);
                    volumeLabel.setText(tr("Volume musik: ", "Music volume: ") + progress + "%");
                }
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        addTop(volumeBar, 0);

        playlist = new LinearLayout(this);
        playlist.setOrientation(LinearLayout.VERTICAL);
        addTop(playlist, 8);

        root.addView(sectionTitle("KATALOG KLUB & LIGA"));
        try {
            catalog = CatalogRepository.load(this);
            root.addView(section("Katalog siap", catalog.ligaKatalog.size()
                    + " entri liga dimuat. Data dan logo sumber dipertahankan."));
            EditText search = new EditText(this);
            search.setSingleLine(true);
            search.setTextColor(Color.WHITE);
            search.setHintTextColor(muted);
            search.setHint("Cari nama klub atau ID klub");
            addTop(search, 8);
            catalogResults = new LinearLayout(this);
            catalogResults.setOrientation(LinearLayout.VERTICAL);
            addTop(catalogResults, 5);
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderCatalogMatches(s.toString()); }
                @Override public void afterTextChanged(Editable e) {}
            });
            renderCatalogMatches("");
            EditText leagueSearch = new EditText(this);
            leagueSearch.setSingleLine(true);
            leagueSearch.setTextColor(Color.WHITE);
            leagueSearch.setHintTextColor(muted);
            leagueSearch.setHint("Cari nama liga atau negara");
            addTop(leagueSearch, 10);
            leagueResults = new LinearLayout(this);
            leagueResults.setOrientation(LinearLayout.VERTICAL);
            addTop(leagueResults, 5);
            leagueSearch.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderLeagueMatches(s.toString()); }
                @Override public void afterTextChanged(Editable e) {}
            });
            renderLeagueMatches("");
        } catch (Exception e) {
            root.addView(section("Katalog belum tersedia", e.getMessage()));
        }
        root.addView(sectionTitle("KONTROL VOLUME MENGAMBANG"));
        floatingVolumeStatus = text("Memeriksa izin overlay…", 12, muted, false);
        addTop(floatingVolumeStatus, 4);
        floatingVolumeButton = button("Aktifkan tombol volume melayang");
        floatingVolumeButton.setOnClickListener(v -> toggleFloatingVolume());
        addTop(floatingVolumeButton, 6);
        ArrayList<String> volumeModels = new ArrayList<>();
        for (int i = 1; i <= 30; i++) volumeModels.add("Model tampilan " + i);
        floatingVolumeModel = new Spinner(this);
        floatingVolumeModel.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, volumeModels));
        floatingVolumeModel.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                getSharedPreferences(VolumeService.PREFS, MODE_PRIVATE).edit().putInt("model", position).apply();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        addTop(floatingVolumeModel, 4);
        floatingVolumeColorMode = new Spinner(this);
        floatingVolumeColorMode.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Ikuti warna KeeyX", "Warna khusus"}));
        floatingVolumeColorMode.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                getSharedPreferences(VolumeService.PREFS, MODE_PRIVATE).edit().putString("cmode", position == 1 ? "custom" : "app").apply();
                if (floatingVolumeColorInput != null) floatingVolumeColorInput.setEnabled(position == 1);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        addTop(floatingVolumeColorMode, 4);
        floatingVolumeColorInput = new EditText(this);
        floatingVolumeColorInput.setSingleLine(true);
        floatingVolumeColorInput.setTextColor(Color.WHITE);
        floatingVolumeColorInput.setHintTextColor(muted);
        floatingVolumeColorInput.setHint("#8B5CF6");
        addTop(floatingVolumeColorInput, 2);
        Button applyVolumeColor = button("Terapkan warna tombol");
        applyVolumeColor.setOnClickListener(v -> applyFloatingVolumeColor());
        addTop(applyVolumeColor, 3);

        root.addView(sectionTitle("REFRESH RATE"));
        addText("Pilih mode yang didukung layar. Sistem tetap dapat membatasi refresh rate.", 11, muted, 3);
        refreshRatePicker = new Spinner(this);
        buildRefreshRateOptions();
        addTop(refreshRatePicker, 4);

        root.addView(sectionTitle("DATA DUNIA DI SAVE"));
        worldPanel = new LinearLayout(this);
        worldPanel.setOrientation(LinearLayout.VERTICAL);
        worldPanel.addView(text("Buka save untuk melihat liga dunia yang tersimpan.", 12, muted, false));
        addTop(worldPanel, 4);
        root.addView(sectionTitle("RIWAYAT LIGA & KARIER"));
        historyPanel = new LinearLayout(this);
        historyPanel.setOrientation(LinearLayout.VERTICAL);
        historyPanel.addView(text("Buka save untuk melihat ringkasan riwayat.", 12, muted, false));
        addTop(historyPanel, 4);
        root.addView(sectionTitle("RENCANA LATIHAN MINGGUAN"));
        trainingPanel = new LinearLayout(this);
        trainingPanel.setOrientation(LinearLayout.VERTICAL);
        trainingPanel.addView(text("Buka save untuk mengedit rencana latihan.", 12, muted, false));
        addTop(trainingPanel, 4);
        root.addView(sectionTitle("MANAJEMEN SKUAD"));
        squadPanel = new LinearLayout(this);
        squadPanel.setOrientation(LinearLayout.VERTICAL);
        squadPanel.addView(text("Buka save untuk melihat dan mengatur skuad.", 12, muted, false));
        addTop(squadPanel, 4);
        root.addView(sectionTitle("PEMERIKSAAN KARTU GANDA"));
        duplicatePanel = new LinearLayout(this);
        duplicatePanel.setOrientation(LinearLayout.VERTICAL);
        duplicatePanel.addView(text("Buka save untuk memeriksa nama pemain ganda.", 12, muted, false));
        addTop(duplicatePanel, 4);
        root.addView(sectionTitle("EDITOR JSON LANJUTAN"));
        rawJsonPanel = new LinearLayout(this);
        rawJsonPanel.setOrientation(LinearLayout.VERTICAL);
        rawJsonPanel.addView(text("Buka save untuk mengedit bagian JSON secara manual.", 12, muted, false));
        addTop(rawJsonPanel, 4);

        root.addView(sectionTitle("INFORMASI MIGRASI"));
        root.addView(section("Editor save", "Editor pemain, keuangan, pelatih, latihan, skuad dan formasi tersedia. Riwayat serta trofi musim dapat dikelola; jadwal dan hasil pertandingan ditampilkan. Transfer klub dan impor satu liga donor memiliki batasan kompatibilitas."));
        root.addView(section("Kontrol audio", "Playlist persisten, pemutaran latar, notifikasi kontrol, shuffle, repeat, mute, timer tidur, dan bahasa Indonesia/English berjalan melalui komponen Android native."));
        addText("Save asli tetap aman • Tidak ada penyimpanan otomatis", 12, muted, 22);
        setContentView(scroll);
        applyMusicLanguage();
        refreshFloatingVolumeControls();
    }

    private String tr(String id, String en) { return englishMode ? en : id; }

    private void applyMusicLanguage() {
        if (musicHeading == null) return;
        musicHeading.setText(tr("PEMUTAR MUSIK", "MUSIC PLAYER"));
        if (addAudioButton != null) addAudioButton.setText(tr("＋ Tambah lagu", "＋ Add tracks"));
        if (playButton != null) playButton.setText(tr("Putar / Jeda", "Play / Pause"));
        if (shuffleButton != null) shuffleButton.setText(tr("Acak: ", "Shuffle: ") + (shuffleEnabled ? tr("aktif", "on") : tr("mati", "off")));
        if (repeatButton != null) repeatButton.setText(tr("Ulang: ", "Repeat: ") + (repeatEnabled ? tr("aktif", "on") : tr("mati", "off")));
        if (muteButton != null) muteButton.setText(mutedAudio ? tr("Bunyikan", "Unmute") : "Mute");
        if (languageButton != null) languageButton.setText(englishMode ? "EN / ID" : "ID / EN");
        if (clearButton != null) clearButton.setText(tr("Bersihkan playlist", "Clear playlist"));
        if (sleepButton != null) sleepButton.setText(tr("Atur timer tidur", "Sleep timer"));
        if (audioStatus != null) {
            if (tracks.isEmpty()) audioStatus.setText(tr("Belum ada lagu. Tambahkan file audio dari perangkat.", "No tracks yet. Add audio files from your device."));
            else if (current >= 0 && current < tracks.size()) {
                String prefix = isPlaying ? tr("Memutar: ", "Playing: ")
                        : (prepared ? tr("Dijeda: ", "Paused: ") : tr("Dipilih: ", "Selected: "));
                audioStatus.setText(prefix + tracks.get(current).name);
            }
        }
        updateOutputStatus();
        refreshMiniPlayer();
        if (playbackService != null && isPlaying) playbackService.promoteToForeground();
    }

    private int durationMs;

    private void chooseSave() {
        if (workspace != null && workspace.isDirty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Perubahan belum diekspor")
                    .setMessage("Ada perubahan save yang belum diekspor. Jika membuka save lain, perubahan sementara ini akan dibuang.")
                    .setPositiveButton("Lanjut pilih save", (dialog, which) -> launchSavePicker())
                    .setNegativeButton("Batal", null)
                    .show();
            return;
        }
        launchSavePicker();
    }

    private void launchSavePicker() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/octet-stream", "application/gzip"});
        startActivityForResult(i, PICK_SAVE);
    }

    private void chooseAudio() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, PICK_AUDIO);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null) {
            if (request == CREATE_COMPACT_BACKUP) pendingCompactPreset = null;
            return;
        }
        if (request == PICK_SAVE && data.getData() != null) {
            inspectSave(data.getData());
        } else if (request == CREATE_SAVE && data.getData() != null) {
            exportSave(data.getData());
        } else if (request == PICK_AVATAR && data.getData() != null) {
            savePlayerAvatar(data.getData());
        } else if (request == CREATE_ARCHIVE_BACKUP && data.getData() != null) {
            backupThenCleanArchive(data.getData());
        } else if (request == CREATE_COMPACT_BACKUP && data.getData() != null) {
            backupThenCompact(data.getData());
        } else if (request == PICK_DONOR_SAVE && data.getData() != null) {
            inspectDonorSave(data.getData());
        } else if (request == PICK_AUDIO) {
            if (data.getClipData() != null) {
                for (int n = 0; n < data.getClipData().getItemCount(); n++) addTrack(data.getClipData().getItemAt(n).getUri());
            } else if (data.getData() != null) addTrack(data.getData());
            refreshPlaylist();
        }
    }

    private void inspectSave(Uri uri) {
        try {
            workspace = SaveWorkspace.open(readAll(uri));
            exportedChanges = false;
            SaveInspector.Result r = workspace.summary();
            saveStatus.setText("BERHASIL DIBUKA — FILE ASLI READ ONLY\n" + displayName(uri)
                    + "\nKlub: " + label(r.team) + "\nLiga: " + label(r.league)
                    + "\nMusim: " + shown(r.season) + " • Putaran: " + shown(r.round) + " / " + shown(r.rounds)
                    + "\nPeringkat: " + shown(r.rank) + " • Poin: " + shown(r.points)
                    + "\nM / S / K: " + shown(r.won) + " / " + shown(r.drawn) + " / " + shown(r.lost)
                    + "\nTanggal game: " + label(r.date)
                    + "\nPemain: " + r.players + " • Klub: " + r.clubs + " • Skuad: " + r.squads
                    + "\nPerubahan disimpan hanya di memori sampai kamu mengekspor file baru.");
            buildEditorPanel();
            renderWorldSummary();
            renderHistorySummary();
            renderTrainingEditor();
            renderSquadEditor();
            renderDuplicatePanel();
            renderRawJsonEditor();
        } catch (Exception e) {
            workspace = null;
            editorPanel.setVisibility(View.GONE);
            saveStatus.setText("Tidak dapat membaca save: " + label(e.getMessage()));
        }
    }

    private String playerPickerLabel(int index) throws Exception {
        String cardId = workspace.playerCardId(index);
        String override = getSharedPreferences("keeyx_card_overrides", MODE_PRIVATE).getString("name_" + cardId, "");
        String name = override == null || override.trim().isEmpty() ? workspace.playerName(index) : override.trim();
        return name + " · " + cardId;
    }

    private void buildEditorPanel() throws Exception {
        editorPanel.removeAllViews();
        editorPanel.setVisibility(View.VISIBLE);
        editorPanel.addView(text("EDITOR SAVE — PERUBAHAN TERTUNDA", 13, 0xff8e9cff, true));
        editorPanel.addView(text("Pilih data yang ingin diubah. File sumber tidak disentuh.", 12, muted, false));
        playerLabels.clear();
        for (int i = 0; i < workspace.playerCount(); i++) playerLabels.add(playerPickerLabel(i));
        playerPicker = new Spinner(this);
        playerAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, playerLabels);
        playerPicker.setAdapter(playerAdapter);
        addEditorView(playerPicker, 8);
        customPlayerNameInput = editorTextInput("Nama tampilan pemain (opsional)");
        Button applyPlayerName = button("Terapkan nama tampilan");
        applyPlayerName.setOnClickListener(v -> {
            try {
                int ix = playerPicker.getSelectedItemPosition();
                String cardId = workspace.playerCardId(ix);
                String name = customPlayerNameInput.getText().toString().trim();
                SharedPreferences.Editor edit = getSharedPreferences("keeyx_card_overrides", MODE_PRIVATE).edit();
                if (name.isEmpty()) edit.remove("name_" + cardId); else edit.putString("name_" + cardId, name);
                edit.apply();
                playerLabels.set(ix, playerPickerLabel(ix));
                playerAdapter.notifyDataSetChanged();
                updateDirtyLabel();
                Toast.makeText(this, "Nama tampilan disimpan di perangkat.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
        });
        addEditorView(applyPlayerName, 4);
        playerAvatarPreview = new ImageView(this);
        playerAvatarPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        playerAvatarPreview.setBackgroundColor(panel);
        LinearLayout.LayoutParams avatarParams = new LinearLayout.LayoutParams(dp(96), dp(96));
        avatarParams.topMargin = dp(8);
        editorPanel.addView(playerAvatarPreview, avatarParams);
        LinearLayout avatarActions = new LinearLayout(this);
        avatarActions.setOrientation(LinearLayout.HORIZONTAL);
        Button pickAvatar = button("Pilih foto pemain");
        pickAvatar.setOnClickListener(v -> choosePlayerAvatar());
        Button clearAvatar = button("Hapus foto");
        clearAvatar.setOnClickListener(v -> clearPlayerAvatar());
        avatarActions.addView(pickAvatar, new LinearLayout.LayoutParams(0, dp(44), 1));
        avatarActions.addView(clearAvatar, new LinearLayout.LayoutParams(0, dp(44), 1));
        addEditorView(avatarActions, 4);
        editorPanel.addView(text("Kewarganegaraan", 12, muted, false));
        
        nationOptions = NationalityCatalog.all();
        ArrayList<String> nationNames = new ArrayList<>();
        for (NationalityCatalog.Country c : nationOptions) nationNames.add(c.name + " · " + c.code);
        nationPicker = new Spinner(this);
        nationPicker.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, nationNames));
        addEditorView(nationPicker, 3);
        editorPanel.addView(text("Tipe kartu (lokal)", 12, muted, false));
        String[] cardTypes = {"Otomatis", "Standard", "Big Time", "Epic", "Highlight", "Show Time", "Trending", "Legend"};
        cardTypePicker = new Spinner(this);
        cardTypePicker.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, cardTypes));
        addEditorView(cardTypePicker, 3);
        cardTypeStatus = text("Tipe kartu: otomatis", 11, muted, false);
        addEditorView(cardTypeStatus, 2);
        cardTypePicker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (loadingEditorFields || workspace == null || playerPicker.getSelectedItemPosition() < 0
                        || position != cardTypePicker.getSelectedItemPosition()) return;
                String cardId = null;
                try { cardId = workspace.playerCardId(playerPicker.getSelectedItemPosition()); } catch (Exception ignored) {}
                if (cardId == null) return;
                SharedPreferences prefs = getSharedPreferences("keeyx_card_overrides", MODE_PRIVATE);
                if (position == 0) prefs.edit().remove("type_" + cardId).apply();
                else prefs.edit().putString("type_" + cardId, cardTypes[position]).apply();
                refreshCardType(playerPicker.getSelectedItemPosition());
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        nationPicker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (loadingEditorFields || workspace == null || playerPicker.getSelectedItemPosition() < 0 || position < 0 || position >= nationOptions.length) return;
                try {
                    int ix = playerPicker.getSelectedItemPosition();
                    int nationId = nationOptions[position].id;
                    if (workspace.playerNationId(ix) == nationId) return;
                    workspace.setPlayerNationId(ix, nationId);
                    updateDirtyLabel();
                } catch (Exception e) { Toast.makeText(MainActivity.this, label(e.getMessage()), Toast.LENGTH_SHORT).show(); }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        String[] positions = {"GK", "CB", "LB", "RB", "DMF", "CMF", "LMF", "RMF", "AMF", "LWF", "RWF", "SS", "CF"};
        editorPanel.addView(text("Posisi utama", 12, muted, false));
        primaryPositionPicker = new Spinner(this);
        primaryPositionPicker.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, positions));
        addEditorView(primaryPositionPicker, 3);
        primaryPositionPicker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                if (!loadingEditorFields && workspace != null && playerPicker.getSelectedItemPosition() >= 0
                        && position == primaryPositionPicker.getSelectedItemPosition()) {
                    try {
                        int ix = playerPicker.getSelectedItemPosition();
                        if (workspace.playerParameter(ix, 0) == position) return;
                        workspace.setPlayerParameter(ix, 0, position);
                        updateDirtyLabel();
                    }
                    catch (Exception e) { Toast.makeText(MainActivity.this, label(e.getMessage()), Toast.LENGTH_SHORT).show(); }
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        goalInput = editorInput("Gol");
        assistInput = editorInput("Assist");
        gamesInput = editorInput("Penampilan");
        ageInput = editorInput("Umur");
        formInput = editorInput("Form pemain (0–8)");
        heightInput = editorInput("Tinggi (cm)");
        weightInput = editorInput("Berat (kg)");
        footPicker = new Spinner(this);
        footPicker.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, new String[]{"Kaki dominan: kanan", "Kaki dominan: kiri"}));
        addEditorView(footPicker, 3);
        editorPanel.addView(text("Gaya bermain menyerang", 12, muted, false));
        attackStylePicker = new Spinner(this);
        attackStylePicker.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, attackStyleLabels));
        addEditorView(attackStylePicker, 3);
        editorPanel.addView(text("Gaya bermain bertahan", 12, muted, false));
        defenceStylePicker = new Spinner(this);
        defenceStylePicker.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, defenceStyleLabels));
        addEditorView(defenceStylePicker, 3);
        Button applyPlayStyles = button("Terapkan gaya bermain");
        applyPlayStyles.setOnClickListener(v -> {
            try {
                int ix = playerPicker.getSelectedItemPosition();
                workspace.setPlayerPlayStyle(ix, 0, attackStyleIds[attackStylePicker.getSelectedItemPosition()]);
                workspace.setPlayerPlayStyle(ix, 1, defenceStyleIds[defenceStylePicker.getSelectedItemPosition()]);
                updateDirtyLabel();
                Toast.makeText(this, "Gaya bermain tersimpan sementara.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
        });
        addEditorView(applyPlayStyles, 5);
        footPicker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {}
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        wageInput = editorInput("Gaji pemain");
        contractInput = editorInput("Akhir kontrak (nilai game)");
        caInput = editorInput("CA pemain (180–1000)");
        paInput = editorInput("PA pemain (180–1000)");
        Button applyPlayer = button("Terapkan statistik pemain");
        applyPlayer.setOnClickListener(v -> {
            try {
                int ix = playerPicker.getSelectedItemPosition();
                workspace.setPlayerStat(ix, "goal", parseEdit(goalInput));
                workspace.setPlayerStat(ix, "assist", parseEdit(assistInput));
                workspace.setPlayerStat(ix, "games", parseEdit(gamesInput));
                workspace.setPlayerAge(ix, parseIntegerEdit(ageInput));
                workspace.setPlayerCaPa(ix, parseEdit(caInput), parseEdit(paInput));
                updateDirtyLabel();
                Toast.makeText(this, "Perubahan pemain tersimpan sementara.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
        });
        addEditorView(applyPlayer, 8);
        Button applyBody = button("Terapkan data fisik");
        applyBody.setOnClickListener(v -> {
            try {
                int ix = playerPicker.getSelectedItemPosition();
                workspace.setPlayerHeight(ix, parseIntegerEdit(heightInput));
                workspace.setPlayerWeight(ix, parseIntegerEdit(weightInput));
                workspace.setPlayerFoot(ix, footPicker.getSelectedItemPosition());
                updateDirtyLabel();
                Toast.makeText(this, "Data fisik pemain tersimpan sementara.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
        });
        addEditorView(applyBody, 5);
        Button applyForm = button("Terapkan form pemain");
        applyForm.setOnClickListener(v -> {
            try {
                workspace.setPlayerParameter(playerPicker.getSelectedItemPosition(), 33, parseIntegerEdit(formInput));
                updateDirtyLabel();
                Toast.makeText(this, "Form pemain tersimpan sementara.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
        });
        addEditorView(applyForm, 5);
        applyContractButton = button("Terapkan gaji & kontrak");
        applyContractButton.setOnClickListener(v -> {
            try {
                int ix = playerPicker.getSelectedItemPosition();
                workspace.setPlayerWage(ix, parseEdit(wageInput));
                workspace.setPlayerContractUntil(ix, parseIntegerEdit(contractInput));
                updateDirtyLabel();
                Toast.makeText(this, "Gaji dan kontrak tersimpan sementara.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
        });
        addEditorView(applyContractButton, 5);
        shirtInput = editorInput("Nomor punggung (1–99)");
        applyShirtButton = button("Terapkan nomor punggung");
        applyShirtButton.setOnClickListener(v -> {
            try {
                workspace.setPlayerJerseyNumber(playerPicker.getSelectedItemPosition(), parseIntegerEdit(shirtInput));
                updateDirtyLabel();
                loadPlayerInputs(playerPicker.getSelectedItemPosition());
                renderSquadEditor();
                Toast.makeText(this, "Nomor punggung diperbarui; jika dipakai, nomor ditukar.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
        });
        addEditorView(applyShirtButton, 5);
        Button healOne = button("Pulihkan pemain terpilih");
        healOne.setOnClickListener(v -> {
            try {
                boolean changed = workspace.healPlayer(playerPicker.getSelectedItemPosition());
                updateDirtyLabel();
                Toast.makeText(this, changed ? "Kondisi pemain dipulihkan." : "Tidak ada kondisi yang perlu dipulihkan.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
        });
        addEditorView(healOne, 8);
        Button healAll = button("Pulihkan semua pemain");
        healAll.setOnClickListener(v -> {
            try {
                int count = workspace.healAllPlayers();
                updateDirtyLabel();
                Toast.makeText(this, count + " pemain dipulihkan.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
        });
        addEditorView(healAll, 4);
        Button deletePlayer = button("Hapus pemain terpilih");
        deletePlayer.setOnClickListener(v -> confirmRemovePlayer());
        addEditorView(deletePlayer, 10);

        editorPanel.addView(text("POSISI SEKUNDER", 12, 0xff8e9cff, true));
        addPlayerAttributeSlider(1, "CF · 0 buruk / 1 bisa / 2 alami");
        addPlayerAttributeSlider(2, "SS · 0 buruk / 1 bisa / 2 alami");
        addPlayerAttributeSlider(3, "LWF · 0 buruk / 1 bisa / 2 alami");
        addPlayerAttributeSlider(4, "RWF · 0 buruk / 1 bisa / 2 alami");
        addPlayerAttributeSlider(5, "AMF · 0 buruk / 1 bisa / 2 alami");
        addPlayerAttributeSlider(6, "DMF · 0 buruk / 1 bisa / 2 alami");
        addPlayerAttributeSlider(7, "CMF · 0 buruk / 1 bisa / 2 alami");
        addPlayerAttributeSlider(8, "LMF · 0 buruk / 1 bisa / 2 alami");
        addPlayerAttributeSlider(9, "RMF · 0 buruk / 1 bisa / 2 alami");
        addPlayerAttributeSlider(10, "CB · 0 buruk / 1 bisa / 2 alami");
        addPlayerAttributeSlider(11, "LB · 0 buruk / 1 bisa / 2 alami");
        addPlayerAttributeSlider(12, "RB · 0 buruk / 1 bisa / 2 alami");
        addPlayerAttributeSlider(13, "GK · 0 buruk / 1 bisa / 2 alami");

        editorPanel.addView(text("KEMAMPUAN PEMAIN", 12, 0xff8e9cff, true));
        addPlayerAttributeSlider(14, "Kesadaran menyerang");
        addPlayerAttributeSlider(15, "Kesadaran bertahan");
        addPlayerAttributeSlider(16, "Kesadaran kiper");
        addPlayerAttributeSlider(17, "Dribbling");
        addPlayerAttributeSlider(18, "Ball control");
        addPlayerAttributeSlider(19, "Tight possession");
        addPlayerAttributeSlider(20, "Finishing");
        addPlayerAttributeSlider(21, "Low pass");
        addPlayerAttributeSlider(22, "Lofted pass");
        addPlayerAttributeSlider(23, "Heading");
        addPlayerAttributeSlider(24, "Tackling");
        addPlayerAttributeSlider(25, "Aggression");
        addPlayerAttributeSlider(26, "Defensive engagement");
        addPlayerAttributeSlider(27, "Set piece taking");
        addPlayerAttributeSlider(28, "Curl");
        addPlayerAttributeSlider(29, "GK catching");
        addPlayerAttributeSlider(30, "GK parrying");
        addPlayerAttributeSlider(31, "GK reflexes");
        addPlayerAttributeSlider(32, "GK reach");
        addPlayerAttributeSlider(34, "Speed");
        addPlayerAttributeSlider(35, "Physical contact");
        addPlayerAttributeSlider(36, "Balance");
        addPlayerAttributeSlider(37, "Kicking power");
        addPlayerAttributeSlider(38, "Acceleration");
        addPlayerAttributeSlider(39, "Jumping");
        addPlayerAttributeSlider(40, "Stamina");
        editorPanel.addView(text("ADDITIONAL SKILL (MAKS. 5)", 12, 0xff8e9cff, true));
        ArrayList<String> skillNames = new ArrayList<>();
        skillNames.add("Kosong");
        for (int id = 1; id <= SkillCatalog.count(); id++) skillNames.add(id + " · " + SkillCatalog.name(id));
        for (int slot = 0; slot < skillPickers.length; slot++) {
            Spinner skill = new Spinner(this);
            skill.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, skillNames));
            skillPickers[slot] = skill;
            final int slotIndex = slot;
            skill.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                    if (loadingEditorFields || workspace == null || playerPicker.getSelectedItemPosition() < 0
                            || position != skillPickers[slotIndex].getSelectedItemPosition()) return;
                    try {
                        int playerIndex = playerPicker.getSelectedItemPosition();
                        int[] currentSkills = workspace.additionalSkills(playerIndex);
                        int currentId = slotIndex < currentSkills.length ? currentSkills[slotIndex] : 0;
                        if (currentId == position) return;
                        workspace.setAdditionalSkillSlot(playerIndex, slotIndex, position);
                        updateDirtyLabel();
                        loadPlayerInputs(playerIndex);
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, label(e.getMessage()), Toast.LENGTH_SHORT).show();
                        loadPlayerInputs(playerPicker.getSelectedItemPosition());
                    }
                }
                @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
            });
            addEditorView(skill, 3);
        }
        editorPanel.addView(text("SKILL BAWAAN", 12, 0xff8e9cff, true));
        nativeSkillSearch = editorTextInput("Cari skill bawaan");
        nativeSkillsPanel = new LinearLayout(this);
        nativeSkillsPanel.setOrientation(LinearLayout.VERTICAL);
        addEditorView(nativeSkillsPanel, 5);
        nativeSkillSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                nativeSkillQuery = s.toString();
                renderNativeSkills(playerPicker.getSelectedItemPosition());
            }
            @Override public void afterTextChanged(Editable e) {}
        });
        playerPicker.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) { loadPlayerInputs(position); }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });
        if (!playerLabels.isEmpty()) {
            loadPlayerInputs(0);
        } else {
            editorPanel.addView(text("Tidak ada pemain tersisa di save ini.", 12, muted, false));
        }

        editorPanel.addView(text("KEUANGAN", 12, 0xff8e9cff, true));
        budgetInput = editorInput("Budget klub (€)");
        walletInput = editorInput("Saldo pelatih (€)");
        Button applyMoney = button("Terapkan keuangan");
        applyMoney.setOnClickListener(v -> {
            try {
                workspace.setFinanceBudget(parseEdit(budgetInput));
                workspace.setCoachWallet(parseEdit(walletInput));
                updateDirtyLabel();
                Toast.makeText(this, "Keuangan tersimpan sementara.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
        });
        addEditorView(applyMoney, 8);

        editorPanel.addView(text("PELATIH", 12, 0xff8e9cff, true));
        coachNameInput = editorTextInput("Nama pelatih");
        coachNameInput.setText(workspace.coachName() == null ? "" : workspace.coachName());
        Button applyCoach = button("Terapkan nama pelatih");
        applyCoach.setOnClickListener(v -> {
            try { workspace.setCoachName(coachNameInput.getText().toString()); updateDirtyLabel(); }
            catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
        });
        addEditorView(applyCoach, 8);
        addCoachAttribute("coaching", "Melatih");
        addCoachAttribute("negotiation", "Negosiasi");
        addCoachAttribute("youth", "Pemuda");
        addCoachAttribute("management", "Manajemen");
        Button export = button("Ekspor sebagai file .imlsave baru");
        export.setOnClickListener(v -> createSaveDocument());
        addEditorView(export, 14);
        TextView note = text("Belum diekspor", 12, muted, false);
        note.setTag("dirty-label");
        addEditorView(note, 6);
    }

    private EditText editorInput(String hint) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(muted);
        e.setHint(hint);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        addEditorView(e, 3);
        return e;
    }

    private EditText editorTextInput(String hint) {
        EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(muted);
        e.setHint(hint);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        addEditorView(e, 3);
        return e;
    }

    private void addCoachAttribute(String key, String title) throws Exception {
        TextView label = text(title + ": " + workspace.coachAttribute(key), 12, muted, false);
        addEditorView(label, 8);
        SeekBar bar = new SeekBar(this);
        bar.setMax(90);
        bar.setProgress(workspace.coachAttribute(key));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int value, boolean fromUser) {
                label.setText(title + ": " + value);
                if (fromUser) {
                    try { workspace.setCoachAttribute(key, value); updateDirtyLabel(); }
                    catch (Exception e) { Toast.makeText(MainActivity.this, label(e.getMessage()), Toast.LENGTH_SHORT).show(); }
                }
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        addEditorView(bar, 0);
    }

    private void addEditorView(View v, int top) {
        LinearLayout.LayoutParams p = params();
        p.topMargin = dp(top);
        editorPanel.addView(v, p);
    }

    private void confirmRemovePlayer() {
        int index = playerPicker.getSelectedItemPosition();
        if (index < 0 || workspace == null) return;
        String name;
        String cardId;
        try {
            cardId = workspace.playerCardId(index);
            name = workspace.playerName(index);
        } catch (Exception e) {
            Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Hapus pemain")
                .setMessage("Hapus " + name + " dari save? Kamu bisa memilih apakah record dunia dan relasi keuangan ikut dihapus. Perubahan baru berlaku setelah ekspor.")
                .setPositiveButton("Hapus termasuk data dunia", (dialog, which) -> removePlayerNow(index, cardId, false))
                .setNeutralButton("Hapus, pertahankan data dunia", (dialog, which) -> removePlayerNow(index, cardId, true))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void removePlayerNow(int index, String cardId, boolean keepWorld) {
        try {
            workspace.removePlayer(index, keepWorld);
            SharedPreferences.Editor prefs = getSharedPreferences("keeyx_card_overrides", MODE_PRIVATE).edit();
            prefs.remove("type_" + cardId).remove("name_" + cardId).remove("avatar_" + cardId).apply();
            File avatar = new File(new File(getFilesDir(), "avatars"), avatarFileName(cardId));
            if (avatar.exists()) avatar.delete();
            buildEditorPanel();
            renderWorldSummary();
            renderHistorySummary();
            renderSquadEditor();
            renderDuplicatePanel();
            updateDirtyLabel();
            Toast.makeText(this, "Pemain dihapus dari perubahan sementara. Ekspor untuk menerapkan.", Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Gagal menghapus pemain: " + label(e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void choosePlayerAvatar() {
        try {
            int index = playerPicker.getSelectedItemPosition();
            if (index < 0) return;
            pendingAvatarCardId = workspace.playerCardId(index);
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");
            startActivityForResult(i, PICK_AVATAR);
        } catch (Exception e) {
            Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void savePlayerAvatar(Uri uri) {
        if (pendingAvatarCardId == null) return;
        try {
            File dir = new File(getFilesDir(), "avatars");
            if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("Folder foto tidak dapat dibuat.");
            File target = new File(dir, avatarFileName(pendingAvatarCardId));
            try (InputStream in = getContentResolver().openInputStream(uri);
                 java.io.FileOutputStream out = new java.io.FileOutputStream(target, false)) {
                if (in == null) throw new IllegalStateException("Foto tidak dapat dibuka.");
                byte[] buffer = new byte[32768];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            }
            getSharedPreferences("keeyx_card_overrides", MODE_PRIVATE).edit()
                    .putString("avatar_" + pendingAvatarCardId, target.getName()).apply();
            displayPlayerAvatar(pendingAvatarCardId);
            Toast.makeText(this, "Foto disimpan di perangkat, bukan di save.", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Gagal menyimpan foto: " + label(e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void clearPlayerAvatar() {
        try {
            int index = playerPicker.getSelectedItemPosition();
            if (index < 0) return;
            String cardId = workspace.playerCardId(index);
            File file = new File(new File(getFilesDir(), "avatars"), avatarFileName(cardId));
            if (file.exists()) file.delete();
            getSharedPreferences("keeyx_card_overrides", MODE_PRIVATE).edit().remove("avatar_" + cardId).apply();
            displayPlayerAvatar(cardId);
        } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
    }

    private void displayPlayerAvatar(String cardId) {
        if (playerAvatarPreview == null) return;
        File file = new File(new File(getFilesDir(), "avatars"), avatarFileName(cardId));
        if (file.isFile()) {
            android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
            android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
            int largest = Math.max(bounds.outWidth, bounds.outHeight);
            options.inSampleSize = largest > 512 ? Math.max(1, largest / 256) : 1;
            android.graphics.Bitmap bitmap = BitmapFactory.decodeFile(file.getAbsolutePath(), options);
            if (bitmap != null) {
                playerAvatarPreview.setImageBitmap(bitmap);
                return;
            }
        }
        playerAvatarPreview.setImageDrawable(null);
    }

    private String avatarFileName(String cardId) {
        return (cardId == null ? "unknown" : cardId.replaceAll("[^A-Za-z0-9_-]", "_")) + ".img";
    }

    private int styleIndex(int[] ids, int value) {
        for (int i = 0; i < ids.length; i++) if (ids[i] == value) return i;
        return 0;
    }

    private void loadPlayerInputs(int index) {
        try {
            loadingEditorFields = true;
            Json.Obj player = workspace.player(index);
            String cardId = workspace.playerCardId(index);
            customPlayerNameInput.setText(getSharedPreferences("keeyx_card_overrides", MODE_PRIVATE).getString("name_" + cardId, ""));
            displayPlayerAvatar(cardId);
            goalInput.setText(String.valueOf(jsonNumber(player.get("goal"))));
            assistInput.setText(String.valueOf(jsonNumber(player.get("assist"))));
            gamesInput.setText(String.valueOf(jsonNumber(player.get("games"))));
            ageInput.setText(String.valueOf(workspace.playerAge(index)));
            formInput.setText(String.valueOf(workspace.playerParameter(index, 33)));
            try {
                heightInput.setText(String.valueOf(workspace.playerHeight(index)));
                weightInput.setText(String.valueOf(workspace.playerWeight(index)));
                footPicker.setSelection(workspace.playerFoot(index));
            } catch (Exception missingBody) {
                heightInput.setText("170"); weightInput.setText("70"); footPicker.setSelection(0);
            }
            try {
                attackStylePicker.setSelection(styleIndex(attackStyleIds, workspace.playerPlayStyle(index, 0)));
                defenceStylePicker.setSelection(styleIndex(defenceStyleIds, workspace.playerPlayStyle(index, 1)));
            } catch (Exception ignoredStyle) {
                attackStylePicker.setSelection(0);
                defenceStylePicker.setSelection(0);
            }
            try {
                caInput.setText(String.valueOf(workspace.playerCa(index)));
                paInput.setText(String.valueOf(workspace.playerPa(index)));
            } catch (Exception missingCa) {
                caInput.setText("180");
                paInput.setText("180");
            }
            try {
                wageInput.setText(String.valueOf(workspace.playerWage(index)));
                contractInput.setText(String.valueOf(workspace.playerContractUntil(index)));
                applyContractButton.setEnabled(workspace.hasPlayerContract(index));
            } catch (Exception missingContract) {
                wageInput.setText("0");
                contractInput.setText("0");
                applyContractButton.setEnabled(false);
            }
            try {
                shirtInput.setText(String.valueOf(workspace.playerJerseyNumber(index)));
                applyShirtButton.setEnabled(true);
            } catch (Exception missingShirt) {
                shirtInput.setText("");
                applyShirtButton.setEnabled(false);
            }
            refreshCardType(index);
            int nationId = workspace.playerNationId(index);
            for (int n = 0; n < nationOptions.length; n++) if (nationOptions[n].id == nationId) { nationPicker.setSelection(n); break; }
            int[] skills = workspace.additionalSkills(index);
            for (int slot = 0; slot < skillPickers.length; slot++) {
                skillPickers[slot].setSelection(slot < skills.length ? skills[slot] : 0);
            }
            Json.Arr parameters = player.arr("parameters");
            if (parameters != null && parameters.size() > 0) {
                primaryPositionPicker.setSelection((int) jsonNumber(parameters.get(0)));
                for (Map.Entry<Integer, SeekBar> entry : playerAttributeBars.entrySet()) {
                    int slot = entry.getKey();
                    if (slot < parameters.size()) entry.getValue().setProgress((int) jsonNumber(parameters.get(slot)));
                }
            }
        } catch (Exception e) {
            goalInput.setText("0"); assistInput.setText("0"); gamesInput.setText("0"); ageInput.setText("16"); formInput.setText("3");
            heightInput.setText("170"); weightInput.setText("70"); footPicker.setSelection(0);
            caInput.setText("180"); paInput.setText("180"); wageInput.setText("0"); contractInput.setText("0");
            applyContractButton.setEnabled(false);
        } finally {
            loadingEditorFields = false;
        }
        renderNativeSkills(index);
    }

    private void renderNativeSkills(int playerIndex) {
        if (nativeSkillsPanel == null || workspace == null || playerIndex < 0) return;
        nativeSkillsPanel.removeAllViews();
        try {
            java.util.Set<String> selected = workspace.nativeSkills(playerIndex);
            String q = nativeSkillQuery == null ? "" : nativeSkillQuery.trim().toLowerCase(Locale.ROOT);
            int shown = 0;
            for (NativeSkillCatalog.Skill skill : NativeSkillCatalog.all()) {
                String hay = (skill.label + " " + skill.key).toLowerCase(Locale.ROOT);
                if (!q.isEmpty() && !hay.contains(q)) continue;
                boolean active = selected.contains(skill.key);
                String status = skill.flag < 0 ? " · belum ada flag" : (skill.confirmed ? " · terverifikasi" : " · dugaan");
                Button b = button((active ? "✓  " : "+  ") + skill.label + status);
                b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                b.setOnClickListener(v -> {
                    try {
                        workspace.setNativeSkill(playerIndex, skill.key, !active);
                        updateDirtyLabel();
                        renderNativeSkills(playerIndex);
                    } catch (Exception e) {
                        Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show();
                    }
                });
                addEditorViewTo(nativeSkillsPanel, b, 3);
                shown++;
            }
            if (shown == 0) nativeSkillsPanel.addView(text("Tidak ada skill yang cocok.", 12, muted, false));
        } catch (Exception e) {
            nativeSkillsPanel.addView(text(label(e.getMessage()), 12, muted, false));
        }
    }

    private void addEditorViewTo(LinearLayout target, View view, int top) {
        LinearLayout.LayoutParams p = params();
        p.topMargin = dp(top);
        target.addView(view, p);
    }

    private void refreshCardType(int playerIndex) {
        if (workspace == null || cardTypePicker == null || playerIndex < 0) return;
        try {
            String cardId = workspace.playerCardId(playerIndex);
            String override = getSharedPreferences("keeyx_card_overrides", MODE_PRIVATE).getString("type_" + cardId, "");
            CardCatalog.Card card = CardCatalog.get(cardId);
            String automatic = card != null ? card.label : guessCardType(cardId);
            int selected = 0;
            if (!override.isEmpty()) {
                String[] options = {"Otomatis", "Standard", "Big Time", "Epic", "Highlight", "Show Time", "Trending", "Legend"};
                for (int i = 1; i < options.length; i++) if (options[i].equals(override)) selected = i;
            }
            cardTypePicker.setSelection(selected);
            String current = override.isEmpty() ? (automatic == null ? "Tidak diketahui" : automatic + " (otomatis)") : override + " (manual)";
            cardTypeStatus.setText("Tipe kartu: " + current);
        } catch (Exception ignored) {}
    }

    private String guessCardType(String cardId) {
        if (cardId == null) return null;
        if (cardId.length() <= 7) return "Standard";
        if (cardId.length() >= 14) {
            if (cardId.startsWith("89")) return "Big Time";
            if (cardId.startsWith("88")) return "Epic";
            if (cardId.startsWith("105")) return "Highlight";
            if (cardId.startsWith("106")) return "Show Time";
            if (cardId.startsWith("52")) return "Trending";
        }
        return null;
    }

    private void addPlayerAttributeSlider(int slot, String title) {
        TextView label = text(title + ": 0", 12, muted, false);
        addEditorView(label, 7);
        SeekBar bar = new SeekBar(this);
        bar.setMax(slot >= 1 && slot <= 13 ? 2 : 99);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int value, boolean fromUser) {
                label.setText(title + ": " + value);
                if (fromUser && !loadingEditorFields && workspace != null && playerPicker.getSelectedItemPosition() >= 0) {
                    try {
                        workspace.setPlayerParameter(playerPicker.getSelectedItemPosition(), slot, value);
                        updateDirtyLabel();
                    } catch (Exception e) {
                        Toast.makeText(MainActivity.this, label(e.getMessage()), Toast.LENGTH_SHORT).show();
                    }
                }
            }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        playerAttributeBars.put(slot, bar);
        addEditorView(bar, 0);
    }

    private double jsonNumber(Object value) {
        if (value instanceof Json.Num) return ((Json.Num) value).d();
        if (value instanceof Number) return ((Number) value).doubleValue();
        return 0;
    }

    private double parseEdit(EditText e) {
        String v = e.getText().toString().trim();
        if (v.isEmpty()) return 0;
        return Double.parseDouble(v);
    }

    private int parseIntegerEdit(EditText e) {
        double value = parseEdit(e);
        if (!Double.isFinite(value) || value != Math.rint(value)) throw new IllegalArgumentException("Masukkan bilangan bulat.");
        return (int) value;
    }

    private void updateDirtyLabel() {
        for (int i = 0; i < editorPanel.getChildCount(); i++) {
            View v = editorPanel.getChildAt(i);
            if (v.getTag() != null && "dirty-label".equals(v.getTag())) {
                ((TextView) v).setText(workspace.isDirty()
                        ? "Ada perubahan tertunda — file asli belum diubah."
                        : (exportedChanges ? "Perubahan terakhir sudah diekspor ke file baru." : "Belum ada perubahan."));
            }
        }
    }

    private void createSaveDocument() {
        try {
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/octet-stream");
            i.putExtra(Intent.EXTRA_TITLE, "KeeyX-Edited.imlsave");
            startActivityForResult(i, CREATE_SAVE);
        } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
    }

    private void exportSave(Uri uri) {
        try (java.io.OutputStream out = getContentResolver().openOutputStream(uri, "w")) {
            if (out == null) throw new IllegalStateException("Lokasi ekspor tidak dapat dibuka.");
            out.write(workspace.export());
            out.flush();
            workspace.markExported();
            exportedChanges = true;
            Toast.makeText(this, "File baru berhasil diekspor. Save asli tetap aman.", Toast.LENGTH_LONG).show();
            updateDirtyLabel();
        } catch (Exception e) {
            Toast.makeText(this, "Ekspor gagal: " + label(e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void restorePlaybackState() {
        if (playbackService == null || player == null) return;
        playerId = playbackService.currentId();
        String key = playbackService.currentKey();
        current = -1;
        for (int i = 0; i < tracks.size(); i++) if (tracks.get(i).key.equals(key)) { current = i; break; }
        if (shuffleEnabled && current >= 0) shufflePlayed.add(current);
        prepared = playbackService.isReady();
        isPlaying = playbackService.isPlaying();
        durationMs = playbackService.durationMs();
        if (current >= 0) {
            audioStatus.setText((isPlaying ? tr("Memutar: ", "Playing: ") : tr("Dijeda: ", "Paused: ")) + tracks.get(current).name);
            if (durationMs > 0) seek.setProgress(Math.max(0, Math.min(1000, playbackService.positionMs() * 1000 / durationMs)));
        }
    }

    private void addTrack(Uri uri) {
        try {
            if (player == null) throw new IllegalStateException("Layanan musik sedang disiapkan.");
            String name = displayName(uri);
            String key = "track_" + System.nanoTime();
            File dir = new File(getFilesDir(), "music");
            if (!dir.exists() && !dir.mkdirs()) throw new IllegalStateException("Folder musik privat tidak dapat dibuat.");
            File copy = new File(dir, key + ".audio");
            try (InputStream in = getContentResolver().openInputStream(uri);
                 FileOutputStream out = new FileOutputStream(copy, false)) {
                if (in == null) throw new IllegalStateException("File audio tidak dapat dibuka.");
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            }
            long size = copy.length();
            if (size == 0) throw new IllegalArgumentException("File audio kosong.");
            if (!player.copy(key, copy.getAbsolutePath(), size)) throw new IllegalStateException("File audio gagal disiapkan.");
            tracks.add(new Track(name, key, size));
            persistPlaylist();
        } catch (Exception e) {
            Toast.makeText(this, tr("Gagal menambahkan lagu: ", "Could not add track: ") + label(e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void showMiniPlayer() {
        if (miniPlayerDialog != null && miniPlayerDialog.isShowing()) return;
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(18), dp(14), dp(18), dp(14));
        miniPlayerTitle = text(current >= 0 && current < tracks.size() ? tracks.get(current).name
                : tr("Belum ada lagu dipilih", "No track selected"), 16, Color.WHITE, true);
        panel.addView(miniPlayerTitle);
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        Button prev = button("⏮");
        miniPlayerPlay = button(isPlaying ? tr("Jeda", "Pause") : tr("Putar", "Play"));
        Button next = button("⏭");
        prev.setOnClickListener(v -> { previous(); refreshMiniPlayer(); });
        miniPlayerPlay.setOnClickListener(v -> { togglePlayback(); refreshMiniPlayer(); });
        next.setOnClickListener(v -> { next(); refreshMiniPlayer(); });
        controls.addView(prev, new LinearLayout.LayoutParams(0, dp(48), 1));
        controls.addView(miniPlayerPlay, new LinearLayout.LayoutParams(0, dp(48), 2));
        controls.addView(next, new LinearLayout.LayoutParams(0, dp(48), 1));
        LinearLayout.LayoutParams cp = params(); cp.topMargin = dp(12);
        panel.addView(controls, cp);
        miniPlayerSeek = new SeekBar(this);
        miniPlayerSeek.setMax(1000);
        miniPlayerSeek.setProgress(seek == null ? 0 : seek.getProgress());
        miniPlayerSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int progress, boolean fromUser) {}
            @Override public void onStartTrackingTouch(SeekBar b) { miniDragging = true; }
            @Override public void onStopTrackingTouch(SeekBar b) {
                miniDragging = false;
                if (current >= 0 && prepared && player != null) player.seek(playerId, b.getProgress() * durationMs / 1000);
            }
        });
        panel.addView(miniPlayerSeek);
        miniPlayerDialog = new AlertDialog.Builder(this)
                .setTitle("KeeyX Music")
                .setView(panel)
                .setNegativeButton(tr("Tutup", "Close"), (d, w) -> d.dismiss())
                .create();
        miniPlayerDialog.setOnDismissListener(d -> {
            miniPlayerDialog = null;
            miniPlayerTitle = null;
            miniPlayerPlay = null;
            miniPlayerSeek = null;
            miniDragging = false;
        });
        miniPlayerDialog.show();
    }

    private void refreshMiniPlayer() {
        if (miniPlayerDialog == null || !miniPlayerDialog.isShowing()) return;
        if (miniPlayerTitle != null) {
            miniPlayerTitle.setText(current >= 0 && current < tracks.size()
                    ? tracks.get(current).name : tr("Belum ada lagu dipilih", "No track selected"));
        }
        if (miniPlayerPlay != null) miniPlayerPlay.setText(isPlaying ? tr("Jeda", "Pause") : tr("Putar", "Play"));
        if (miniPlayerSeek != null && !miniDragging && durationMs > 0 && player != null) {
            miniPlayerSeek.setProgress(Math.max(0, Math.min(1000, player.positionMs() * 1000 / durationMs)));
        }
    }

    private void togglePlayback() {
        if (current < 0) {
            if (tracks.isEmpty()) { chooseAudio(); return; }
            openTrack(0, true);
        } else if (!prepared) {
            openTrack(current, true);
        } else if (prepared) {
            // NativePlayer exposes pause/play commands keyed to the active media session.
            if (player == null) return;
            if (isPlaying) {
                player.pause(playerId);
                isPlaying = false;
                if (playbackService != null) playbackService.demoteFromForeground();
                audioStatus.setText(tr("Dijeda: ", "Paused: ") + tracks.get(current).name);
            } else {
                if (playbackService != null) playbackService.promoteToForeground();
                player.play(playerId);
                isPlaying = true;
            }
        }
        refreshMiniPlayer();
    }

    private boolean isPlaying;

    private void openTrack(int index, boolean autoPlay) {
        if (index < 0 || index >= tracks.size()) return;
        current = index;
        if (shuffleEnabled) shufflePlayed.add(index);
        prepared = false;
        isPlaying = false;
        durationMs = 0;
        seek.setProgress(0);
        playerId++;
        Track t = tracks.get(index);
        audioStatus.setText(tr("Memuat: ", "Loading: ") + t.name);
        if (player == null || playbackService == null) {
            Toast.makeText(this, "Layanan musik sedang disiapkan.", Toast.LENGTH_SHORT).show();
            return;
        }
        playbackService.setTrackTitle(t.name);
        playbackService.setAutoPlayOnPrepared(autoPlay);
        if (autoPlay) playbackService.promoteToForeground();
        player.open(playerId, t.key);
        playWhenReady = autoPlay;
        refreshPlaylist();
        refreshMiniPlayer();
    }

    private boolean playWhenReady;

    private void next() {
        if (tracks.isEmpty()) return;
        int n;
        if (shuffleEnabled) {
            ArrayList<Integer> candidates = new ArrayList<>();
            for (int i = 0; i < tracks.size(); i++) if (!shufflePlayed.contains(i)) candidates.add(i);
            if (candidates.isEmpty()) {
                if (!repeatEnabled) {
                    isPlaying = false;
                    prepared = false;
                    if (player != null) player.stop();
                    if (playbackService != null) playbackService.demoteFromForeground();
                    audioStatus.setText(tr("Playlist acak selesai.", "Shuffle playlist finished."));
                    return;
                }
                shufflePlayed.clear();
                for (int i = 0; i < tracks.size(); i++) candidates.add(i);
                if (current >= 0 && candidates.size() > 1) candidates.remove(Integer.valueOf(current));
            }
            if (candidates.isEmpty()) return;
            n = candidates.get((int) (Math.random() * candidates.size()));
        } else {
            n = current < 0 ? 0 : (current + 1) % tracks.size();
        }
        openTrack(n, true);
    }

    private void clearPlaylist() {
        if (tracks.isEmpty()) return;
        if (playbackService != null) playbackService.cancelAutoPlay();
        if (player != null) player.stop();
        if (playbackService != null) playbackService.demoteFromForeground();
        File dir = new File(getFilesDir(), "music");
        for (Track t : tracks) {
            if (player != null) player.deleteTrack(t.key);
            new File(dir, t.key + ".audio").delete();
        }
        tracks.clear();
        shufflePlayed.clear();
        current = -1;
        prepared = false;
        isPlaying = false;
        persistPlaylist();
        refreshPlaylist();
        refreshMiniPlayer();
        audioStatus.setText(tr("Playlist dibersihkan.", "Playlist cleared."));
    }

    private void persistAudioModes() {
        getSharedPreferences("keeyx_audio", MODE_PRIVATE).edit()
                .putBoolean("shuffle", shuffleEnabled)
                .putBoolean("repeat", repeatEnabled)
                .apply();
    }

    private void showSleepTimer() {
        String[] choices = {tr("15 menit", "15 minutes"), tr("30 menit", "30 minutes"), tr("60 menit", "60 minutes"), tr("Batalkan timer", "Cancel timer")};
        new AlertDialog.Builder(this)
                .setTitle("Timer tidur")
                .setItems(choices, (dialog, which) -> {
                    if (playbackService == null) {
                        Toast.makeText(this, "Layanan musik belum siap.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (which == 3) {
                        playbackService.cancelSleepTimer();
                        Toast.makeText(this, tr("Timer dibatalkan.", "Timer cancelled."), Toast.LENGTH_SHORT).show();
                    } else {
                        long minutes = which == 0 ? 15 : which == 1 ? 30 : 60;
                        playbackService.setSleepTimer(minutes * 60_000L);
                        Toast.makeText(this, tr("Musik dijeda dalam ", "Playback pauses in ") + minutes + tr(" menit.", " minutes."), Toast.LENGTH_SHORT).show();
                    }
                }).show();
    }

    private void previous() {
        if (tracks.isEmpty()) return;
        int n = current <= 0 ? tracks.size() - 1 : current - 1;
        openTrack(n, true);
    }

    private void refreshPlaylist() {
        if (playlist == null) return;
        playlist.removeAllViews();
        for (int i = 0; i < tracks.size(); i++) {
            final int ix = i;
            Track t = tracks.get(i);
            LinearLayout line = new LinearLayout(this);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams lp = params();
            lp.topMargin = dp(4);
            playlist.addView(line, lp);
            Button row = button((i == current ? "▶  " : "") + (i + 1) + ". " + t.name);
            row.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            row.setOnClickListener(v -> openTrack(ix, true));
            line.addView(row, new LinearLayout.LayoutParams(0, dp(48), 1));
            Button remove = button("Hapus");
            remove.setOnClickListener(v -> removeTrack(ix));
            line.addView(remove, new LinearLayout.LayoutParams(dp(76), dp(48)));
        }
        if (tracks.isEmpty()) playlist.addView(text(tr("Playlist masih kosong.", "Playlist is empty."), 12, muted, false));
    }

    private void removeTrack(int index) {
        if (index < 0 || index >= tracks.size()) return;
        Track t = tracks.get(index);
        if (index == current) {
            if (playbackService != null) playbackService.cancelAutoPlay();
            if (player != null) player.stop();
            if (playbackService != null) playbackService.demoteFromForeground();
            current = -1;
            prepared = false;
            isPlaying = false;
            audioStatus.setText(tr("Lagu dihapus dari playlist.", "Track removed from playlist."));
        } else if (index < current) current--;
        if (player != null) player.deleteTrack(t.key);
        new File(new File(getFilesDir(), "music"), t.key + ".audio").delete();
        tracks.remove(index);
        Set<Integer> shifted = new HashSet<>();
        for (int played : shufflePlayed) {
            if (played < index) shifted.add(played);
            else if (played > index) shifted.add(played - 1);
        }
        shufflePlayed.clear();
        shufflePlayed.addAll(shifted);
        persistPlaylist();
        refreshPlaylist();
        refreshMiniPlayer();
    }

    private void restorePlaylist() {
        tracks.clear();
        shufflePlayed.clear();
        SharedPreferences prefs = getSharedPreferences("keeyx_audio", MODE_PRIVATE);
        String raw = prefs.getString("playlist", "[]");
        shuffleEnabled = prefs.getBoolean("shuffle", false);
        repeatEnabled = prefs.getBoolean("repeat", false);
        if (shuffleButton != null) shuffleButton.setText(tr("Acak: ", "Shuffle: ") + (shuffleEnabled ? tr("aktif", "on") : tr("mati", "off")));
        if (repeatButton != null) repeatButton.setText(tr("Ulang: ", "Repeat: ") + (repeatEnabled ? tr("aktif", "on") : tr("mati", "off")));
        try {
            JSONArray a = new JSONArray(raw);
            File dir = new File(getFilesDir(), "music");
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                String key = o.getString("key");
                String name = o.getString("name");
                File f = new File(dir, key + ".audio");
                if (!f.isFile() || f.length() == 0) continue;
                if (player.copy(key, f.getAbsolutePath(), f.length())) tracks.add(new Track(name, key, f.length()));
            }
            persistPlaylist();
        } catch (Exception e) {
            prefs.edit().putString("playlist", "[]").apply();
        }
    }

    private void persistPlaylist() {
        JSONArray a = new JSONArray();
        try {
            for (Track t : tracks) {
                JSONObject o = new JSONObject();
                o.put("key", t.key);
                o.put("name", t.name);
                a.put(o);
            }
            getSharedPreferences("keeyx_audio", MODE_PRIVATE).edit().putString("playlist", a.toString()).apply();
        } catch (Exception ignored) {}
    }

    private void renderHistorySummary() {
        if (historyPanel == null || workspace == null) return;
        historyPanel.removeAllViews();
        java.util.List<SaveWorkspace.HistorySummary> histories = workspace.historySummaries();
        if (histories.isEmpty()) {
            historyPanel.addView(text("Tidak ada riwayat liga/karier yang tersimpan.", 12, muted, false));
        } else {
            for (SaveWorkspace.HistorySummary h : histories) {
                historyPanel.addView(section(h.label, h.entries + " entri · " + h.key));
            }
        }
        try {
            java.util.List<SaveWorkspace.HonorSeason> honors = workspace.honorSeasons();
            if (!honors.isEmpty()) {
                historyPanel.addView(section("Edit trofi & penghargaan", "Ubah tiga kategori yang tersimpan langsung pada data musim."));
                for (SaveWorkspace.HonorSeason season : honors) {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.VERTICAL);
                    row.setPadding(dp(8), dp(6), dp(8), dp(6));
                    row.setBackgroundColor(panel);
                    row.addView(text("Musim " + season.season, 13, Color.WHITE, true));
                    LinearLayout actions = new LinearLayout(this);
                    actions.setGravity(Gravity.CENTER_VERTICAL);
                    Button league = button((season.leagueChampion ? "✓ " : "") + "Juara Liga");
                    league.setOnClickListener(v -> toggleHonorFromUi(season.season, "league"));
                    Button scorer = button((season.topScorer ? "✓ " : "") + "Top Skor");
                    scorer.setOnClickListener(v -> toggleHonorFromUi(season.season, "scorer"));
                    Button top4 = button((season.topFour ? "✓ " : "") + "Empat Besar");
                    top4.setOnClickListener(v -> toggleHonorFromUi(season.season, "top4"));
                    actions.addView(league, new LinearLayout.LayoutParams(0, dp(42), 1));
                    actions.addView(scorer, new LinearLayout.LayoutParams(0, dp(42), 1));
                    actions.addView(top4, new LinearLayout.LayoutParams(0, dp(42), 1));
                    row.addView(actions);
                    LinearLayout.LayoutParams rowParams = params();
                    rowParams.topMargin = dp(6);
                    historyPanel.addView(row, rowParams);
                }
            }
        } catch (Exception e) {
            historyPanel.addView(text("Data trofi tidak dapat dibaca: " + label(e.getMessage()), 11, muted, false));
        }
        SaveWorkspace.ArchiveReport report = workspace.archiveReport();
        historyPanel.addView(section("Pembersihan arsip", report.count + " item lama terdeteksi"));
        Button clean = button("Bersihkan riwayat lama");
        clean.setOnClickListener(v -> confirmCleanArchive());
        historyPanel.addView(clean);
        historyPanel.addView(section("Kompres save", "Pilih preset untuk mengurangi ukuran save. Preset Micro/Maks dapat menghapus detail liga dunia yang tidak dipakai."));
        Spinner compactPreset = new Spinner(this);
        String[] presetLabels = {"Ringan — simpan banyak data", "Mini — ringkas, simpan 2 musim", "Micro — hapus data detail tak terpakai", "Maks — kompres paling besar"};
        String[] presetValues = {"ringan", "mini", "micro", "maks"};
        compactPreset.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, presetLabels));
        historyPanel.addView(compactPreset);
        Button compact = button("Buat cadangan lalu kompres");
        compact.setOnClickListener(v -> confirmCompactSave(presetValues[compactPreset.getSelectedItemPosition()]));
        historyPanel.addView(compact);
    }

    private void toggleHonorFromUi(String season, String kind) {
        if (workspace == null) return;
        try {
            workspace.toggleHonor(season, kind);
            updateDirtyLabel();
            renderHistorySummary();
            Toast.makeText(this, "Trofi musim " + season + " diperbarui", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Gagal mengubah trofi: " + label(e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void confirmCompactSave(String preset) {
        if (workspace == null) return;
        String description;
        if ("ringan".equals(preset)) description = "Riwayat liga tidak dihapus; rating disimpan untuk 4 musim terbaru. Data dunia, berita, dan telemetri dipertahankan.";
        else if ("mini".equals(preset)) description = "Simpan 2 riwayat musim terbaru dan rating 1 musim terbaru per kompetisi. Data dunia, berita, dan telemetri dipertahankan.";
        else if ("micro".equals(preset)) description = "Simpan 2 riwayat musim terbaru dan rating 1 musim terbaru untuk tim sendiri. Telemetri dan berita dihapus; liga dunia yang tidak dipakai ikut dihapus.";
        else description = "Hapus seluruh riwayat musim numerik; simpan rating 1 musim terbaru untuk tim sendiri. Telemetri, berita, dan liga dunia yang tidak dipakai dihapus.";
        new AlertDialog.Builder(this)
                .setTitle("Kompres save")
                .setMessage(description + "\\n\\nPemain, skuad, pelatih, keuangan, transfer aktif, trofi, dan data liga aktif dipertahankan. Aplikasi akan membuat cadangan lengkap terlebih dahulu.")
                .setPositiveButton("Pilih lokasi cadangan", (dialog, which) -> createCompactBackupDocument(preset))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void createCompactBackupDocument(String preset) {
        pendingCompactPreset = preset;
        try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/octet-stream");
            intent.putExtra(Intent.EXTRA_TITLE, "KeeyX-Backup-before-compact.imlsave");
            startActivityForResult(intent, CREATE_COMPACT_BACKUP);
        } catch (Exception e) {
            pendingCompactPreset = null;
            Toast.makeText(this, "Tidak dapat membuat cadangan: " + label(e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void backupThenCompact(Uri uri) {
        String preset = pendingCompactPreset;
        pendingCompactPreset = null;
        if (preset == null || workspace == null) return;
        try {
            byte[] backup = workspace.export();
            try (java.io.OutputStream out = getContentResolver().openOutputStream(uri, "w")) {
                if (out == null) throw new IllegalStateException("Lokasi cadangan tidak dapat dibuka.");
                out.write(backup);
                out.flush();
            }
        } catch (Exception backupError) {
            Toast.makeText(this, "Kompresi tidak dijalankan karena cadangan gagal dibuat: "
                    + label(backupError.getMessage()), Toast.LENGTH_LONG).show();
            return;
        }
        try {
            SaveWorkspace.CompactResult result = workspace.compactSave(preset);
            renderHistorySummary();
            renderWorldSummary();
            updateDirtyLabel();
            String message = "Cadangan tersimpan. Dihapus: " + result.historiesRemoved + " riwayat, "
                    + result.ratingsRemoved + " rating, " + result.telemetryRemoved + " telemetri, "
                    + result.newsRemoved + " berita, " + result.worldsRemoved + " liga dunia. Ekspor hasil kompresi ke file baru.";
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        } catch (Exception compactError) {
            Toast.makeText(this, "Cadangan sudah tersimpan, tetapi kompresi gagal: "
                    + label(compactError.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void confirmCleanArchive() {
        if (workspace == null) return;
        SaveWorkspace.ArchiveReport report = workspace.archiveReport();
        if (report.count <= 0) {
            Toast.makeText(this, "Tidak ada riwayat lama yang aman untuk dibersihkan.", Toast.LENGTH_SHORT).show();
            return;
        }
        StringBuilder details = new StringBuilder();
        for (SaveWorkspace.ArchiveTarget target : report.targets) {
            if (details.length() > 0) details.append("\\n");
            details.append("• ").append(target.label).append(" — ").append(target.count).append(" item");
        }
        new AlertDialog.Builder(this)
                .setTitle("Cadangkan lalu bersihkan")
                .setMessage("Ditemukan " + report.count + " item arsip lama:\\n\\n" + details
                        + "\\n\\nData pemain, skuad, trofi, hasil musim, jadwal aktif, kontrak, dan keuangan tidak dibersihkan. "
                        + "Sebelum pembersihan, aplikasi akan membuat file cadangan baru. Setelah itu ekspor hasil bersih sebagai file terpisah.")
                .setPositiveButton("Pilih lokasi cadangan", (dialog, which) -> createArchiveBackupDocument())
                .setNegativeButton("Batal", null)
                .show();
    }

    private void createArchiveBackupDocument() {
        try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/octet-stream");
            intent.putExtra(Intent.EXTRA_TITLE, "KeeyX-Backup-before-clean.imlsave");
            startActivityForResult(intent, CREATE_ARCHIVE_BACKUP);
        } catch (Exception e) {
            Toast.makeText(this, "Tidak dapat membuat cadangan: " + label(e.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void backupThenCleanArchive(Uri uri) {
        try {
            byte[] backup = workspace.export();
            try (java.io.OutputStream out = getContentResolver().openOutputStream(uri, "w")) {
                if (out == null) throw new IllegalStateException("Lokasi cadangan tidak dapat dibuka.");
                out.write(backup);
                out.flush();
            }
        } catch (Exception backupError) {
            Toast.makeText(this, "Pembersihan tidak dijalankan karena cadangan gagal dibuat: "
                    + label(backupError.getMessage()), Toast.LENGTH_LONG).show();
            return;
        }
        try {
            int removed = workspace.cleanArchive();
            renderHistorySummary();
            renderWorldSummary();
            updateDirtyLabel();
            Toast.makeText(this, "Cadangan berhasil dibuat. " + removed
                    + " item arsip dibersihkan di memori. Ekspor hasil bersih ke file baru.", Toast.LENGTH_LONG).show();
        } catch (Exception cleanError) {
            Toast.makeText(this, "Cadangan sudah tersimpan, tetapi pembersihan gagal: "
                    + label(cleanError.getMessage()), Toast.LENGTH_LONG).show();
        }
    }

    private void renderRawJsonEditor() {
        if (rawJsonPanel == null || workspace == null) return;
        rawJsonPanel.removeAllViews();
        rawJsonPanel.addView(text("Editor ini dapat mengubah summary, metadata, atau tabel apa pun. JSON yang salah ditolak. Save asli tetap read-only; ekspor hanya ke file baru.", 11, muted, false));
        try {
            ArrayList<String> options = new ArrayList<>(workspace.jsonEditorOptions());
            Spinner selector = new Spinner(this);
            selector.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, options));
            rawJsonPanel.addView(selector);
            EditText jsonInput = new EditText(this);
            jsonInput.setSingleLine(false);
            jsonInput.setMinLines(8);
            jsonInput.setGravity(Gravity.TOP | Gravity.START);
            jsonInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            jsonInput.setTextColor(Color.WHITE);
            jsonInput.setHintTextColor(muted);
            jsonInput.setHint("JSON...");
            jsonInput.setPadding(dp(10), dp(10), dp(10), dp(10));
            jsonInput.setBackgroundColor(panel);
            LinearLayout.LayoutParams inputParams = params();
            inputParams.topMargin = dp(6);
            rawJsonPanel.addView(jsonInput, inputParams);
            Button load = button("Muat bagian JSON");
            load.setOnClickListener(v -> {
                try {
                    String value = workspace.readJsonEditorValue(String.valueOf(selector.getSelectedItem()));
                    if (value.length() > 1500000) {
                        Toast.makeText(this, "Bagian ini terlalu besar untuk dimuat ke editor teks.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    jsonInput.setText(value);
                } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
            });
            rawJsonPanel.addView(load);
            Button apply = button("Terapkan JSON");
            apply.setOnClickListener(v -> {
                try {
                    String selected = String.valueOf(selector.getSelectedItem());
                    String editedJson = jsonInput.getText().toString();
                    if (editedJson.length() > 1500000) throw new IllegalArgumentException("Bagian JSON terlalu besar untuk diterapkan lewat editor teks.");
                    workspace.applyJsonEditorValue(selected, editedJson);
                    buildEditorPanel();
                    renderWorldSummary();
                    renderHistorySummary();
                    renderTrainingEditor();
                    renderSquadEditor();
                    renderDuplicatePanel();
                    renderRawJsonEditor();
                    updateDirtyLabel();
                    Toast.makeText(this, "JSON diterapkan ke perubahan sementara. Ekspor file baru untuk menyimpan.", Toast.LENGTH_LONG).show();
                } catch (Exception e) {
                    Toast.makeText(this, "JSON tidak diterapkan: " + label(e.getMessage()), Toast.LENGTH_LONG).show();
                }
            });
            rawJsonPanel.addView(apply);
        } catch (Exception e) {
            rawJsonPanel.addView(text("Editor JSON tidak tersedia: " + label(e.getMessage()), 12, muted, false));
        }
    }

    private void renderDuplicatePanel() {
        if (duplicatePanel == null || workspace == null) return;
        duplicatePanel.removeAllViews();
        try {
            java.util.List<SaveWorkspace.DuplicatePlayerGroup> groups = workspace.duplicatePlayerGroups();
            if (groups.isEmpty()) {
                duplicatePanel.addView(text("Tidak ditemukan nama pemain ganda.", 12, muted, false));
                return;
            }
            int count = 0;
            StringBuilder names = new StringBuilder();
            for (SaveWorkspace.DuplicatePlayerGroup group : groups) {
                count += group.removeIndexes.size();
                if (names.length() > 0) names.append(", ");
                names.append(group.name);
                duplicatePanel.addView(section(group.name,
                        (group.removeIndexes.size() + 1) + " kartu · kartu dengan OVR tertinggi dipertahankan"));
            }
            duplicatePanel.addView(text(count + " kartu ganda ditemukan.", 12, muted, false));
            final int duplicateCount = count;
            final String duplicateNames = names.toString();
            Button dedupe = button("Hapus kartu ganda");
            dedupe.setOnClickListener(v -> confirmDedupePlayers(duplicateCount, duplicateNames));
            duplicatePanel.addView(dedupe);
        } catch (Exception e) {
            duplicatePanel.addView(text("Pemeriksaan gagal: " + label(e.getMessage()), 12, muted, false));
        }
    }

    private void confirmDedupePlayers(int count, String names) {
        new AlertDialog.Builder(this)
                .setTitle("Hapus kartu ganda")
                .setMessage("Hapus " + count + " kartu ganda untuk nama: " + names
                        + "? Kartu dengan OVR tertinggi dipertahankan. Data dunia, relasi keuangan, kondisi, dan skuad untuk kartu yang dihapus ikut dibersihkan. Perubahan hanya berlaku setelah ekspor.")
                .setPositiveButton("Hapus ganda", (dialog, which) -> {
                    try {
                        int removed = workspace.dedupePlayers();
                        buildEditorPanel();
                        renderWorldSummary();
                        renderHistorySummary();
                        renderTrainingEditor();
                        renderSquadEditor();
                        renderDuplicatePanel();
                        renderRawJsonEditor();
                        updateDirtyLabel();
                        Toast.makeText(this, removed + " kartu ganda dihapus dari perubahan sementara.", Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "Gagal menghapus kartu ganda: " + label(e.getMessage()), Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private int playerIndexForCard(String cardId) throws Exception {
        for (int i = 0; i < workspace.playerCount(); i++)
            if (cardId.equals(workspace.playerCardId(i))) return i;
        return -1;
    }

    private void renderSquadEditor() {
        if (squadPanel == null || workspace == null) return;
        squadPanel.removeAllViews();
        try {
            java.util.List<SaveWorkspace.FormationSlot> formationSlots = workspace.formationSlots();
            if (!formationSlots.isEmpty()) {
                squadPanel.addView(section("Posisi formasi", "Atur koordinat pemain pada lapangan"));
                for (SaveWorkspace.FormationSlot formationSlot : formationSlots) {
                    LinearLayout formationRow = new LinearLayout(this);
                    formationRow.setGravity(Gravity.CENTER_VERTICAL);
                    formationRow.setPadding(dp(8), dp(4), dp(8), dp(4));
                    formationRow.addView(text("Posisi " + (formationSlot.slot + 1) + " · " + formationSlot.role
                            + " · X " + formationSlot.x + " / Y " + formationSlot.y, 12, Color.WHITE, false),
                            new LinearLayout.LayoutParams(0, dp(42), 1));
                    Button editRole = button("Peran");
                    editRole.setOnClickListener(v -> showFormationRoleEditor(formationSlot));
                    formationRow.addView(editRole);
                    Button editPosition = button("Koordinat");
                    editPosition.setOnClickListener(v -> showFormationPositionEditor(formationSlot));
                    formationRow.addView(editPosition);
                    squadPanel.addView(formationRow);
                }
            }
            java.util.List<SaveWorkspace.SquadMember> members = workspace.squadMembers();
            if (members.isEmpty()) squadPanel.addView(text("Skuad belum memiliki pemain.", 12, muted, false));
            for (SaveWorkspace.SquadMember member : members) {
                int playerIndex = playerIndexForCard(member.cardId);
                String name = playerIndex < 0 ? "ID " + member.cardId : workspace.playerName(playerIndex);
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(8), dp(5), dp(8), dp(5));
                String groupLabel = member.slot >= 0 && member.slot < 11
                        ? "Starter " + (member.slot + 1)
                        : member.slot >= 11 && member.slot < 23 ? "Cadangan " + (member.slot - 10) : "Di luar susunan";
                row.addView(text(name + " · #" + member.uniformNumber + " · " + groupLabel, 12, Color.WHITE, true),
                        new LinearLayout.LayoutParams(0, dp(42), 1));
                Button remove = button("Keluarkan");
                remove.setOnClickListener(v -> {
                    try {
                        int index = playerIndexForCard(member.cardId);
                        if (index < 0) throw new IllegalStateException("Pemain tidak ditemukan.");
                        workspace.removePlayerFromSquad(index);
                        renderSquadEditor();
                        updateDirtyLabel();
                        Toast.makeText(this, "Pemain dikeluarkan dari skuad, kartu tetap ada di save.", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
                });
                row.addView(remove);
                squadPanel.addView(row);
                ArrayList<String> slotLabels = new ArrayList<>();
                ArrayList<Integer> slotValues = new ArrayList<>();
                for (int slot = 0; slot < 23; slot++) {
                    slotValues.add(slot);
                    slotLabels.add(slot < 11 ? "Starter " + (slot + 1) : "Cadangan " + (slot - 10));
                }
                slotValues.add(255);
                slotLabels.add("Reserve");
                Spinner slotPicker = new Spinner(this);
                slotPicker.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, slotLabels));
                int selectedSlot = slotValues.indexOf(member.slot);
                slotPicker.setSelection(selectedSlot >= 0 ? selectedSlot : 23);
                squadPanel.addView(slotPicker);
                Button setSlot = button("Atur slot pemain");
                setSlot.setOnClickListener(v -> {
                    try {
                        int pos = slotPicker.getSelectedItemPosition();
                        if (pos < 0 || pos >= slotValues.size()) return;
                        int index = playerIndexForCard(member.cardId);
                        if (index < 0) throw new IllegalStateException("Pemain tidak ditemukan.");
                        workspace.setSquadSlot(index, slotValues.get(pos));
                        renderSquadEditor();
                        updateDirtyLabel();
                        Toast.makeText(this, "Slot pemain diperbarui. Pemain pada slot yang sama ditukar.", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
                });
                squadPanel.addView(setSlot);
            }
            ArrayList<String> candidates = new ArrayList<>();
            ArrayList<Integer> candidateIndexes = new ArrayList<>();
            java.util.Set<String> inSquad = new java.util.HashSet<>();
            for (SaveWorkspace.SquadMember member : members) inSquad.add(member.cardId);
            for (int i = 0; i < workspace.playerCount(); i++) {
                String cardId = workspace.playerCardId(i);
                if (!inSquad.contains(cardId)) {
                    candidates.add(playerPickerLabel(i));
                    candidateIndexes.add(i);
                }
            }
            if (!candidates.isEmpty()) {
                Spinner addPicker = new Spinner(this);
                addPicker.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, candidates));
                squadPanel.addView(addPicker);
                Button add = button("Tambah pemain ke skuad");
                add.setOnClickListener(v -> {
                    try {
                        int pos = addPicker.getSelectedItemPosition();
                        if (pos < 0 || pos >= candidateIndexes.size()) return;
                        workspace.addPlayerToSquad(candidateIndexes.get(pos));
                        renderSquadEditor();
                        updateDirtyLabel();
                        Toast.makeText(this, "Pemain ditambahkan ke skuad.", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
                });
                squadPanel.addView(add);
            } else {
                squadPanel.addView(text("Semua pemain save sudah berada di skuad.", 11, muted, false));
            }
        } catch (Exception e) {
            squadPanel.addView(text("Data skuad tidak dapat dibaca: " + label(e.getMessage()), 12, muted, false));
        }
    }

    private void showFormationRoleEditor(SaveWorkspace.FormationSlot slot) {
        String[] roles = {"GK", "CB", "LB", "RB", "DMF", "CMF", "LMF", "RMF", "AMF", "LWF", "RWF", "SS", "CF"};
        int selected = 0;
        for (int i = 0; i < roles.length; i++) if (roles[i].equals(slot.role)) selected = i;
        final int[] choice = {selected};
        new AlertDialog.Builder(this).setTitle("Peran posisi " + (slot.slot + 1))
                .setSingleChoiceItems(roles, selected, (dialog, which) -> choice[0] = which)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Terapkan", (dialog, which) -> {
                    try {
                        workspace.setFormationRole(slot.slot, roles[choice[0]]);
                        updateDirtyLabel();
                        renderSquadEditor();
                        Toast.makeText(this, "Peran posisi diperbarui. Ekspor save untuk menerapkan.", Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        new AlertDialog.Builder(this).setMessage(label(e.getMessage())).setPositiveButton("OK", null).show();
                    }
                }).show();
    }

    private void showFormationPositionEditor(SaveWorkspace.FormationSlot slot) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(8), dp(18), dp(4));
        EditText x = new EditText(this);
        x.setSingleLine(true);
        x.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        x.setHint("X (0–6)");
        x.setText(String.valueOf(slot.x));
        EditText y = new EditText(this);
        y.setSingleLine(true);
        y.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        y.setHint("Y (0–100)");
        y.setText(String.valueOf(slot.y));
        form.addView(x, params());
        form.addView(y, params());
        new AlertDialog.Builder(this).setTitle("Posisi formasi " + (slot.slot + 1) + " · " + slot.role)
                .setView(form).setNegativeButton("Batal", null)
                .setPositiveButton("Terapkan", (dialog, which) -> {
                    try {
                        double xv = Double.parseDouble(x.getText().toString().trim());
                        double yv = Double.parseDouble(y.getText().toString().trim());
                        workspace.setFormationPosition(slot.slot, xv, yv);
                        updateDirtyLabel();
                        renderSquadEditor();
                        Toast.makeText(this, "Posisi formasi diperbarui. Ekspor save untuk menerapkan.", Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        new AlertDialog.Builder(this).setMessage(label(e.getMessage()))
                                .setPositiveButton("OK", null).show();
                    }
                }).show();
    }

    private void renderTrainingEditor() {
        if (trainingPanel == null || workspace == null) return;
        trainingPanel.removeAllViews();
        SaveWorkspace.TrainingPlan plan = workspace.trainingPlan();
        String[] dayNames = {"Senin", "Selasa", "Rabu", "Kamis", "Jumat"};
        String[] options = {"normal", "recovery", "rest"};
        Spinner[] dayPickers = new Spinner[5];
        for (int i = 0; i < 5; i++) {
            trainingPanel.addView(text(dayNames[i], 12, muted, false));
            dayPickers[i] = new Spinner(this);
            ArrayList<String> values = new ArrayList<>(java.util.Arrays.asList(options));
            if (!values.contains(plan.days[i])) values.add(0, plan.days[i]);
            dayPickers[i].setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, values));
            dayPickers[i].setSelection(values.indexOf(plan.days[i]));
            trainingPanel.addView(dayPickers[i]);
        }
        trainingPanel.addView(text("Fokus latihan", 12, muted, false));
        Spinner focusPicker = new Spinner(this);
        ArrayList<String> focuses = new ArrayList<>(java.util.Arrays.asList("", "attack", "defence", "balanced"));
        if (!focuses.contains(plan.focus)) focuses.add(0, plan.focus);
        focusPicker.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, focuses));
        focusPicker.setSelection(focuses.indexOf(plan.focus));
        trainingPanel.addView(focusPicker);
        Button apply = button("Simpan rencana latihan");
        apply.setOnClickListener(v -> {
            try {
                String[] selectedDays = new String[5];
                for (int i = 0; i < 5; i++) selectedDays[i] = String.valueOf(dayPickers[i].getSelectedItem());
                workspace.setTrainingPlan(selectedDays, String.valueOf(focusPicker.getSelectedItem()));
                updateDirtyLabel();
                Toast.makeText(this, "Rencana latihan tersimpan sementara.", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show();
            }
        });
        trainingPanel.addView(apply);
    }

    private void chooseDonorSave() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"application/octet-stream", "application/gzip"});
        startActivityForResult(i, PICK_DONOR_SAVE);
    }

    private void inspectDonorSave(Uri uri) {
        try {
            donorSaveBytes = readAll(uri);
            donorSaveName = displayName(uri);
            java.util.List<SaveWorkspace.DonorLeagueSummary> donor =
                    SaveWorkspace.inspectDonorLeagues(donorSaveBytes);
            java.util.Set<String> current = new java.util.HashSet<>();
            for (SaveWorkspace.WorldLeagueSummary league : workspace.worldLeagueSummaries())
                current.add(league.competition);
            StringBuilder report = new StringBuilder("Backup: ").append(displayName(uri)).append("\n\n");
            int missing = 0;
            for (SaveWorkspace.DonorLeagueSummary league : donor) {
                boolean exists = current.contains(league.competition);
                if (!exists) missing++;
                report.append(exists ? "Sudah ada" : "Belum ada")
                        .append(" · Kompetisi ").append(league.competition)
                        .append(" · Musim ").append(league.season.isEmpty() ? "—" : league.season)
                        .append(" · ").append(league.clubs).append(" klub · ")
                        .append(league.players).append(" pemain\n");
            }
            report.append("\nLiga yang belum ada di save aktif: ").append(missing)
                    .append("\n\nPilih impor untuk menyalin satu liga yang belum ada. Data baru diterapkan setelah seluruh validasi berhasil.");
            new AlertDialog.Builder(this).setTitle("Pratinjau backup liga")
                    .setMessage(report.toString())
                    .setPositiveButton("Pilih liga untuk impor", (dialog, which) -> chooseDonorLeagueImport(donor))
                    .setNegativeButton("Tutup", null).show();
        } catch (Exception e) {
            new AlertDialog.Builder(this).setTitle("Backup tidak dapat dibaca")
                    .setMessage(e.getMessage() == null ? "Format backup tidak valid." : e.getMessage())
                    .setPositiveButton("Tutup", null).show();
        }
    }

    private void chooseDonorLeagueImport(java.util.List<SaveWorkspace.DonorLeagueSummary> donor) {
        if (donorSaveBytes == null || workspace == null) return;
        java.util.Set<String> present = new java.util.HashSet<>();
        for (SaveWorkspace.WorldLeagueSummary item : workspace.worldLeagueSummaries()) present.add(item.competition);
        java.util.ArrayList<SaveWorkspace.DonorLeagueSummary> missing = new java.util.ArrayList<>();
        for (SaveWorkspace.DonorLeagueSummary item : donor) if (!present.contains(item.competition)) missing.add(item);
        if (missing.isEmpty()) {
            Toast.makeText(this, "Semua kompetisi donor sudah tersedia di save aktif.", Toast.LENGTH_LONG).show();
            return;
        }
        String[] labels = new String[missing.size()];
        for (int i=0;i<missing.size();i++) {
            SaveWorkspace.DonorLeagueSummary item=missing.get(i);
            labels[i]="Kompetisi "+item.competition+" · "+item.clubs+" klub · "+item.players+" pemain";
        }
        new AlertDialog.Builder(this).setTitle("Impor satu liga donor")
                .setItems(labels, (dialog, which) -> {
                    SaveWorkspace.DonorLeagueSummary selected=missing.get(which);
                    try {
                        SaveWorkspace.ImportDonorResult result=workspace.importDonorLeague(donorSaveBytes, selected.competition);
                        updateDirtyLabel(); renderWorldSummary();
                        new AlertDialog.Builder(this).setTitle("Impor liga berhasil")
                                .setMessage("Kompetisi "+result.competitionId+" berhasil disiapkan.\n"
                                        +result.clubs+" klub · "+result.playersCopied+" pemain disalin\n"
                                        +result.retiredSkipped+" pemain pensiun dilewati · "+result.duplicatesSkipped+" duplikat dilewati\n"
                                        +"Selisih musim: "+result.seasonDelta+"\n\nPerubahan masih sementara sampai save diekspor.")
                                .setPositiveButton("Tutup", null).show();
                    } catch (Exception e) {
                        new AlertDialog.Builder(this).setTitle("Impor dibatalkan")
                                .setMessage(e.getMessage()==null?"Data donor tidak dapat diimpor.":e.getMessage())
                                .setPositiveButton("Tutup", null).show();
                    }
                }).setNegativeButton("Batal", null).show();
    }

    private void renderWorldSummary() {
        if (worldPanel == null || workspace == null) return;
        worldPanel.removeAllViews();
        java.util.List<SaveWorkspace.WorldLeagueSummary> leagues = workspace.worldLeagueSummaries();
        if (leagues.isEmpty()) {
            worldPanel.addView(text("Tidak ada record liga dunia pada save ini.", 12, muted, false));
            return;
        }
        for (SaveWorkspace.WorldLeagueSummary league : leagues) {
            String name = catalog == null ? league.league
                    : catalog.leagueFullName(league.competition, league.league);
            LinearLayout group = new LinearLayout(this);
            group.setOrientation(LinearLayout.VERTICAL);
            group.addView(section(name + " · " + league.competition,
                    "Musim: " + (league.season.isEmpty() ? "—" : league.season)
                    + " · Klub: " + league.clubs + " · Pemain dunia: " + league.players
                    + " · Log: " + league.logEntries + " · Pensiun: " + league.retirements
                    + " · Klub keluar: " + league.leftClubs + " · Basis klub: " + league.baseClubs
                    + " · Sumber: " + league.key));
            Button expand = button("Lihat daftar klub");
            LinearLayout details = new LinearLayout(this);
            details.setOrientation(LinearLayout.VERTICAL);
            details.setVisibility(View.GONE);
            java.util.List<SaveWorkspace.WorldClubSummary> clubs = workspace.worldClubSummaries(league.key);
            for (SaveWorkspace.WorldClubSummary club : clubs) {
                String clubName = club.rawName;
                if (catalog != null) clubName = catalog.dispTeam(club.clubId, clubName);
                if (clubName == null || clubName.trim().isEmpty()) clubName = "Klub " + club.clubId;
                String leagueLabel = club.league.isEmpty() ? "" : " · Liga " + club.league;
                LinearLayout clubRow = new LinearLayout(this);
                clubRow.setOrientation(LinearLayout.VERTICAL);
                clubRow.setPadding(dp(8), dp(7), dp(8), dp(7));
                clubRow.addView(text(clubName + " · ID " + club.clubId
                        + " · " + club.players + " pemain" + leagueLabel, 12, muted, false));
                Button editClub = button("Edit nama / liga klub");
                editClub.setOnClickListener(v -> showWorldClubEditor(club));
                clubRow.addView(editClub);
                details.addView(clubRow);
            }
            if (clubs.isEmpty()) details.addView(text("Tidak ada detail klub yang bisa ditampilkan.", 12, muted, false));
            expand.setOnClickListener(v -> {
                boolean show = details.getVisibility() != View.VISIBLE;
                details.setVisibility(show ? View.VISIBLE : View.GONE);
                expand.setText(show ? "Sembunyikan daftar klub" : "Lihat daftar klub");
            });
            group.addView(expand);
            group.addView(details);
            LinearLayout.LayoutParams gp = params();
            gp.topMargin = dp(5);
            worldPanel.addView(group, gp);
        }
        java.util.List<SaveWorkspace.MatchRoundSummary> played = workspace.matchRoundSummaries();
        LinearLayout resultsGroup = new LinearLayout(this);
        resultsGroup.setOrientation(LinearLayout.VERTICAL);
        resultsGroup.addView(section("Hasil pertandingan liga aktif", "Jumlah pertandingan tercatat: " + played.size()));
        int shownResults = 0;
        for (SaveWorkspace.MatchRoundSummary match : played) {
            resultsGroup.addView(text("Pekan " + match.round + " · " + match.home + "  "
                    + match.homeGoals + " - " + match.awayGoals + "  " + match.away, 12, muted, false));
            if (++shownResults >= 30) break;
        }
        if (played.isEmpty()) resultsGroup.addView(text("Belum ada hasil pertandingan yang tersimpan.", 12, muted, false));
        java.util.List<SaveWorkspace.MatchRoundSummary> upcoming = workspace.upcomingMatchSummaries(24);
        LinearLayout scheduleGroup = new LinearLayout(this);
        scheduleGroup.setOrientation(LinearLayout.VERTICAL);
        scheduleGroup.addView(section("Jadwal pertandingan berikutnya", "Pertandingan terjadwal: " + upcoming.size() + " · hanya ditampilkan, tidak mengubah kalender."));
        if (upcoming.isEmpty()) {
            scheduleGroup.addView(text("Jadwal mendatang tidak tersedia pada data liga aktif.", 12, muted, false));
        } else {
            int shownSchedule = 0;
            for (SaveWorkspace.MatchRoundSummary match : upcoming) {
                scheduleGroup.addView(text("Pekan " + match.round + " · " + match.home + "  vs  " + match.away, 12, muted, false));
                if (++shownSchedule >= 24) break;
            }
        }
        LinearLayout.LayoutParams scheduleParams = params();
        scheduleParams.topMargin = dp(10);
        worldPanel.addView(scheduleGroup, scheduleParams);
        LinearLayout.LayoutParams resultsParams = params();
        resultsParams.topMargin = dp(12);
        worldPanel.addView(resultsGroup, resultsParams);

        // Native transfer center: only supported in-world transactions are offered.
        LinearLayout transferGroup = new LinearLayout(this);
        transferGroup.setOrientation(LinearLayout.VERTICAL);
        transferGroup.addView(section("Pusat perpindahan klub",
                "Pratinjau klub tujuan dari data dunia yang tersedia. Belum mengubah save."));
        String currentClub = workspace.currentClubId();
        String currentComp = workspace.currentCompetitionId();
        int playedCount = workspace.currentPlayedRoundCount();
        boolean finished = workspace.currentSeasonFinished();
        String eligibility = (!finished && playedCount > 0)
                ? "Musim sedang berjalan: perpindahan ditahan sampai musim selesai."
                : "Waktu perpindahan memenuhi aturan awal/akhir musim.";
        transferGroup.addView(text("Klub aktif ID " + (currentClub.isEmpty() ? "—" : currentClub)
                + " · Kompetisi " + (currentComp.isEmpty() ? "—" : currentComp)
                + " · " + eligibility, 12, muted, false));
        java.util.List<SaveWorkspace.WorldClubSummary> transferTargets = workspace.worldClubSummaries("iml_world_v1");
        int targetCount = 0;
        for (SaveWorkspace.WorldClubSummary target : transferTargets) {
            if (target.clubId.equals(currentClub)) continue;
            String targetName = target.rawName == null || target.rawName.trim().isEmpty()
                    ? "Klub " + target.clubId : target.rawName;
            Button transfer = button("Pindah ke · " + targetName + " (" + target.players + " pemain)");
            transfer.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle("Konfirmasi perpindahan klub")
                    .setMessage("Pindah dari klub aktif ke " + targetName + "?\n\nPemain kedua klub akan bertukar klub. Data jadwal dan hasil liga aktif akan diperbarui. Dana klub tetap mengikuti data klub.\n\nBuat cadangan save sebelum mengekspor perubahan.")
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Pindah klub", (dialog, which) -> {
                        try {
                            SaveWorkspace.TransferResult result = workspace.transferClubInMainWorld(target.clubId, false);
                            updateDirtyLabel();
                            renderWorldSummary();
                            Toast.makeText(this, "Klub berpindah · " + result.movedPlayers + " pemain ikut · " + result.receivedPlayers + " pemain diterima", Toast.LENGTH_LONG).show();
                        } catch (Exception e) {
                            new AlertDialog.Builder(this).setTitle("Perpindahan tidak dapat dilakukan")
                                    .setMessage(e.getMessage() == null ? "Data perpindahan belum memenuhi syarat." : e.getMessage())
                                    .setPositiveButton("Tutup", null).show();
                        }
                    }).show());
            transferGroup.addView(transfer);
            if (++targetCount >= 12) break;
        }
        if (targetCount == 0) transferGroup.addView(text("Belum ada klub tujuan yang tersedia di data dunia utama.", 12, muted, false));
        LinearLayout.LayoutParams transferParams = params();
        transferParams.topMargin = dp(12);
        worldPanel.addView(transferGroup, transferParams);

        LinearLayout donorGroup = new LinearLayout(this);
        donorGroup.setOrientation(LinearLayout.VERTICAL);
        donorGroup.addView(section("Backup donor & impor liga",
                "Pilih save cadangan untuk memeriksa liga yang tersedia, jumlah klub, dan pemain. Pemeriksaan ini tidak mengubah save aktif."));
        Button donorButton = button("Pilih backup dan periksa liga");
        donorButton.setOnClickListener(v -> chooseDonorSave());
        donorGroup.addView(donorButton);
        Button importDonorButton = button("Impor liga yang belum ada");
        importDonorButton.setOnClickListener(v -> {
            if (donorSaveBytes == null) chooseDonorSave();
            else {
                try { chooseDonorLeagueImport(SaveWorkspace.inspectDonorLeagues(donorSaveBytes)); }
                catch (Exception e) { Toast.makeText(this, label(e.getMessage()), Toast.LENGTH_LONG).show(); }
            }
        });
        donorGroup.addView(importDonorButton);
        LinearLayout.LayoutParams donorParams = params();
        donorParams.topMargin = dp(12);
        worldPanel.addView(donorGroup, donorParams);
    }

    private void showWorldClubEditor(SaveWorkspace.WorldClubSummary club) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(8), dp(18), dp(4));
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setHint("Nama klub");
        name.setText(club.rawName == null ? "" : club.rawName);
        EditText league = new EditText(this);
        league.setSingleLine(true);
        league.setHint("Nama / ID liga");
        league.setText(club.league == null ? "" : club.league);
        form.addView(name, params());
        form.addView(league, params());
        new AlertDialog.Builder(this).setTitle("Edit klub · " + club.clubId)
                .setView(form).setNegativeButton("Batal", null)
                .setPositiveButton("Terapkan", (d, w) -> {
                    try {
                        workspace.setWorldClubDetails(club.worldKey, club.clubId,
                                name.getText().toString(), league.getText().toString());
                        updateDirtyLabel();
                        renderWorldSummary();
                        Toast.makeText(this, "Perubahan klub tersimpan sementara. Ekspor save untuk menerapkan.", Toast.LENGTH_LONG).show();
                    } catch (Exception e) {
                        new AlertDialog.Builder(this).setMessage(e.getMessage()).setPositiveButton("OK", null).show();
                    }
                }).show();
    }

    private void renderCatalogMatches(String query) {
        if (catalog == null || catalogResults == null) return;
        catalogResults.removeAllViews();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        ids.addAll(catalog.klubNamaLengkap.keySet());
        ids.addAll(catalog.klubNama2.keySet());
        int shown = 0;
        for (String id : ids) {
            String name = catalog.dispTeam(id, "");
            if (!q.isEmpty() && !id.toLowerCase(Locale.ROOT).contains(q)
                    && !name.toLowerCase(Locale.ROOT).contains(q)) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(8), dp(10), dp(8));
            row.setBackgroundColor(panel);
            LinearLayout.LayoutParams rp = params();
            rp.topMargin = dp(4);
            catalogResults.addView(row, rp);
            ImageView logo = new ImageView(this);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            logo.setBackgroundColor(Color.WHITE);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(44), dp(44));
            row.addView(logo, ip);
            String logoPath = catalog.embLogo(id, name);
            if (logoPath != null && !logoPath.isEmpty()) {
                try (InputStream in = getAssets().open(logoPath)) {
                    logo.setImageBitmap(BitmapFactory.decodeStream(in));
                } catch (Exception ignored) {}
            }
            TextView label = text(name + "\nID: " + id, 13, Color.WHITE, false);
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1);
            tp.leftMargin = dp(12);
            row.addView(label, tp);
            if (++shown >= 8) break;
        }
        if (shown == 0) catalogResults.addView(text("Tidak ada klub yang cocok.", 12, muted, false));
    }

    private void renderLeagueMatches(String query) {
        if (catalog == null || leagueResults == null) return;
        leagueResults.removeAllViews();
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        int shown = 0;
        for (Katalog.Liga league : catalog.ligaKatalog) {
            String hay = (league.name + " " + league.raw + " " + league.ctry + " " + league.id).toLowerCase(Locale.ROOT);
            if (!q.isEmpty() && !hay.contains(q)) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            row.setBackgroundColor(panel);
            LinearLayout.LayoutParams rp = params();
            rp.topMargin = dp(4);
            leagueResults.addView(row, rp);
            row.addView(text(league.name, 13, Color.WHITE, true));
            row.addView(text(league.ctry + " · ID " + league.id + " · Level " + league.lv, 11, muted, false));
            if (++shown >= 12) break;
        }
        if (shown == 0) leagueResults.addView(text("Tidak ada liga yang cocok.", 12, muted, false));
    }

    private void inspectAudioEvent(String type, int pos, int dur) {
        if ("meta".equals(type)) {
            prepared = true;
            durationMs = Math.max(0, dur);
            audioStatus.setText(tr("Siap: ", "Ready: ") + tracks.get(current).name);
            if (playWhenReady) {
                playWhenReady = false;
                player.play(playerId);
                isPlaying = true;
            }
            refreshMiniPlayer();
        } else if ("playing".equals(type)) {
            isPlaying = true;
            audioStatus.setText(tr("Memutar: ", "Playing: ") + tracks.get(current).name);
            refreshMiniPlayer();
        } else if ("time".equals(type)) {
            if (!dragging && dur > 0) seek.setProgress(Math.min(1000, pos * 1000 / dur));
            if (!miniDragging && miniPlayerSeek != null && dur > 0) miniPlayerSeek.setProgress(Math.min(1000, pos * 1000 / dur));
            timeStatus.setText(clock(pos) + " / " + clock(dur));
        } else if ("ended".equals(type)) {
            refreshMiniPlayer();
            if (shuffleEnabled && tracks.size() > 1) next();
            else if (current + 1 < tracks.size()) openTrack(current + 1, true);
            else if (repeatEnabled && !tracks.isEmpty()) openTrack(0, true);
            else {
                isPlaying = false;
                if (playbackService != null) playbackService.demoteFromForeground();
                audioStatus.setText(tr("Selesai: ", "Finished: ") + tracks.get(current).name);
            }
        } else if (type.startsWith("error")) {
            prepared = false;
            isPlaying = false;
            audioStatus.setText(tr("Gagal memutar: ", "Playback error: ") + type);
        } else if ("denied".equals(type)) {
            isPlaying = false;
            audioStatus.setText(tr("Audio belum diizinkan oleh sistem.", "Audio focus was denied by the system."));
        }
        refreshMiniPlayer();
    }

    @Override public void onEvent(int id, String type, int positionMs, int durationMs) {
        if (id != playerId || current < 0) return;
        inspectAudioEvent(type, positionMs, durationMs);
    }

    @Override public void onOutputChanged() {
        runOnUiThread(this::updateOutputStatus);
    }

    private void updateOutputStatus() {
        if (outputStatus == null || player == null) return;
        int output = player.output();
        String route = output == 2 ? tr("Bluetooth", "Bluetooth")
                : output == 1 ? tr("Headset / USB", "Headset / USB")
                : tr("Speaker perangkat", "Device speaker");
        outputStatus.setText(tr("Output audio: ", "Audio output: ") + route);
    }

    @Override public void onCommand(String command) {
        if ("pause".equals(command) || "ext:loss".equals(command)) {
            isPlaying = false;
            if (playbackService != null) playbackService.demoteFromForeground();
            audioStatus.setText(tr("Dijeda oleh sistem audio.", "Paused by the audio system."));
        } else if ("stop".equals(command)) {
            isPlaying = false;
            prepared = false;
            if (playbackService != null) playbackService.demoteFromForeground();
            audioStatus.setText(tr("Musik dihentikan.", "Playback stopped."));
        } else if ("ext:gain".equals(command) && current >= 0 && prepared) {
            player.play(playerId);
            isPlaying = true;
        }
        refreshMiniPlayer();
    }

    private byte[] readAll(Uri uri) throws Exception {
        try (InputStream in = getContentResolver().openInputStream(uri);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) throw new IllegalStateException("File tidak dapat dibuka.");
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return out.toByteArray();
        }
    }

    private String displayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                int ix = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (ix >= 0) return c.getString(ix);
            }
        } catch (Exception ignored) {}
        return "File tanpa nama";
    }

    private String label(String s) { return s == null || s.trim().isEmpty() ? "Tidak tersedia" : s; }
    private String shown(int value) { return value < 0 ? "—" : String.valueOf(value); }
    private String clock(int ms) { return String.format(Locale.ROOT, "%02d:%02d", ms / 60000, (ms / 1000) % 60); }

    private View section(String title, String detail) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(14), dp(15), dp(14));
        card.setBackgroundColor(panel);
        LinearLayout.LayoutParams cp = params(); cp.topMargin = dp(9); card.setLayoutParams(cp);
        card.addView(text(title, 14, Color.WHITE, true));
        TextView d = text(detail, 13, muted, false);
        LinearLayout.LayoutParams dp = params(); dp.topMargin = dp(5); card.addView(d, dp);
        return card;
    }

    private TextView sectionTitle(String title) {
        TextView t = text(title, 13, 0xff8e9cff, true);
        LinearLayout.LayoutParams p = params(); p.topMargin = dp(22); p.bottomMargin = dp(5);
        t.setLayoutParams(p);
        return t;
    }

    private Button button(String value) {
        Button b = new Button(this);
        b.setText(value); b.setAllCaps(false);
        return b;
    }

    private void addText(String value, int size, int color, int top) { addTop(text(value, size, color, false), top); }
    private void addTop(View v, int top) { LinearLayout.LayoutParams p = params(); p.topMargin = dp(top); root.addView(v, p); }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value); v.setTextSize(size); v.setTextColor(color); v.setGravity(Gravity.START);
        if (bold) v.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return v;
    }
    private LinearLayout.LayoutParams params() { return new LinearLayout.LayoutParams(-1, -2); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    @Override protected void onResume() {
        super.onResume();
        SharedPreferences prefs = getSharedPreferences(VolumeService.PREFS, MODE_PRIVATE);
        if (prefs.getBoolean("enabled", false) && Settings.canDrawOverlays(this)) VolumeService.start(this);
        applyPreferredRefreshRate(getSharedPreferences("keeyx_display", MODE_PRIVATE).getInt("refresh_rate", 0));
        refreshFloatingVolumeControls();
    }

    @Override public void onBackPressed() {
        if (workspace != null && workspace.isDirty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Perubahan belum diekspor")
                    .setMessage("Ekspor perubahan ke file baru sebelum keluar?")
                    .setPositiveButton("Ekspor", (dialog, which) -> createSaveDocument())
                    .setNegativeButton("Keluar tanpa ekspor", (dialog, which) -> super.onBackPressed())
                    .setNeutralButton("Batal", null)
                    .show();
        } else {
            super.onBackPressed();
        }
    }

    @Override protected void onDestroy() {
        if (miniPlayerDialog != null && miniPlayerDialog.isShowing()) miniPlayerDialog.dismiss();
        if (serviceBound) {
            playbackService.setClient(null);
            unbindService(serviceConnection);
            serviceBound = false;
        }
        super.onDestroy();
    }
}

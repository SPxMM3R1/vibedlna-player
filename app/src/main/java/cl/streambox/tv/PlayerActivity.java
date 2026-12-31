package cl.streambox.tv;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import androidx.annotation.NonNull;
import androidx.annotation.OptIn;
import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Reproductor «Sala de proyección»: imagen a sangre con OSD de marca, contexto, título,
 * línea técnica real, progreso SIGNAL, tiempos, pausa, ayuda de mando y columna «Después».
 *
 * <p>▲ abre el panel de audio y subtítulos con foco Android real (filas enfocables); OK en
 * error reintenta explícitamente; Atrás respeta la jerarquía pistas → OSD → salir. La lógica
 * Media3, el reanudado y el resultado de fin de video se conservan.
 *
 * <p>Al terminar el video devuelve {@link #EXTRA_RESULT_ENDED} a la biblioteca, que decide si
 * sigue con el siguiente de la carpeta o vuelve a mostrar la biblioteca con el foco en este video.
 */
@OptIn(markerClass = UnstableApi.class)
public final class PlayerActivity extends Activity {
    static final String EXTRA_URI = "video_uri";
    static final String EXTRA_TITLE = "video_title";
    static final String EXTRA_DURATION = "video_duration";
    static final String EXTRA_RESUME_KEY = "video_resume_key";
    /** Posición de inicio elegida en Detalle; -1 = usar el avance guardado. */
    static final String EXTRA_START_MS = "video_start_ms";
    static final String EXTRA_RETENTION_MS = "video_retention_ms";
    static final String EXTRA_SERVER = "video_server";
    static final String EXTRA_FOLDER = "video_folder";
    static final String EXTRA_HOST = "video_host";
    static final String EXTRA_NEXT_TITLE = "video_next_title";
    static final String EXTRA_NEXT_DURATION = "video_next_duration";
    /** Resultado: clave de reanudado del video que se estaba viendo. */
    static final String EXTRA_RESULT_KEY = "video_result_key";
    /** Resultado: true si el video llegó al final (y no se cerró a mano). */
    static final String EXTRA_RESULT_ENDED = "video_result_ended";

    private static final String TAG = "VibeDlnaPlayer";
    /** Mismo ocultado automático que el OSD de VibeM3U (OVERLAY_TIMEOUT_MS). */
    private static final long OVERLAY_TIMEOUT_MS = 4_500L;
    private static final long SEEK_STEP_MS = 10_000L;
    private static final long SEEK_FAST_STEP_MS = 30_000L;
    private static final long RESUME_SAVE_INTERVAL_MS = 10_000L;

    private static final int MATCH_PARENT = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP_CONTENT = ViewGroup.LayoutParams.WRAP_CONTENT;

    // Tokens derivados de la sala (alfa sobre la paleta de TvUi) y medidas base 1280×720.
    private static final int INK_DIVIDER = 0x4DEDEEE7;   // tinta al 30 %: separador de marca
    private static final int INK_RULE = 0x38EDEEE7;      // tinta al 22 %: hilo vertical de «Después»
    private static final int INK_FAINT = 0x5CEDEEE7;     // tinta al 36 %: barra «/» de tiempos
    private static final int FOCUS_INK_88 = 0xFF34160D;  // SIGNAL_INK al 88 % sobre SIGNAL
    private static final int KEY_BG = 0x85050706;        // tecla del OSD sobre imagen
    private static final int KEY_STROKE = 0x4DEDEEE7;
    private static final int TRACK_BG = 0x3DEDEEE7;      // carril de progreso al 24 %
    private static final int KNOB_HALO = 0x8F050706;     // halo oscuro del punto de progreso
    private static final int PANEL_BG = 0xF90F1210;      // panel de pistas, 97,6 % opaco

    private static final int TRACK_ROW_HEIGHT_DP = 35;
    private static final int TRACK_MAX_VISIBLE_ROWS = 6;
    private static final float TRACK_PANEL_BOTTOM_DP = 228f;

    private static final Locale SPANISH = new Locale("es");

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService resumeExecutor = Executors.newSingleThreadExecutor();
    private final SimpleDateFormat clockFormat = new SimpleDateFormat("HH:mm", SPANISH);

    private FrameLayout root;
    private PlayerView playerView;
    private FrameLayout overlay;

    // OSD normal
    private LinearLayout osdRoot;
    private LinearLayout bottomRow;
    private LinearLayout mainColumn;
    private TextView clockView;
    private TextView dateView;
    private TextView contextView;
    private TextView titleView;
    private TextView techView;
    private LinearLayout timelineBlock;
    private FrameLayout barBox;
    private View barFill;
    private View barHalo;
    private View barKnob;
    private TextView timeCurrent;
    private TextView timeSlash;
    private TextView timeTotal;
    private TextView timeRemaining;
    private TextView pauseBadge;
    private LinearLayout helpNormal;
    private LinearLayout helpError;
    private TextView helpPlayLabel;
    private TextView nextTitleView;
    private TextView nextMetaView;

    // Error de reproducción
    private LinearLayout errorBlock;
    private TextView errorTitleView;
    private TextView errorHintView;

    // Panel de pistas
    private FrameLayout trackPanel;
    private LinearLayout trackColumns;
    private LinearLayout trackColSecond;
    private final TextView[] trackColumnLabels = new TextView[2];
    private final List<List<TrackRow>> trackRows = new ArrayList<>();
    private final TrackPanelState panelState = new TrackPanelState();
    private final List<List<TrackChoice>> choices = new ArrayList<>();

    private ExoPlayer player;
    private PlaybackResumeStore resumeStore;
    private String resumeKey;
    private long declaredDurationMs;
    private long startMs = -1L;
    private String server = "";
    private String folder = "";
    private String host = "";
    private String nextTitle = "";
    private long nextDurationMs;
    private long lastBackActionMs = -1_000L;
    private long lastDateMinute = Long.MIN_VALUE;
    private boolean finishing;

    private boolean trackPanelOpen;
    private boolean errorActive;
    private float progressFraction;

    private final Runnable saveResumePoint = new Runnable() {
        @Override
        public void run() {
            savePlaybackPosition();
            if (player != null) mainHandler.postDelayed(this, RESUME_SAVE_INTERVAL_MS);
        }
    };

    private final Runnable updateProgress = new Runnable() {
        @Override
        public void run() {
            updatePlaybackUi();
            if (overlay.getVisibility() == View.VISIBLE) {
                mainHandler.postDelayed(this, 500L);
            }
        }
    };

    /** Oculta todo el OSD junto: velo, cabecera, bloque inferior y panel. Nunca en error o pistas. */
    private final Runnable hideOverlay = () -> {
        if (trackPanelOpen || errorActive) return;
        overlay.setVisibility(View.GONE);
        mainHandler.removeCallbacks(updateProgress);
        if (root != null) root.requestFocus();
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TvUi.configureScale(this);
        setContentView(R.layout.activity_player);
        root = findViewById(R.id.player_root);
        playerView = findViewById(R.id.player_view);
        overlay = findViewById(R.id.player_overlay);
        disableDefaultFocusHighlight(root);
        root.setFocusable(true);
        root.setFocusableInTouchMode(false);
        root.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        registerBackCallback();
        enterImmersiveMode();

        String uriValue = getIntent().getStringExtra(EXTRA_URI);
        String titleValue = getIntent().getStringExtra(EXTRA_TITLE);
        declaredDurationMs = getIntent().getLongExtra(EXTRA_DURATION, 0L);
        resumeKey = getIntent().getStringExtra(EXTRA_RESUME_KEY);
        startMs = getIntent().getLongExtra(EXTRA_START_MS, -1L);
        long retention = getIntent().getLongExtra(EXTRA_RETENTION_MS, PlaybackResumeStore.RETENTION_MS);
        server = textExtra(EXTRA_SERVER);
        folder = textExtra(EXTRA_FOLDER);
        host = textExtra(EXTRA_HOST);
        nextTitle = textExtra(EXTRA_NEXT_TITLE);
        nextDurationMs = getIntent().getLongExtra(EXTRA_NEXT_DURATION, 0L);
        resumeStore = new PlaybackResumeStore(this, retention);
        if (uriValue == null || uriValue.isBlank()) {
            finish();
            return;
        }
        String shownTitle = titleValue == null || titleValue.isBlank() ? "Video" : titleValue;
        root.setContentDescription("Reproductor. " + shownTitle);
        buildOsd(shownTitle);
        createPlayer(Uri.parse(uriValue));
        showOverlay();
        root.requestFocus();
    }

    /** Código HTTP de la causa del error, o -1 si no hubo respuesta HTTP. */
    private static int httpStatusOf(Throwable error) {
        Throwable cause = error;
        for (int depth = 0; cause != null && depth < 8; depth++) {
            if (cause instanceof HttpDataSource.InvalidResponseCodeException) {
                return ((HttpDataSource.InvalidResponseCodeException) cause).responseCode;
            }
            cause = cause.getCause();
        }
        return -1;
    }

    private String textExtra(String name) {
        String value = getIntent().getStringExtra(name);
        return value == null ? "" : value;
    }

    // ---------------------------------------------------------------- ciclo de Media3

    private void createPlayer(Uri uri) {
        DefaultHttpDataSource.Factory httpFactory = new DefaultHttpDataSource.Factory()
                .setUserAgent(ClientIdentity.forDevice(this));
        DefaultMediaSourceFactory sourceFactory = new DefaultMediaSourceFactory(
                new DefaultDataSource.Factory(this, httpFactory)
        );
        player = new ExoPlayer.Builder(this).setMediaSourceFactory(sourceFactory).build();
        player.setAudioAttributes(AudioAttributes.DEFAULT, true);
        player.setHandleAudioBecomingNoisy(true);
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_READY) updatePlaybackUi();
                // Al terminar no queda en «en pausa»: se devuelve el resultado y la biblioteca decide.
                if (playbackState == Player.STATE_ENDED) mainHandler.post(() -> finishWithResult(true));
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                updatePlaybackUi();
                // Reproduciendo, el OSD se oculta a su tiempo; en pausa se queda.
                if (overlay.getVisibility() == View.VISIBLE) scheduleAutoHide();
            }

            @Override
            public void onTracksChanged(Tracks tracks) {
                if (trackPanelOpen) rebuildTracks(false);
                updateTechLine();
            }

            @Override
            public void onVideoSizeChanged(androidx.media3.common.VideoSize videoSize) {
                updateTechLine();
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                handlePlayerError(error);
            }
        });
        player.setMediaItem(MediaItem.fromUri(uri));
        long resumePosition = 0L;
        if (startMs >= 0L) {
            resumePosition = startMs;
        } else {
            PlaybackResumeStore.ResumePoint saved = resumeKey == null
                    ? null
                    : resumeStore.get(resumeKey, System.currentTimeMillis());
            if (saved != null) {
                resumePosition = saved.positionMs;
                if (declaredDurationMs <= 0L && saved.durationMs > 0L) {
                    declaredDurationMs = saved.durationMs;
                }
            }
        }
        player.seekTo(resumePosition);
        player.prepare();
        player.play();
        mainHandler.removeCallbacks(saveResumePoint);
        mainHandler.postDelayed(saveResumePoint, RESUME_SAVE_INTERVAL_MS);
    }

    private void handlePlayerError(PlaybackException error) {
        // El código técnico va al log; en pantalla, causa legible + explicación + Reintentar.
        Log.w(TAG, "Error de reproducción: " + error.getErrorCodeName(), error);
        PlaybackErrorPresentation presentation = PlaybackErrorPresentation.of(
                error.getErrorCodeName(), httpStatusOf(error));
        closeTracksForError();
        errorActive = true;
        showErrorState(presentation);
        showOverlay();
    }

    private void retryPlayback() {
        if (!errorActive || player == null) return;
        errorActive = false;
        showNormalControls();
        if (root != null) root.requestFocus();
        // Reintento explícito sobre el mismo player: sin duplicar listeners ni recrear la fuente.
        player.prepare();
        player.play();
        showOverlay();
        updatePlaybackUi();
    }

    private void updateTechLine() {
        if (player == null) return;
        Format video = player.getVideoFormat();
        Format audio = player.getAudioFormat();
        List<String> parts = new ArrayList<>();
        if (video != null && video.width > 0 && video.height > 0) {
            parts.add(video.width + " × " + video.height);
        }
        String videoCodec = PlaybackUiFormatter.friendlyCodec(
                video == null ? null : video.sampleMimeType,
                video == null ? null : video.codecs
        );
        if (!"—".equals(videoCodec)) parts.add(videoCodec);
        if (audio != null) {
            String audioCodec = PlaybackUiFormatter.friendlyCodec(audio.sampleMimeType, audio.codecs);
            String channels = PlaybackUiFormatter.audioChannels(audio.channelCount);
            String audioText = ("—".equals(audioCodec) ? "" : audioCodec)
                    + (channels.isEmpty() ? "" : " " + channels);
            if (!audioText.trim().isEmpty()) parts.add(audioText.trim());
        }
        String line = DlnaMediaFormat.join(parts, " · ");
        techView.setText(line);
        techView.setVisibility(line.isEmpty() ? View.GONE : View.VISIBLE);
    }

    // ---------------------------------------------------------------- OSD: mostrar y ocultar

    /** Muestra el OSD completo y, si el video suena, lo programa para ocultarse. */
    private void showOverlay() {
        overlay.setVisibility(View.VISIBLE);
        mainHandler.removeCallbacks(updateProgress);
        updateProgress.run();
        scheduleAutoHide();
    }

    /** Oculta a los 4,5 s solo mientras el video se reproduce; en pausa el OSD se queda. */
    private void scheduleAutoHide() {
        mainHandler.removeCallbacks(hideOverlay);
        boolean playing = player != null && player.isPlaying();
        if (OsdPolicy.shouldAutoHide(playing, trackPanelOpen, errorActive)) {
            mainHandler.postDelayed(hideOverlay, OVERLAY_TIMEOUT_MS);
        }
    }

    private long playbackDuration() {
        if (player == null) return declaredDurationMs;
        long duration = player.getDuration();
        return duration <= 0L || duration == C.TIME_UNSET ? declaredDurationMs : duration;
    }

    private void updatePlaybackUi() {
        long now = System.currentTimeMillis();
        clockView.setText(clockFormat.format(new Date(now)));
        long minute = now / 60_000L;
        if (minute != lastDateMinute) {
            lastDateMinute = minute;
            dateView.setText(TvChrome.longDate());
        }
        if (player == null || errorActive) return;
        long duration = playbackDuration();
        long position = Math.max(0L, player.getCurrentPosition());
        boolean playing = player.isPlaying();
        boolean known = duration > 0L && duration != C.TIME_UNSET;
        helpPlayLabel.setText(PlaybackUiFormatter.playPauseLabel(playing));
        pauseBadge.setVisibility(OsdPolicy.showsPausedBadge(playing, false)
                ? View.VISIBLE : View.GONE);
        updateTimeline(position, duration, known);
        if (known) updateTechLine();
    }

    private void updateTimeline(long positionMs, long durationMs, boolean known) {
        long shown = known ? Math.min(positionMs, durationMs) : positionMs;
        timeCurrent.setText(DlnaMediaFormat.duration(shown));
        if (known) {
            timeSlash.setVisibility(View.VISIBLE);
            timeTotal.setVisibility(View.VISIBLE);
            timeTotal.setText(DlnaMediaFormat.duration(durationMs));
            timeRemaining.setVisibility(View.VISIBLE);
            timeRemaining.setText(PlaybackUiFormatter.remainingLine(positionMs, durationMs));
            progressFraction = PlaybackMath.fraction(positionMs, durationMs);
            barBox.setContentDescription("Progreso de reproducción, "
                    + DlnaMediaFormat.percent(positionMs, durationMs) + " %");
        } else {
            // Sin duración conocida se conserva el comportamiento anterior: solo la posición.
            timeSlash.setVisibility(View.GONE);
            timeTotal.setVisibility(View.GONE);
            timeRemaining.setVisibility(View.GONE);
            progressFraction = 0f;
            barBox.setContentDescription("Progreso de reproducción");
        }
        applyProgress();
    }

    private void applyProgress() {
        if (barBox == null || barFill == null || barKnob == null || barHalo == null) return;
        int width = barBox.getWidth();
        if (width <= 0) return;
        int center = Math.round(progressFraction * width);
        ViewGroup.LayoutParams fillParams = barFill.getLayoutParams();
        if (fillParams.width != center) {
            fillParams.width = center;
            barFill.setLayoutParams(fillParams);
        }
        barKnob.setTranslationX(center - d(9.3f) / 2f);
        barHalo.setTranslationX(center - d(17.3f) / 2f);
    }

    private void seekBy(long deltaMs) {
        if (player == null || errorActive) return;
        long target = PlaybackMath.clampSeekPosition(
                player.getCurrentPosition(),
                deltaMs,
                playbackDuration()
        );
        player.seekTo(target);
        showOverlay();
    }

    private void togglePlayPause() {
        if (player == null || errorActive) return;
        if (player.isPlaying()) player.pause();
        else player.play();
        savePlaybackPosition();
        // En pausa el OSD se queda para mostrar «en pausa»; al reproducir se oculta a su tiempo.
        showOverlay();
    }

    // ---------------------------------------------------------------- audio y subtítulos

    private void openTracks() {
        if (player == null || !OsdPolicy.canOpenTracks(errorActive)) return;
        trackPanelOpen = true;
        overlay.setVisibility(View.VISIBLE);
        trackPanel.setTranslationY(0f);
        trackPanel.setVisibility(View.VISIBLE);
        rebuildTracks(true);
        showOverlay();
        focusCurrentTrackRow();
        keepTrackPanelClearOfOsd();
        trackPanel.post(() -> {
            if (trackPanelOpen) focusCurrentTrackRow();
        });
    }

    private void closeTracks() {
        if (!trackPanelOpen && trackPanel.getVisibility() != View.VISIBLE) return;
        trackPanelOpen = false;
        trackPanel.setVisibility(View.GONE);
        trackPanel.setTranslationY(0f);
        if (root != null) root.requestFocus();
        showOverlay();
    }

    private void closeTracksForError() {
        if (trackPanel != null) {
            trackPanelOpen = false;
            trackPanel.setVisibility(View.GONE);
            trackPanel.setTranslationY(0f);
        }
        if (root != null) root.requestFocus();
    }

    /**
     * Reconstruye el panel con las pistas reales de Media3. {@code opening} reinicia el foco
     * en la pista seleccionada; en cambios posteriores conserva columna y cursor.
     */
    private void rebuildTracks(boolean opening) {
        if (player == null) return;
        choices.clear();
        List<TrackChoice> audio = new ArrayList<>();
        List<TrackChoice> subtitles = new ArrayList<>();
        Tracks currentTracks = player.getCurrentTracks();
        subtitles.add(TrackChoice.off(!currentTracks.isTypeSelected(C.TRACK_TYPE_TEXT)));
        for (Tracks.Group group : currentTracks.getGroups()) {
            int type = group.getType();
            if (type != C.TRACK_TYPE_AUDIO && type != C.TRACK_TYPE_TEXT) continue;
            for (int i = 0; i < group.getMediaTrackGroup().length; i++) {
                if (!group.isTrackSupported(i)) continue;
                Format format = group.getTrackFormat(i);
                TrackChoice choice = TrackChoice.track(group, i, format, group.isTrackSelected(i));
                if (type == C.TRACK_TYPE_AUDIO) audio.add(choice);
                else subtitles.add(choice);
            }
        }
        choices.add(audio);
        choices.add(subtitles);
        int selectedAudio = selectedIndex(audio, 0);
        int selectedSubtitle = selectedIndex(subtitles, 0);
        if (opening) {
            panelState.open(audio.size(), subtitles.size(), selectedAudio, selectedSubtitle);
        } else {
            panelState.sync(audio.size(), subtitles.size(), selectedAudio, selectedSubtitle);
        }
        rebuildTrackColumns(audio, subtitles);
        refreshTrackSelection();
        updateTrackColumnHeaders();
        if (trackPanelOpen) {
            focusCurrentTrackRow();
            keepTrackPanelClearOfOsd();
        }
    }

    private static int selectedIndex(List<TrackChoice> list, int fallback) {
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).selected) return i;
        }
        return fallback;
    }

    private void rebuildTrackColumns(List<TrackChoice> audio, List<TrackChoice> subtitles) {
        trackColumns.removeAllViews();
        trackRows.clear();
        trackRows.add(new ArrayList<>());
        trackRows.add(new ArrayList<>());
        trackColumnLabels[0] = null;
        trackColumnLabels[1] = null;

        LinearLayout first = buildTrackColumn(TrackPanelState.AUDIO, "AUDIO", audio);
        LinearLayout second = buildTrackColumn(TrackPanelState.SUBTITLES, "SUBTÍTULOS", subtitles);
        trackColSecond = second;
        trackColumns.addView(first, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f));
        trackColumns.addView(second, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f));
    }

    private LinearLayout buildTrackColumn(int group, String labelText, List<TrackChoice> items) {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(d(10.7f), d(8.7f), d(10.7f), d(10.7f));
        if (group == TrackPanelState.SUBTITLES) {
            column.setBackground(new LeftRuleDrawable(TvUi.LINE, d(1f)));
        }

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(d(5.3f), 0, d(5.3f), d(5.3f));

        TextView label = TvUi.mono(this, upper(labelText), 9f, TvUi.INK_3, TvUi.W_SEMIBOLD);
        label.setSingleLine(true);
        label.setLetterSpacing(0.14f);
        trackColumnLabels[group] = label;
        head.addView(label, wrapParams());

        View spacer = new View(this);
        head.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView count = TvUi.mono(this,
                upper(PlaybackUiFormatter.trackCountLabel(items.size())),
                8.7f, TvUi.INK_4, TvUi.W_MEDIUM);
        count.setSingleLine(true);
        count.setLetterSpacing(0.04f);
        head.addView(count, wrapParams());
        column.addView(head, matchWrapParams());
        column.addView(buildTrackList(group, items));
        return column;
    }

    private View buildTrackList(int group, List<TrackChoice> items) {
        if (items.isEmpty()) {
            TextView empty = TvUi.mono(this,
                    group == TrackPanelState.AUDIO ? "Sin pistas de audio" : "Sin subtítulos",
                    9.3f, TvUi.INK_4, TvUi.W_REGULAR);
            empty.setPadding(d(5.3f), d(7f), d(5.3f), d(7f));
            empty.setLayoutParams(matchWrapParams());
            return empty;
        }

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < items.size(); i++) {
            TrackRow row = buildTrackRow(group, i, items.get(i));
            trackRows.get(group).add(row);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    MATCH_PARENT, d(TRACK_ROW_HEIGHT_DP));
            if (i > 0) rowParams.topMargin = d(1.3f);
            list.addView(row.view, rowParams);
        }

        // Hasta seis filas visibles; con más pistas la columna hace scroll y el foco la sigue.
        int rows = items.size();
        int rowHeight = d(TRACK_ROW_HEIGHT_DP);
        int gap = d(1.3f);
        int contentHeight = rows * rowHeight + Math.max(0, rows - 1) * gap;
        int cap = TRACK_MAX_VISIBLE_ROWS * rowHeight + (TRACK_MAX_VISIBLE_ROWS - 1) * gap;

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setFocusable(false);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        scroll.addView(list, new FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        scroll.setLayoutParams(new LinearLayout.LayoutParams(MATCH_PARENT, Math.min(contentHeight, cap)));
        return scroll;
    }

    private TrackRow buildTrackRow(int group, int index, TrackChoice choice) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(d(6.7f), 0, d(6.7f), 0);
        row.setBackground(trackRowBackground());
        row.setFocusable(true);
        row.setFocusableInTouchMode(false);
        row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        disableDefaultFocusHighlight(row);
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);

        FrameLayout dotBox = new FrameLayout(this);
        dotBox.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        View dot = new View(this);
        dot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams dotParams = new FrameLayout.LayoutParams(d(5.3f), d(5.3f));
        dotParams.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        dotBox.addView(dot, dotParams);
        row.addView(dotBox, new LinearLayout.LayoutParams(d(13.3f), WRAP_CONTENT));

        TextView name = TvUi.sans(this, choice.name, 14f, TvUi.INK_2, TvUi.W_SEMIBOLD);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(name, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f));

        TextView detail = TvUi.mono(this, choice.detail, 9.3f, TvUi.INK_3, TvUi.W_REGULAR);
        detail.setSingleLine(true);
        detail.setLetterSpacing(0.01f);
        detail.setEllipsize(TextUtils.TruncateAt.END);
        detail.setGravity(Gravity.END);
        detail.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams detailParams = wrapParams();
        detailParams.leftMargin = d(6f);
        row.addView(detail, detailParams);

        final TrackRow trackRow = new TrackRow(group, index, row, dot, name, detail);
        row.setOnFocusChangeListener((view, hasFocus) -> {
            if (hasFocus) {
                panelState.focus(group, index);
                updateTrackColumnHeaders();
            }
            updateTrackRowAppearance(trackRow);
        });
        // Solo para toque/TalkBack; OK y DPAD_CENTER se consumen en dispatchKeyEvent.
        row.setOnClickListener(view -> chooseTrack(group, index));
        return trackRow;
    }

    private Drawable trackRowBackground() {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused},
                TvUi.shape(this, TvUi.SIGNAL, Color.TRANSPARENT, 0, 2.7f));
        states.addState(new int[]{android.R.attr.state_pressed},
                TvUi.shape(this, TvUi.SIGNAL, Color.TRANSPARENT, 0, 2.7f));
        states.addState(new int[]{},
                TvUi.shape(this, Color.TRANSPARENT, Color.TRANSPARENT, 0, 2.7f));
        return states;
    }

    private void refreshTrackSelection() {
        for (List<TrackRow> column : trackRows) {
            for (TrackRow row : column) {
                updateTrackRowAppearance(row);
            }
        }
    }

    private void updateTrackRowAppearance(TrackRow row) {
        boolean focused = row.view.isFocused();
        boolean selected = panelState.selected(row.group) == row.index;
        row.name.setTextColor(focused ? TvUi.SIGNAL_INK : TvUi.INK_2);
        row.detail.setTextColor(focused ? FOCUS_INK_88 : TvUi.INK_3);
        row.dot.setBackground(dotDrawable(focused, selected));
        row.view.setSelected(selected);
        StringBuilder description = new StringBuilder();
        description.append(row.group == TrackPanelState.AUDIO ? "Audio: " : "Subtítulos: ");
        description.append(row.name.getText());
        if (row.detail.getText().length() > 0) {
            description.append(". ").append(row.detail.getText());
        }
        if (selected) description.append(". Seleccionada");
        row.view.setContentDescription(description.toString());
    }

    private Drawable dotDrawable(boolean focused, boolean selected) {
        if (focused) {
            return selected
                    ? TvUi.shape(this, TvUi.SIGNAL_INK, Color.TRANSPARENT, 0, 50f)
                    : TvUi.shape(this, Color.TRANSPARENT, TvUi.SIGNAL_INK, 1, 50f);
        }
        return selected
                ? TvUi.shape(this, TvUi.SIGNAL_HI, Color.TRANSPARENT, 0, 50f)
                : TvUi.shape(this, Color.TRANSPARENT, TvUi.INK_4, 1, 50f);
    }

    private void updateTrackColumnHeaders() {
        for (int g = 0; g < 2; g++) {
            TextView label = trackColumnLabels[g];
            if (label != null) {
                label.setTextColor(g == panelState.group() ? TvUi.SIGNAL_HI : TvUi.INK_3);
            }
        }
    }

    /** Lleva el foco Android real a la fila que marca el estado del panel. */
    private void focusCurrentTrackRow() {
        if (!trackPanelOpen || trackRows.size() < 2) return;
        int group = panelState.group();
        int index = panelState.cursor();
        List<TrackRow> rows = trackRows.get(group);
        if (index < 0 || index >= rows.size()) return;
        LinearLayout view = rows.get(index).view;
        if (!view.isFocused()) view.requestFocus();
    }

    /** Si el título ocupa dos líneas, sube el panel lo justo para no tapar el contexto. */
    private void keepTrackPanelClearOfOsd() {
        if (trackPanel == null || mainColumn == null) return;
        trackPanel.post(() -> {
            if (!trackPanelOpen || overlay.getHeight() <= 0 || mainColumn.getHeight() <= 0) return;
            int[] overlayLocation = new int[2];
            int[] mainLocation = new int[2];
            overlay.getLocationInWindow(overlayLocation);
            mainColumn.getLocationInWindow(mainLocation);
            int mainTop = mainLocation[1] - overlayLocation[1];
            int defaultBottom = overlay.getHeight() - d(TRACK_PANEL_BOTTOM_DP);
            int overlap = defaultBottom + d(11f) - mainTop;
            trackPanel.setTranslationY(overlap > 0 ? -overlap : 0f);
        });
    }

    private void moveTrack(int dx, int dy) {
        if (!trackPanelOpen) return;
        if (dx != 0) panelState.moveHorizontal(dx);
        else panelState.moveVertical(dy);
        updateTrackColumnHeaders();
        focusCurrentTrackRow();
    }

    private void chooseTrack(int group, int index) {
        if (player == null || !trackPanelOpen) return;
        if (group != TrackPanelState.AUDIO && group != TrackPanelState.SUBTITLES) return;
        List<TrackChoice> list = choices.get(group);
        if (list.isEmpty() || index < 0 || index >= list.size()) return;
        if (!panelState.focus(group, index)) return;
        TrackChoice choice = list.get(index);
        TrackSelectionParameters.Builder builder =
                player.getTrackSelectionParameters().buildUpon();
        if (choice.off) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT);
        } else if (choice.group.getType() == C.TRACK_TYPE_AUDIO) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                    .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                    .setOverrideForType(new TrackSelectionOverride(
                            choice.group.getMediaTrackGroup(), choice.index));
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                    .setOverrideForType(new TrackSelectionOverride(
                            choice.group.getMediaTrackGroup(), choice.index));
        }
        player.setTrackSelectionParameters(builder.build());
        panelState.select();
        refreshTrackSelection();
        updateTrackColumnHeaders();
        // El panel sigue abierto y el foco se queda en la fila elegida.
        focusCurrentTrackRow();
    }

    // ---------------------------------------------------------------- teclas

    @Override
    @SuppressLint("GestureBackNavigation")
    public boolean dispatchKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean repeat = event.getRepeatCount() > 0;

        // Panel de pistas: el foco real lo mueve la actividad y las teclas se consumen en
        // DOWN y UP para que la fila enfocada no repita un OK/DPAD_CENTER ni mueva el foco dos veces.
        if (trackPanelOpen) {
            boolean handled = true;
            switch (keyCode) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    if (down && !repeat) moveTrack(-1, 0);
                    break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (down && !repeat) moveTrack(1, 0);
                    break;
                case KeyEvent.KEYCODE_DPAD_UP:
                    if (down && !repeat) moveTrack(0, -1);
                    break;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (down && !repeat) moveTrack(0, 1);
                    break;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if (down && !repeat && player != null) {
                        chooseTrack(panelState.group(), panelState.cursor());
                    }
                    break;
                case KeyEvent.KEYCODE_BACK:
                    if (down) handleBackAction();
                    break;
                default:
                    handled = false;
                    break;
            }
            if (handled) return true;
            // Las teclas de reproducción (pausa, media) siguen funcionando con el panel abierto.
        }

        // Error: OK reintenta y Atrás vuelve a la biblioteca; el bloque no se oculta.
        if (errorActive) {
            switch (keyCode) {
                case KeyEvent.KEYCODE_BACK:
                    if (down) handleBackAction();
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if (down && !repeat) retryPlayback();
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                case KeyEvent.KEYCODE_INFO:
                case KeyEvent.KEYCODE_MEDIA_PLAY:
                case KeyEvent.KEYCODE_MEDIA_PAUSE:
                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                    if (down) showOverlay();
                    return true;
                default:
                    break;
            }
            return super.dispatchKeyEvent(event);
        }

        if (down) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                    || keyCode == KeyEvent.KEYCODE_MEDIA_REWIND
                    || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                    || keyCode == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD) {
                long step = event.getRepeatCount() >= 5 ? SEEK_FAST_STEP_MS : SEEK_STEP_MS;
                boolean backward = keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                        || keyCode == KeyEvent.KEYCODE_MEDIA_REWIND;
                seekBy(backward ? -step : step);
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                if (!repeat) togglePlayPause();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                if (!repeat) openTracks();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                if (!repeat) handleBackAction();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_INFO) {
                if (!repeat) showOverlay();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE) {
                if (player != null && !repeat) {
                    player.pause();
                    savePlaybackPosition();
                    showOverlay();
                }
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY) {
                if (player != null && !repeat) {
                    player.play();
                    showOverlay();
                }
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
                if (player != null && !repeat) togglePlayPause();
                return true;
            }
            // Cualquier otra tecla (volumen, Menú, ▼…) revela el OSD si estaba oculto.
            if (!repeat && overlay.getVisibility() != View.VISIBLE) showOverlay();
        }
        return super.dispatchKeyEvent(event);
    }

    private void registerBackCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    this::handleBackAction
            );
        }
    }

    /**
     * Atrás: cierra el panel de pistas; si el OSD está a la vista, lo oculta; y otra vez cierra
     * el video. En error sale directamente a la biblioteca, como anuncia su ayuda.
     */
    private void handleBackAction() {
        long now = SystemClock.uptimeMillis();
        if (now - lastBackActionMs < 250L) return;
        lastBackActionMs = now;
        OsdPolicy.BackAction action = OsdPolicy.backAction(
                trackPanelOpen, overlay.getVisibility() == View.VISIBLE, errorActive);
        switch (action) {
            case CLOSE_TRACKS:
                closeTracks();
                break;
            case HIDE_OSD:
                hideOverlay.run();
                break;
            case EXIT:
            default:
                finishWithResult(false);
                break;
        }
    }

    /**
     * Cierra el reproductor y devuelve a la biblioteca si el video terminó ({@code ended}) o si
     * se cerró a mano. La biblioteca lee la clave del video para decidir qué sigue.
     */
    private void finishWithResult(boolean ended) {
        if (finishing) return;
        finishing = true;
        savePlaybackPosition();
        Intent result = new Intent()
                .putExtra(EXTRA_RESULT_KEY, resumeKey == null ? "" : resumeKey)
                .putExtra(EXTRA_RESULT_ENDED, ended);
        setResult(RESULT_OK, result);
        releasePlayer();
        finish();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus && player != null) {
            player.pause();
            savePlaybackPosition();
        }
    }

    @Override
    protected void onPause() {
        if (player != null) {
            player.pause();
            savePlaybackPosition();
        }
        super.onPause();
    }

    @Override
    protected void onStop() {
        releasePlayer();
        super.onStop();
        if (!isFinishing() && !isChangingConfigurations()) finish();
    }

    @Override
    public void onConfigurationChanged(@NonNull Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        enterImmersiveMode();
    }

    private void enterImmersiveMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.hide(WindowInsets.Type.systemBars());
                controller.setSystemBarsBehavior(
                        WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                );
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            );
        }
    }

    private void releasePlayer() {
        mainHandler.removeCallbacksAndMessages(null);
        if (player == null) return;
        savePlaybackPosition();
        player.pause();
        player.stop();
        playerView.setPlayer(null);
        player.release();
        player = null;
    }

    private void savePlaybackPosition() {
        if (resumeStore == null || resumeKey == null || resumeKey.isBlank() || player == null) {
            return;
        }
        long duration = playbackDuration();
        long position = Math.max(0L, player.getCurrentPosition());
        long savedAt = System.currentTimeMillis();
        // Síncrono: al volver, la biblioteca lee el avance en onResume y no debe ir detrás de un hilo.
        resumeStore.save(resumeKey, position, duration, savedAt);
    }

    @Override
    protected void onDestroy() {
        releasePlayer();
        resumeExecutor.shutdown();
        super.onDestroy();
    }

    // ---------------------------------------------------------------- construcción visual

    private void buildOsd(String shownTitle) {
        osdRoot = new LinearLayout(this);
        osdRoot.setOrientation(LinearLayout.VERTICAL);
        osdRoot.setPadding(d(37.3f), d(22.7f), d(37.3f), d(28f));
        osdRoot.setClipChildren(false);
        osdRoot.setClipToPadding(false);
        overlay.addView(osdRoot, new FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT));

        osdRoot.addView(buildTopRow(), new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));
        View spacer = new View(this);
        osdRoot.addView(spacer, new LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f));
        osdRoot.addView(buildBottomRow(shownTitle), new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));

        buildTrackPanel();
    }

    private LinearLayout buildTopRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);

        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.HORIZONTAL);
        brand.setGravity(Gravity.CENTER_VERTICAL);

        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.ic_vibedlna);
        mark.setColorFilter(TvUi.INK);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        brand.addView(mark, new LinearLayout.LayoutParams(d(20.7f), d(20.7f)));

        TextView word = TvUi.text(this, "VibeDLNA", 16f, TvUi.INK, TvUi.W_EXTRABOLD, true);
        word.setLetterSpacing(-0.026f);
        LinearLayout.LayoutParams wordParams = wrapParams();
        wordParams.leftMargin = d(6.7f);
        brand.addView(word, wordParams);

        View divider = new View(this);
        divider.setBackgroundColor(INK_DIVIDER);
        divider.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(d(1f), d(13.3f));
        dividerParams.leftMargin = d(8.7f);
        dividerParams.rightMargin = d(8.7f);
        brand.addView(divider, dividerParams);

        TextView chip = TvUi.mono(this, "REPRODUCTOR", 9.3f, TvUi.INK_2, TvUi.W_MEDIUM);
        chip.setSingleLine(true);
        chip.setLetterSpacing(0.16f);
        brand.addView(chip, wrapParams());
        row.addView(brand, wrapParams());

        View spacer = new View(this);
        row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        LinearLayout clockBlock = new LinearLayout(this);
        clockBlock.setOrientation(LinearLayout.VERTICAL);
        clockBlock.setGravity(Gravity.END);

        clockView = TvUi.mono(this, "00:00", 22.7f, TvUi.INK, TvUi.W_SEMIBOLD);
        clockView.setLetterSpacing(-0.035f);
        clockView.setSingleLine(true);
        clockView.setGravity(Gravity.END);
        clockView.setFontFeatureSettings("tnum");
        clockBlock.addView(clockView, wrapParams());

        dateView = TvUi.mono(this, TvChrome.longDate(), 9.3f, TvUi.INK_2, TvUi.W_REGULAR);
        dateView.setLetterSpacing(0.12f);
        dateView.setSingleLine(true);
        dateView.setGravity(Gravity.END);
        LinearLayout.LayoutParams dateParams = wrapParams();
        dateParams.topMargin = d(2.7f);
        clockBlock.addView(dateView, dateParams);
        row.addView(clockBlock, wrapParams());
        return row;
    }

    private LinearLayout buildBottomRow(String shownTitle) {
        bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.BOTTOM);
        bottomRow.setClipChildren(false);

        mainColumn = new LinearLayout(this);
        mainColumn.setOrientation(LinearLayout.VERTICAL);
        mainColumn.setClipChildren(false);
        LinearLayout.LayoutParams mainParams = new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f);
        mainParams.rightMargin = d(36f);
        bottomRow.addView(mainColumn, mainParams);

        contextView = TvUi.mono(this, "", 10f, TvUi.SIGNAL_HI, TvUi.W_MEDIUM);
        contextView.setLetterSpacing(0.12f);
        contextView.setSingleLine(true);
        contextView.setEllipsize(TextUtils.TruncateAt.END);
        contextView.setAllCaps(true);
        String contextServer = server.isEmpty() ? host : server;
        String contextText = PlaybackUiFormatter.contextLine(contextServer, folder);
        contextView.setText(contextText);
        contextView.setVisibility(contextText.isEmpty() ? View.GONE : View.VISIBLE);
        mainColumn.addView(contextView, matchWrapParams());

        titleView = TvUi.sans(this, shownTitle, 45.3f, TvUi.INK, TvUi.W_EXTRABOLD);
        titleView.setLetterSpacing(-0.035f);
        titleView.setMaxLines(2);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setLineSpacing(0f, 1.02f);
        titleView.setShadowLayer(Math.max(1f, d(9f)), 0f, d(1f), 0x52000000);
        LinearLayout.LayoutParams titleParams = matchWrapParams();
        titleParams.topMargin = d(5.3f);
        mainColumn.addView(titleView, titleParams);

        techView = TvUi.mono(this, "", 11.7f, TvUi.INK_2, TvUi.W_REGULAR);
        techView.setLetterSpacing(0.025f);
        techView.setSingleLine(true);
        techView.setEllipsize(TextUtils.TruncateAt.END);
        techView.setVisibility(View.GONE);
        LinearLayout.LayoutParams techParams = matchWrapParams();
        techParams.topMargin = d(6f);
        mainColumn.addView(techView, techParams);

        mainColumn.addView(buildTimelineBlock(), matchWrapParams());
        mainColumn.addView(buildErrorBlock());
        buildHelpRows();
        mainColumn.addView(helpNormal);
        mainColumn.addView(helpError);

        bottomRow.addView(buildSideColumn());
        return bottomRow;
    }

    private LinearLayout buildTimelineBlock() {
        timelineBlock = new LinearLayout(this);
        timelineBlock.setOrientation(LinearLayout.VERTICAL);
        timelineBlock.setClipChildren(false);

        barBox = new FrameLayout(this);
        barBox.setClipChildren(false);
        barBox.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        barBox.setContentDescription("Progreso de reproducción");
        barBox.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> applyProgress());

        View track = new View(this);
        track.setBackground(TvUi.shape(this, TRACK_BG, Color.TRANSPARENT, 0, 1.7f));
        FrameLayout.LayoutParams trackParams = new FrameLayout.LayoutParams(MATCH_PARENT, d(3.3f));
        trackParams.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        barBox.addView(track, trackParams);

        barFill = new View(this);
        barFill.setBackground(TvUi.shape(this, TvUi.SIGNAL, Color.TRANSPARENT, 0, 1.7f));
        FrameLayout.LayoutParams fillParams = new FrameLayout.LayoutParams(0, d(3.3f));
        fillParams.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        barBox.addView(barFill, fillParams);

        barHalo = new View(this);
        barHalo.setBackground(TvUi.shape(this, KNOB_HALO, Color.TRANSPARENT, 0, 50f));
        FrameLayout.LayoutParams haloParams = new FrameLayout.LayoutParams(d(17.3f), d(17.3f));
        haloParams.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        barBox.addView(barHalo, haloParams);

        barKnob = new View(this);
        barKnob.setBackground(TvUi.shape(this, TvUi.INK, Color.TRANSPARENT, 0, 50f));
        FrameLayout.LayoutParams knobParams = new FrameLayout.LayoutParams(d(9.3f), d(9.3f));
        knobParams.gravity = Gravity.CENTER_VERTICAL | Gravity.START;
        barBox.addView(barKnob, knobParams);

        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(MATCH_PARENT, d(17.3f));
        barParams.topMargin = d(7f);
        timelineBlock.addView(barBox, barParams);

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setGravity(Gravity.CENTER_VERTICAL);

        timeCurrent = TvUi.mono(this, "0:00", 14.7f, TvUi.INK, TvUi.W_SEMIBOLD);
        timeCurrent.setSingleLine(true);
        timeCurrent.setLetterSpacing(-0.01f);
        timeCurrent.setFontFeatureSettings("tnum");
        timeRow.addView(timeCurrent, wrapParams());

        timeSlash = TvUi.mono(this, "/", 14.7f, INK_FAINT, TvUi.W_MEDIUM);
        timeSlash.setSingleLine(true);
        LinearLayout.LayoutParams slashParams = wrapParams();
        slashParams.leftMargin = d(4.7f);
        slashParams.rightMargin = d(4.7f);
        timeRow.addView(timeSlash, slashParams);

        timeTotal = TvUi.mono(this, "0:00", 14.7f, TvUi.INK_2, TvUi.W_MEDIUM);
        timeTotal.setSingleLine(true);
        timeTotal.setLetterSpacing(-0.01f);
        timeTotal.setFontFeatureSettings("tnum");
        timeRow.addView(timeTotal, wrapParams());

        timeRemaining = TvUi.mono(this, "", 10f, TvUi.INK_2, TvUi.W_MEDIUM);
        timeRemaining.setSingleLine(true);
        timeRemaining.setAllCaps(true);
        timeRemaining.setLetterSpacing(0.06f);
        LinearLayout.LayoutParams remainParams = wrapParams();
        remainParams.leftMargin = d(10f);
        timeRow.addView(timeRemaining, remainParams);

        pauseBadge = TvUi.mono(this, "EN PAUSA", 9.3f, TvUi.SIGNAL_INK, TvUi.W_SEMIBOLD);
        pauseBadge.setSingleLine(true);
        pauseBadge.setLetterSpacing(0.1f);
        pauseBadge.setGravity(Gravity.CENTER);
        pauseBadge.setBackground(TvUi.shape(this, TvUi.SIGNAL, Color.TRANSPARENT, 0, 2f));
        pauseBadge.setPadding(d(6f), d(3.3f), d(6f), d(3.3f));
        pauseBadge.setVisibility(View.GONE);
        LinearLayout.LayoutParams badgeParams = wrapParams();
        badgeParams.leftMargin = d(10f);
        timeRow.addView(pauseBadge, badgeParams);

        timelineBlock.addView(timeRow, matchWrapParams());
        return timelineBlock;
    }

    private LinearLayout buildErrorBlock() {
        errorBlock = new LinearLayout(this);
        errorBlock.setOrientation(LinearLayout.HORIZONTAL);
        errorBlock.setGravity(Gravity.TOP);
        errorBlock.setVisibility(View.GONE);
        errorBlock.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        errorBlock.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams blockParams = matchWrapParams();
        blockParams.topMargin = d(13.3f);
        errorBlock.setLayoutParams(blockParams);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.player_warning);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(d(18.7f), d(18.7f));
        iconParams.topMargin = d(2f);
        iconParams.rightMargin = d(9.3f);
        errorBlock.addView(icon, iconParams);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        errorTitleView = TvUi.sans(this, "", 16f, TvUi.INK, TvUi.W_BOLD);
        errorTitleView.setLetterSpacing(-0.01f);
        errorTitleView.setLineSpacing(0f, 1.25f);
        texts.addView(errorTitleView, matchWrapParams());
        errorHintView = TvUi.sans(this, "", 11.3f, TvUi.INK_2, TvUi.W_REGULAR);
        errorHintView.setLineSpacing(0f, 1.45f);
        LinearLayout.LayoutParams hintParams = matchWrapParams();
        hintParams.topMargin = d(3.3f);
        texts.addView(errorHintView, hintParams);
        errorBlock.addView(texts, new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f));
        return errorBlock;
    }

    private void buildHelpRows() {
        helpNormal = new LinearLayout(this);
        helpNormal.setOrientation(LinearLayout.HORIZONTAL);
        helpNormal.setGravity(Gravity.CENTER_VERTICAL);
        addHelpItem(helpNormal, helpItem(
                keycapArrows(18.7f, 9.3f, TvUi.INK, KEY_BG, KEY_STROKE, 5.3f,
                        R.drawable.player_key_left, R.drawable.player_key_right),
                helpLabel("10 s")), false);
        addHelpItem(helpNormal, helpItem(
                keycapArrows(18.7f, 9.3f, TvUi.INK, KEY_BG, KEY_STROKE, 5.3f,
                        R.drawable.player_key_up),
                helpLabel("Audio y subtítulos")), false);
        helpPlayLabel = helpLabel("Pausa");
        addHelpItem(helpNormal, helpItem(
                keycapText("OK", 18.7f, 8.7f, KEY_BG, KEY_STROKE, TvUi.INK, 5.3f),
                helpPlayLabel), false);
        addHelpItem(helpNormal, helpItem(
                keycapText("ATRÁS", 18.7f, 8.7f, KEY_BG, KEY_STROKE, TvUi.INK, 5.3f),
                helpLabel("Ocultar controles")), true);
        LinearLayout.LayoutParams normalParams = matchWrapParams();
        normalParams.topMargin = d(14.7f);
        helpNormal.setLayoutParams(normalParams);

        helpError = new LinearLayout(this);
        helpError.setOrientation(LinearLayout.HORIZONTAL);
        helpError.setGravity(Gravity.CENTER_VERTICAL);
        addHelpItem(helpError, helpItem(
                keycapText("OK", 18.7f, 8.7f, KEY_BG, KEY_STROKE, TvUi.INK, 5.3f),
                helpLabel("Reintentar")), false);
        addHelpItem(helpError, helpItem(
                keycapText("ATRÁS", 18.7f, 8.7f, KEY_BG, KEY_STROKE, TvUi.INK, 5.3f),
                helpLabel("Volver a la biblioteca")), true);
        helpError.setVisibility(View.GONE);
        LinearLayout.LayoutParams errorParams = matchWrapParams();
        errorParams.topMargin = d(14.7f);
        helpError.setLayoutParams(errorParams);
    }

    private void addHelpItem(LinearLayout parent, LinearLayout item, boolean last) {
        LinearLayout.LayoutParams itemParams = wrapParams();
        if (!last) itemParams.rightMargin = d(14.7f);
        parent.addView(item, itemParams);
    }

    private LinearLayout helpItem(LinearLayout keycap, TextView label) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.addView(keycap, wrapParams());
        LinearLayout.LayoutParams labelParams = wrapParams();
        labelParams.leftMargin = d(5.3f);
        item.addView(label, labelParams);
        return item;
    }

    private TextView helpLabel(String text) {
        TextView label = TvUi.mono(this, text, 9.3f, TvUi.INK_2, TvUi.W_MEDIUM);
        label.setSingleLine(true);
        label.setLetterSpacing(0.035f);
        return label;
    }

    private LinearLayout keycapBase(float heightDp, int bg, int stroke, float padH) {
        LinearLayout keycap = new LinearLayout(this);
        keycap.setOrientation(LinearLayout.HORIZONTAL);
        keycap.setGravity(Gravity.CENTER);
        keycap.setMinimumHeight(d(heightDp));
        keycap.setBackground(TvUi.shape(this, bg, stroke, 1, 2f));
        keycap.setPadding(d(padH), 0, d(padH), 0);
        keycap.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return keycap;
    }

    private LinearLayout keycapText(String text, float heightDp, float textSp, int bg, int stroke,
                                    int color, float padH) {
        LinearLayout keycap = keycapBase(heightDp, bg, stroke, padH);
        TextView label = TvUi.mono(this, text, textSp, color, TvUi.W_SEMIBOLD);
        label.setSingleLine(true);
        label.setLetterSpacing(0.02f);
        label.setGravity(Gravity.CENTER);
        keycap.addView(label, wrapParams());
        return keycap;
    }

    private LinearLayout keycapArrows(float heightDp, float arrowDp, int arrowColor,
                                      int bg, int stroke, float padH, int... icons) {
        LinearLayout keycap = keycapBase(heightDp, bg, stroke, padH);
        for (int i = 0; i < icons.length; i++) {
            ImageView icon = new ImageView(this);
            icon.setImageResource(icons[i]);
            icon.setColorFilter(arrowColor);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(d(arrowDp), d(arrowDp));
            if (i > 0) iconParams.leftMargin = d(2f);
            keycap.addView(icon, iconParams);
        }
        return keycap;
    }

    private LinearLayout buildSideColumn() {
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setGravity(Gravity.BOTTOM);
        side.setMinimumHeight(d(75f));
        side.setPadding(d(18f), 0, 0, 0);
        side.setBackground(new LeftRuleDrawable(INK_RULE, d(1f)));
        side.setLayoutParams(new LinearLayout.LayoutParams(d(240f), WRAP_CONTENT));

        LinearLayout labelRow = new LinearLayout(this);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.player_play_mark);
        mark.setColorFilter(TvUi.SIGNAL_HI);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        labelRow.addView(mark, new LinearLayout.LayoutParams(d(9.3f), d(9.3f)));
        TextView label = TvUi.mono(this, "DESPUÉS", 9.3f, TvUi.SIGNAL_HI, TvUi.W_SEMIBOLD);
        label.setSingleLine(true);
        label.setLetterSpacing(0.14f);
        LinearLayout.LayoutParams labelParams = wrapParams();
        labelParams.leftMargin = d(4.7f);
        labelRow.addView(label, labelParams);
        side.addView(labelRow, matchWrapParams());

        nextTitleView = TvUi.sans(this, "", 20f, TvUi.INK, TvUi.W_BOLD);
        nextTitleView.setLetterSpacing(-0.02f);
        nextTitleView.setLineSpacing(0f, 1.14f);
        nextTitleView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleParams = matchWrapParams();
        titleParams.topMargin = d(4.7f);
        side.addView(nextTitleView, titleParams);

        nextMetaView = TvUi.mono(this, "", 10f, TvUi.INK_2, TvUi.W_REGULAR);
        nextMetaView.setLetterSpacing(0.015f);
        nextMetaView.setLineSpacing(0f, 1.45f);
        LinearLayout.LayoutParams metaParams = matchWrapParams();
        metaParams.topMargin = d(4.7f);
        side.addView(nextMetaView, metaParams);

        bindNextInfo();
        return side;
    }

    private void bindNextInfo() {
        if (nextTitle == null || nextTitle.trim().isEmpty()) {
            nextTitleView.setText("No hay otro video después de este.");
            nextTitleView.setMaxLines(3);
            String place = folder == null ? "" : folder.trim();
            nextMetaView.setText(place.isEmpty()
                    ? "Al terminar, vuelves a la biblioteca."
                    : "Al terminar, vuelves a " + place + ".");
            nextMetaView.setVisibility(View.VISIBLE);
        } else {
            nextTitleView.setText(nextTitle);
            nextTitleView.setMaxLines(2);
            if (nextDurationMs > 0L) {
                nextMetaView.setText(DlnaMediaFormat.duration(nextDurationMs));
                nextMetaView.setVisibility(View.VISIBLE);
            } else {
                nextMetaView.setText("");
                nextMetaView.setVisibility(View.GONE);
            }
        }
    }

    private void buildTrackPanel() {
        trackPanel = new FrameLayout(this);
        trackPanel.setVisibility(View.GONE);
        trackPanel.setBackground(TvUi.shape(this, PANEL_BG, TvUi.LINE_STRONG, 1, 5.3f));
        trackPanel.setElevation(d(16f));
        trackPanel.setFocusable(false);
        trackPanel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            trackPanel.setAccessibilityPaneTitle("Audio y subtítulos");
        }
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(d(747f), WRAP_CONTENT);
        panelParams.gravity = Gravity.BOTTOM | Gravity.START;
        panelParams.setMarginStart(d(37.3f));
        panelParams.bottomMargin = d(TRACK_PANEL_BOTTOM_DP);
        overlay.addView(trackPanel, panelParams);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        trackPanel.addView(content, new FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT));

        content.addView(buildTrackPanelHeader(), matchWrapParams());
        View headerRule = new View(this);
        headerRule.setBackgroundColor(TvUi.LINE);
        content.addView(headerRule, new LinearLayout.LayoutParams(MATCH_PARENT, d(1f)));

        trackColumns = new LinearLayout(this);
        trackColumns.setOrientation(LinearLayout.HORIZONTAL);
        trackColumns.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int height = b - t;
            if (height <= 0 || trackColSecond == null) return;
            ViewGroup.LayoutParams params = trackColSecond.getLayoutParams();
            if (params != null && params.height != height) {
                params.height = height;
                trackColSecond.setLayoutParams(params);
            }
        });
        content.addView(trackColumns, matchWrapParams());

        View footerRule = new View(this);
        footerRule.setBackgroundColor(TvUi.LINE);
        content.addView(footerRule, new LinearLayout.LayoutParams(MATCH_PARENT, d(1f)));

        TextView footer = TvUi.mono(this,
                "Se aplica al instante sobre la reproducción actual.",
                8.7f, TvUi.INK_4, TvUi.W_REGULAR);
        footer.setLetterSpacing(0.05f);
        footer.setSingleLine(true);
        footer.setPadding(d(14.7f), d(6f), d(14.7f), d(7.3f));
        content.addView(footer, matchWrapParams());
    }

    private LinearLayout buildTrackPanelHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(d(14.7f), d(10f), d(14.7f), d(10f));

        TextView title = TvUi.sans(this, "Audio y subtítulos", 16f, TvUi.INK, TvUi.W_EXTRABOLD);
        title.setSingleLine(true);
        title.setLetterSpacing(-0.015f);
        header.addView(title, wrapParams());

        View spacer = new View(this);
        header.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        LinearLayout hints = new LinearLayout(this);
        hints.setOrientation(LinearLayout.HORIZONTAL);
        hints.setGravity(Gravity.CENTER_VERTICAL);
        addHint(hints, keycapArrows(17.3f, 8.7f, TvUi.INK_2, TvUi.SURFACE_2,
                TvUi.LINE_STRONG, 4.7f, R.drawable.player_key_left, R.drawable.player_key_right),
                "GRUPO", false);
        addHint(hints, keycapArrows(17.3f, 8.7f, TvUi.INK_2, TvUi.SURFACE_2,
                TvUi.LINE_STRONG, 4.7f, R.drawable.player_key_up, R.drawable.player_key_down),
                "PISTA", false);
        addHint(hints, keycapText("OK", 17.3f, 8.7f, TvUi.SURFACE_2, TvUi.LINE_STRONG,
                TvUi.INK_2, 4.7f), "ELEGIR", false);
        addHint(hints, keycapText("ATRÁS", 17.3f, 8.7f, TvUi.SURFACE_2, TvUi.LINE_STRONG,
                TvUi.INK_2, 4.7f), "CERRAR", true);
        header.addView(hints, wrapParams());
        return header;
    }

    private void addHint(LinearLayout parent, LinearLayout keycap, String label, boolean last) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.addView(keycap, wrapParams());
        TextView text = TvUi.mono(this, label, 8.7f, TvUi.INK_3, TvUi.W_REGULAR);
        text.setSingleLine(true);
        text.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams textParams = wrapParams();
        textParams.leftMargin = d(3.3f);
        item.addView(text, textParams);
        LinearLayout.LayoutParams itemParams = wrapParams();
        if (!last) itemParams.rightMargin = d(5.3f);
        parent.addView(item, itemParams);
    }

    private void showErrorState(PlaybackErrorPresentation error) {
        errorBlock.setVisibility(View.VISIBLE);
        errorTitleView.setText(error.title);
        errorHintView.setText(error.detail);
        timelineBlock.setVisibility(View.GONE);
        helpNormal.setVisibility(View.GONE);
        helpError.setVisibility(View.VISIBLE);
        pauseBadge.setVisibility(View.GONE);
    }

    private void showNormalControls() {
        timelineBlock.setVisibility(View.VISIBLE);
        errorBlock.setVisibility(View.GONE);
        helpNormal.setVisibility(View.VISIBLE);
        helpError.setVisibility(View.GONE);
    }

    // ---------------------------------------------------------------- utilidades visuales

    private int d(float base) {
        return TvUi.dp(this, base);
    }

    private static String upper(String value) {
        return value == null ? "" : value.toUpperCase(SPANISH);
    }

    private static LinearLayout.LayoutParams wrapParams() {
        return new LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT);
    }

    private static LinearLayout.LayoutParams matchWrapParams() {
        return new LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT);
    }

    private static void disableDefaultFocusHighlight(View view) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            view.setDefaultFocusHighlightEnabled(false);
        }
    }

    /** Hilo vertical de 1 dp al borde izquierdo de una columna; se escala como el OSD. */
    private static final class LeftRuleDrawable extends Drawable {
        private final Paint paint = new Paint();
        private final int widthPx;

        LeftRuleDrawable(int color, int widthPx) {
            paint.setColor(color);
            this.widthPx = Math.max(1, widthPx);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            canvas.drawRect(0f, 0f, widthPx, getBounds().height(), paint);
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** Fila real del panel de pistas: vista enfocable, punto de selección y textos. */
    private final class TrackRow {
        final int group;
        final int index;
        final LinearLayout view;
        final View dot;
        final TextView name;
        final TextView detail;

        TrackRow(int group, int index, LinearLayout view, View dot, TextView name, TextView detail) {
            this.group = group;
            this.index = index;
            this.view = view;
            this.dot = dot;
            this.name = name;
            this.detail = detail;
        }
    }

    /** Una opción de audio o subtítulos; {@code off} es «Desactivados» en subtítulos. */
    private static final class TrackChoice {
        final String name;
        final String detail;
        final Tracks.Group group;
        final int index;
        final boolean selected;
        final boolean off;

        private TrackChoice(String name, String detail, Tracks.Group group, int index,
                            boolean selected, boolean off) {
            this.name = name;
            this.detail = detail;
            this.group = group;
            this.index = index;
            this.selected = selected;
            this.off = off;
        }

        static TrackChoice off(boolean selected) {
            return new TrackChoice("Desactivados", "Sin subtítulos", null, -1, selected, true);
        }

        static TrackChoice track(Tracks.Group group, int index, Format format, boolean selected) {
            String codec = PlaybackUiFormatter.friendlyCodec(format.sampleMimeType, format.codecs);
            if (group.getType() == C.TRACK_TYPE_AUDIO) {
                return new TrackChoice(
                        PlaybackUiFormatter.audioTrackName(format.language),
                        PlaybackUiFormatter.audioTrackDetail(codec, format.channelCount),
                        group, index, selected, false);
            }
            return new TrackChoice(
                    PlaybackUiFormatter.subtitleTrackName(format.language, index),
                    PlaybackUiFormatter.subtitleTrackDetail(codec),
                    group, index, selected, false);
        }
    }
}

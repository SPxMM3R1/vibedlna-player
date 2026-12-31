package cl.streambox.tv;

import android.annotation.SuppressLint;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pantallas de «Sala de proyección»: Recepción (servidores), Biblioteca 4 × 3 con selector de
 * raíz, Detalle, Opciones y los overlays de Menú D-pad y aviso de salir. Todo vive en esta
 * actividad; el reproductor es {@link PlayerActivity}.
 *
 * <p>El chasis (TopBar + cuerpo + HintBar) es {@link TvChrome}; la paleta, tipografía y foco son
 * {@link TvUi}. La grilla la gobierna {@link CardLayoutMath}.</p>
 */
public final class MainActivity extends Activity {
    private static final String TAG = "VibeDlnaMain";
    private static final String EXTRA_DEBUG_SERVER_URL = "debug_server_url";
    private static final long SEARCH_RETRY_MS = 15_000L;
    private static final int REQUEST_PLAYER = 41;
    /** Versión que muestran el menú y Acerca de (debe coincidir con versionName). */
    private static final String APP_VERSION = "0.5.0";
    /** «Sala de proyección»: margen lateral de la Biblioteca (52 px del prototipo × 2/3). */
    private static final int LIBRARY_MARGIN_DP = 35;
    /** Rail de carpetas: 326 px → 217 dp, con 42 px → 28 dp de separación y margen de 35 dp. */
    private static final int RAIL_WIDTH_DP = 217;
    /** Sangría de las subcarpetas de la carpeta abierta. */
    private static final int SUBFOLDER_INDENT_DP = 16;
    /** Fichas grandes del selector de raíz: dos columnas de 595 dp con 18 dp entre ellas (1208 dp). */
    private static final int ROOT_TILE_WIDTH_DP = 595;
    private static final int ROOT_TILE_GAP_DP = 18;
    private static final int ROOT_THUMB_HEIGHT_DP = 335;
    /** Posiciones verticales del héroe, la sección y la grilla respecto del cuerpo (base 1280 × 720). */
    private static final int HERO_TOP_DP = 8;
    private static final int HERO_TITLE_TOP_DP = 22;
    private static final int HERO_META_TOP_DP = 57;
    private static final int SECTION_TOP_DP = 79;
    private static final int GRID_BODY_TOP_DP = CardLayoutMath.GRID_TOP_DP - CardLayoutMath.TOPBAR_HEIGHT_DP;
    private static final int HERO_BAR_WIDTH_DP = 213;
    private static final int DETAIL_BAR_WIDTH_DP = 480;
    private static final int MENU_PANEL_WIDTH_DP = 520;
    private static final int MENU_PANEL_LEFT_DP = 37;
    private static final int MENU_PANEL_TOP_DP = 88;
    private static final int EXIT_PANEL_WIDTH_DP = 427;
    /** Velo de los overlays: rgba(4, 6, 5, 0,74). */
    private static final int PANEL_VEIL = 0xBD040605;
    private static final String NOTE = "VibeDLNA · Sala · DLNA local · 8210";

    private static final int SERVERS_NONE = 0;
    private static final int SERVERS_SEARCHING = 1;
    private static final int SERVERS_RESULTS = 2;
    private static final int SERVERS_EMPTY = 3;

    private static final String[][] SERVERS_HINTS = {
            {"▲ ▼", "Elegir emisora"},
            {"OK", "Entrar"},
            {"MENÚ", "Acciones"}
    };
    private static final String[][] SERVERS_SEARCHING_HINTS = {
            {"MENÚ", "Acciones"},
            {"ATRÁS", "Salir"}
    };
    private static final String[][] SERVERS_EMPTY_HINTS = {
            {"▲", "Menú"},
            {"OK", "Volver a buscar"},
            {"ATRÁS", "Salir"}
    };
    private static final String[][] LIBRARY_HINTS = {
            {"◀ ▶ ▲ ▼", "Mover foco"},
            {"OK", "Abrir"},
            {"ATRÁS", "Subir"},
            {"MENÚ", "Acciones"}
    };
    private static final String[][] LIBRARY_ROOT_HINTS = {
            {"◀ ▶", "Elegir carpeta"},
            {"OK", "Abrir"},
            {"ATRÁS", "Salir"},
            {"MENÚ", "Acciones"}
    };
    private static final String[][] LIBRARY_EMPTY_RAIL_HINTS = {
            {"◀", "Carpetas"},
            {"OK", "Volver a leer"},
            {"ATRÁS", "Subir"},
            {"MENÚ", "Acciones"}
    };
    private static final String[][] LIBRARY_EMPTY_MENU_HINTS = {
            {"◀ ▲", "Menú"},
            {"OK", "Volver a leer"},
            {"ATRÁS", "Salir"},
            {"MENÚ", "Acciones"}
    };
    private static final String[][] LIBRARY_LOADING_HINTS = {
            {"◀ ▶ ▲ ▼", "Mover foco"},
            {"MENÚ", "Acciones"}
    };
    private static final String[][] DETAIL_HINTS = {
            {"◀ ▶", "Elegir acción"},
            {"OK", "Confirmar"},
            {"ATRÁS", "Volver a la carpeta"},
            {"MENÚ", "Acciones"}
    };

    private enum Screen { SERVERS, LIBRARY, DETAIL, OPTIONS }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService dlnaExecutor = Executors.newFixedThreadPool(2);
    private final ExecutorService updateExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService thumbnailCacheExecutor = Executors.newSingleThreadExecutor();

    private final BrowseStack levels = new BrowseStack();
    private final List<List<VideoItem>> folderListStack = new ArrayList<>();
    private final List<DlnaServer> online = new ArrayList<>();
    /** Carpetas raíz del servidor actual (fichas del selector de raíz). */
    private List<VideoItem> rootFolders = new ArrayList<>();
    /** Entradas crudas de la raíz: carpetas y videos directos, para volver a «Inicio» sin releer. */
    private List<VideoItem> rootRawEntries = new ArrayList<>();
    private List<VideoItem> folders = new ArrayList<>();
    private List<VideoItem> videos = new ArrayList<>();
    /** Entradas crudas de la carpeta abierta, para reaplicar orden y filtro sin volver al servidor. */
    private List<VideoItem> rawFolderEntries = new ArrayList<>();
    /** La última lectura de la carpeta abierta falló: el error sigue a la vista al cambiar opciones. */
    private boolean folderLoadFailed;
    /** La lectura de la carpeta abierta vino incompleta (aviso ámbar en la cabecera de la grilla). */
    private boolean folderIncomplete;
    /** La lectura de la raíz vino incompleta (aviso en el selector de raíz). */
    private boolean rootIncomplete;
    /** Videos anunciados directamente en la raíz (para la cifra honesta del selector). */
    private int rootDirectVideoCount;

    private LibraryPreferences library;
    private PlayerSettings settings;
    private DlnaDiscovery discovery;
    private DlnaContentRepository contentRepository;
    private ThumbnailRepository thumbnailRepository;
    private PlaybackResumeStore resumeStore;
    private VideoAdapter adapter;
    private AppUpdater appUpdater;
    private OptionsScreen optionsScreen;
    private boolean supportedMimesLoaded;
    private Set<String> supportedMimes;

    private DlnaServer currentServer;
    private VideoItem selectedFolder;
    /** Clave del video que se reproduce; al volver del reproductor, la biblioteca lo busca. */
    private String playingKey = "";
    /** Tarjeta que debe recuperar el foco al volver a la biblioteca (null si no hace falta). */
    private String pendingFocusKey;
    private VideoItem detailEntry;
    private PlaybackResumeStore.ResumePoint detailPoint;
    private Screen screen = Screen.SERVERS;
    private Screen returnScreen = Screen.LIBRARY;
    /** URL de depuración (solo debug). Se conserva hasta registrarla con éxito. */
    private volatile String debugUrl;
    private volatile boolean debugRegistered;
    private boolean searching;
    /**
     * Android cerró la biblioteca mientras se veía un video (falta de memoria en la TV) y la
     * recreó al volver: se vuelve directo a la carpeta, sin pasar por la lista de servidores.
     */
    private boolean returningToLibrary;
    private static final String STATE_IN_LIBRARY = "in_library";
    private static final String STATE_PLAYING_KEY = "playing_key";
    private int discoveryGeneration;
    private int browseGeneration;
    private int backdropFlip;
    private String backdropToken = "";

    // ---------------------------------------------------------------- vistas de la actividad
    private FrameLayout root;
    private ImageView backdropA;
    private ImageView backdropB;
    private View rootVeil;
    private View rootLeftScrim;
    private View rootBottomScrim;
    private View focusRing;
    private LinearLayout screenServers;
    private LinearLayout screenLibrary;
    private LinearLayout screenDetail;
    private LinearLayout screenOptions;

    // Recepción
    private TvChrome.TopBar serversTopBar;
    private FrameLayout bodyServers;
    private LinearLayout hintServers;
    private TextView serversTitle;
    private TextView serversLede;
    private LinearLayout serversPanel;
    private LinearLayout serversList;
    private TextView serversRetryButton;
    private View serversSweep;
    private FrameLayout serversSweepTrack;
    private ObjectAnimator serversSweepAnimator;
    private int serversMode = SERVERS_NONE;

    // Biblioteca
    private TvChrome.TopBar libraryTopBar;
    private FrameLayout bodyLibrary;
    private LinearLayout hintLibrary;
    private FrameLayout libraryContent;
    private FrameLayout rootPickerPane;
    private LinearLayout rail;
    private TextView railCount;
    private TextView railServer;
    private LinearLayout folderList;
    private final List<View> railFocusables = new ArrayList<>();
    private final List<View> rootTiles = new ArrayList<>();
    private String rootFocusId;
    private boolean rootPicker;
    private boolean loadingLibrary;
    private String loadingFolderName;
    private String errorFolderName;
    private TextView heroContext;
    private TextView heroTitle;
    private TextView heroMeta;
    private LinearLayout heroRight;
    private LinearLayout heroResumeGroup;
    private TextView heroResumeLabel;
    private TextView heroPercent;
    private TextView heroTimes;
    private View heroBarFill;
    private LinearLayout heroFallbackGroup;
    private TextView heroFallbackLabel;
    private TextView heroFallbackMain;
    private TextView heroFallbackQuality;
    private TextView heroFallbackCaption;
    private TextView librarySection;
    private TextView libraryNotice;
    private TextView libraryHidden;
    private RecyclerView grid;
    private FrameLayout librarySkeleton;
    private FrameLayout libraryMessagePane;
    private ImageView messageIcon;
    private TextView messageTitle;
    private TextView messageDescription;
    private TextView libraryAction;
    private boolean libraryActionShown;

    // Detalle
    private TvChrome.TopBar detailTopBar;
    private FrameLayout bodyDetail;
    private LinearLayout hintDetail;
    private TextView detailEyebrow;
    private TextView detailTitle;
    private LinearLayout detailFacts;
    private TextView detailPercent;
    private View detailBarFill;
    private TextView detailProgress;
    private TextView detailResume;
    private TextView detailFromStart;
    private TextView detailBack;
    private TextView detailFile;
    private TextView detailTech;

    // Opciones
    private int optionsTab;
    private View optionsReturnFocus;
    /** Últimas estadísticas de miniaturas conocidas; -1 = aún no consultadas. */
    private long lastThumbnailCount = -1L;
    private long lastThumbnailBytes = -1L;

    // Menú
    private FrameLayout screenMenu;
    private LinearLayout menuList;
    private TextView menuContext;
    private final List<View> menuRows = new ArrayList<>();
    private final List<Runnable> menuActions = new ArrayList<>();
    private boolean menuOpen;
    private int menuFocus;
    /** Vista con foco al abrir el menú; se le devuelve el foco al cerrarlo. */
    private View menuReturnFocus;

    // Aviso de salir
    private FrameLayout screenExit;
    private LinearLayout exitList;
    private final List<View> exitRows = new ArrayList<>();
    private final List<Runnable> exitActions = new ArrayList<>();
    private boolean exitOpen;
    private int exitFocus;
    /** Atrás bajó con el aviso abierto; su subida (al soltar) es la que cierra el aviso. */
    private boolean exitBackDown;
    private View exitReturnFocus;
    /** Tecla de navegación ya atendida: su «soltar» se consume para no mover el foco dos veces. */
    private int navConsumedKey = KeyEvent.KEYCODE_UNKNOWN;
    /** La tecla Atrás se bajó y su «soltar» aún no llega (ver {@link #onBackInvoked}). */
    private boolean backKeyDown;

    private Dialog clearDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        library = new LibraryPreferences(this);
        settings = new PlayerSettings(this);
        resumeStore = new PlaybackResumeStore(this, settings.resumeRetentionMs());
        discovery = new DlnaDiscovery(this);
        contentRepository = new DlnaContentRepository(discovery);
        thumbnailRepository = new ThumbnailRepository(this, mainHandler);
        adapter = new VideoAdapter(thumbnailRepository, resumeStore, new VideoAdapter.Listener() {
            @Override
            public void onTileFocused(VideoItem entry, View thumbFrame) {
                // Una tarjeta de la lista anterior (que aún se dibuja mientras se reconstruye la
                // columna) no debe cambiar el detalle ni el marco de la carpeta nueva.
                if (screen != Screen.LIBRARY || indexOfVideo(entry.stableKey()) < 0) return;
                TvUi.ring(focusRing, thumbFrame, root, MainActivity.this);
                setHero(entry);
            }

            @Override
            public void onTileSelected(VideoItem entry) {
                openEntry(entry);
            }
        });
        adapter.setCompatibility(entry ->
                DlnaMediaFormat.unsupportedCodecs(entry.getMedia().codecs, supportedMimes()).isEmpty());
        TvUi.configureScale(this);
        buildRoot();
        registerBackCallback();
        enterImmersiveMode();

        if (isDebuggable()) {
            debugUrl = getIntent().getStringExtra(EXTRA_DEBUG_SERVER_URL);
        }
        appUpdater = new AppUpdater(this, updateExecutor, mainHandler);
        appUpdater.checkForUpdates(false);
        if (savedInstanceState != null && savedInstanceState.getBoolean(STATE_IN_LIBRARY, false)) {
            returningToLibrary = true;
            String key = savedInstanceState.getString(STATE_PLAYING_KEY, "");
            playingKey = key == null ? "" : key;
            if (!playingKey.isEmpty()) pendingFocusKey = playingKey;
        }
        discoverServers(true);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_IN_LIBRARY, screen == Screen.LIBRARY || returningToLibrary);
        outState.putString(STATE_PLAYING_KEY, playingKey);
    }

    // ---------------------------------------------------------------- construcción

    private void buildRoot() {
        root = new FrameLayout(this);
        root.setBackgroundColor(TvUi.ROOM);
        setContentView(root);

        backdropA = new ImageView(this);
        backdropB = new ImageView(this);
        for (ImageView backdrop : new ImageView[]{backdropA, backdropB}) {
            backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
            backdrop.setLayoutParams(new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
            ));
            root.addView(backdrop);
        }
        backdropB.setAlpha(0f);

        // La Biblioteca usa el fondo ambiente bajo un velo; el Detalle trae sus propios velos.
        rootVeil = new View(this);
        rootVeil.setBackgroundColor(0xA8000000);
        root.addView(rootVeil, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        rootLeftScrim = scrim(new int[]{0xDB000000, 0x99000000, 0x1A000000, 0x00000000},
                GradientDrawable.Orientation.LEFT_RIGHT);
        root.addView(rootLeftScrim);
        rootBottomScrim = scrim(new int[]{0xE6000000, 0x9E000000, 0x00000000},
                GradientDrawable.Orientation.BOTTOM_TOP);
        root.addView(rootBottomScrim);
        rootVeil.setVisibility(View.GONE);
        rootLeftScrim.setVisibility(View.GONE);
        rootBottomScrim.setVisibility(View.GONE);

        screenServers = screen();
        screenLibrary = screen();
        screenDetail = screen();
        screenOptions = screen();
        screenServers.setBackgroundColor(TvUi.ROOM);
        screenOptions.setBackgroundColor(TvUi.ROOM);
        root.addView(screenServers);
        root.addView(screenLibrary);
        root.addView(screenDetail);
        root.addView(screenOptions);

        buildServers();
        buildLibrary();
        buildDetail();
        buildOptions();

        // Marco crema de la tarjeta con foco (lo mueve TvUi.ring).
        GradientDrawable ringShape = new GradientDrawable();
        ringShape.setStroke(dp(2), TvUi.INK);
        ringShape.setCornerRadius(dp(7));
        ringShape.setColor(Color.TRANSPARENT);
        focusRing = new View(this);
        focusRing.setBackground(ringShape);
        focusRing.setAlpha(0f);
        root.addView(focusRing, new FrameLayout.LayoutParams(
                dp(100), dp(100), Gravity.TOP | Gravity.START));
        focusRing.bringToFront();

        // El menú y el aviso de salir van encima de todo: su velo tapa también el foco.
        buildMenu();
        buildExit();

        // El marco de la tarjeta se esconde al salir de la grilla.
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((oldFocus, newFocus) -> {
            boolean inGrid = newFocus != null && grid != null
                    && grid.findContainingViewHolder(newFocus) != null;
            if (!inGrid) TvUi.hide(focusRing);
        });
    }

    private LinearLayout screen() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
        ));
        layout.setVisibility(View.GONE);
        return layout;
    }

    private View scrim(int[] colors, GradientDrawable.Orientation orientation) {
        View view = new View(this);
        view.setBackground(new GradientDrawable(orientation, colors));
        view.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));
        return view;
    }

    private LinearLayout hintSlot() {
        LinearLayout slot = new LinearLayout(this);
        slot.setOrientation(LinearLayout.VERTICAL);
        return slot;
    }

    private void setHint(LinearLayout slot, String[][] hints, String note) {
        if (slot == null) return;
        slot.removeAllViews();
        slot.addView(TvChrome.hintBar(this, hints, note),
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(TvChrome.HINTBAR_HEIGHT_DP)));
    }

    private int dp(float value) {
        return TvUi.dp(this, value);
    }

    private TextView mono(String value, float sp, int color, int weight) {
        return TvUi.mono(this, value, sp, color, weight);
    }

    private TextView label(String value, float sp, int color, int weight, boolean singleLine) {
        return TvUi.text(this, value, sp, color, weight, singleLine);
    }

    private View hairline() {
        View line = new View(this);
        line.setBackgroundColor(TvUi.LINE);
        return line;
    }

    private GradientDrawable oval(int fill) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(fill);
        return drawable;
    }

    private GradientDrawable ovalStroke(int stroke, int widthDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.OVAL);
        drawable.setColor(Color.TRANSPARENT);
        drawable.setStroke(dp(widthDp), stroke);
        return drawable;
    }

    private void framePlace(FrameLayout parent, View view, int leftDp, int topDp, int widthDp) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                widthDp < 0 ? FrameLayout.LayoutParams.MATCH_PARENT : dp(widthDp),
                FrameLayout.LayoutParams.WRAP_CONTENT
        );
        params.leftMargin = dp(leftDp);
        params.topMargin = dp(topDp);
        parent.addView(view, params);
    }

    /**
     * Botón de la casa: naranja primario, contorno secundario, fantasma o peligro. El foco lo
     * pinta {@link TvUi#buttonBackground} y el texto/icono usan {@link TvUi#buttonTextColor}.
     */
    private TextView buttonText(String text, int kind, int iconRes, int heightDp, float sp) {
        TextView button = label(text, sp, TvUi.INK, TvUi.W_BOLD, true);
        button.setGravity(Gravity.CENTER);
        button.setFocusable(true);
        button.setFocusableInTouchMode(false);
        button.setBackground(TvUi.buttonBackground(this, kind));
        button.setTextColor(TvUi.buttonTextColor(kind));
        button.setPadding(dp(16), 0, dp(16), 0);
        button.setMinHeight(dp(heightDp));
        button.setMinWidth(dp(kind == TvUi.BUTTON_GHOST ? 0 : 76));
        button.setIncludeFontPadding(false);
        if (iconRes != 0) {
            Drawable icon = getDrawable(iconRes);
            if (icon != null) {
                icon = icon.mutate();
                int size = dp(15);
                icon.setBounds(0, 0, size, size);
                button.setCompoundDrawables(icon, null, null, null);
                button.setCompoundDrawablePadding(dp(8));
                button.setCompoundDrawableTintList(TvUi.buttonTextColor(kind));
            }
        }
        return button;
    }

    private TextView actionButton(String text, int kind, int iconRes) {
        return buttonText(text, kind, iconRes, 38, 12.7f);
    }

    // ---------------------------------------------------------------- recepción (servidores)

    private void buildServers() {
        serversTopBar = TvChrome.topBar(this, "Recepción / red local",
                TvChrome.LINK_SEARCHING, "", 0, this::openMenu);
        screenServers.addView(serversTopBar.getView(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(CardLayoutMath.TOPBAR_HEIGHT_DP)));
        bodyServers = new FrameLayout(this);
        screenServers.addView(bodyServers, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        hintServers = hintSlot();
        screenServers.addView(hintServers, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout columns = new LinearLayout(this);
        columns.setOrientation(LinearLayout.HORIZONTAL);
        columns.setGravity(Gravity.CENTER_VERTICAL);
        columns.setPadding(dp(51), 0, dp(48), 0);
        bodyServers.addView(columns, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout intro = new LinearLayout(this);
        intro.setOrientation(LinearLayout.VERTICAL);
        intro.setClipChildren(false);
        LinearLayout.LayoutParams introParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        introParams.rightMargin = dp(28);
        columns.addView(intro, introParams);

        serversTitle = TvUi.text(this, "", 78.7f, TvUi.INK, TvUi.W_EXTRABOLD, false);
        serversTitle.setLineSpacing(0, 0.86f);
        serversTitle.setLetterSpacing(-0.035f);
        serversTitle.setIncludeFontPadding(false);
        intro.addView(serversTitle);

        serversLede = TvUi.sans(this, "", 16f, TvUi.INK_2, TvUi.W_REGULAR);
        serversLede.setLineSpacing(0, 1.32f);
        serversLede.setMaxWidth(dp(450));
        LinearLayout.LayoutParams ledeParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ledeParams.topMargin = dp(18);
        intro.addView(serversLede, ledeParams);

        TextView meta = mono("DLNA / UPNP · RED LOCAL · SIN CUENTAS NI NUBE",
                9.3f, TvUi.INK_3, TvUi.W_MEDIUM);
        meta.setLetterSpacing(0.12f);
        meta.setSingleLine(true);
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        metaParams.topMargin = dp(24);
        intro.addView(meta, metaParams);

        serversPanel = new LinearLayout(this);
        serversPanel.setOrientation(LinearLayout.VERTICAL);
        serversPanel.setBackground(TvUi.shape(this, TvUi.SURFACE, TvUi.LINE, 1, 8f));
        serversPanel.setClipChildren(false);
        LinearLayout.LayoutParams panelParams = new LinearLayout.LayoutParams(
                dp(621), LinearLayout.LayoutParams.WRAP_CONTENT);
        columns.addView(serversPanel, panelParams);

        setHint(hintServers, SERVERS_HINTS, NOTE);
    }

    private void setServersIntro(String title, String lede) {
        SpannableString span = new SpannableString(title);
        if (title.endsWith(".")) {
            span.setSpan(new ForegroundColorSpan(TvUi.SIGNAL), title.length() - 1, title.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        serversTitle.setText(span);
        serversLede.setText(lede);
    }

    private LinearLayout panelHeader(String left, String right, int rightColor) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(17), dp(12), dp(17), dp(11));
        TextView heading = mono(left, 8.7f, TvUi.INK_3, TvUi.W_MEDIUM);
        heading.setLetterSpacing(0.12f);
        heading.setSingleLine(true);
        row.addView(heading, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (right != null && !right.isEmpty()) {
            TextView tail = mono(right, 8.7f, rightColor, TvUi.W_SEMIBOLD);
            tail.setLetterSpacing(0.12f);
            tail.setSingleLine(true);
            row.addView(tail);
        }
        return row;
    }

    /** Panel de «Buscando señal.»: cabecera, anillos, barrido y pie de espera. */
    private void buildSearchingServerPanel() {
        serversSweep = null;
        serversSweepTrack = null;
        stopServersSweep();
        serversList = null;
        serversRetryButton = null;
        serversPanel.removeAllViews();
        serversPanel.addView(panelHeader("BUSCANDO EN LA RED LOCAL", "ESCUCHANDO", TvUi.SIGNAL_HI));
        serversPanel.addView(hairline(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(22), dp(24), dp(18));

        FrameLayout rings = new FrameLayout(this);
        View outer = new View(this);
        outer.setBackground(ovalStroke(0x33FF5C35, 1));
        rings.addView(outer, new FrameLayout.LayoutParams(dp(62), dp(62), Gravity.CENTER));
        View middle = new View(this);
        middle.setBackground(ovalStroke(0x99FF5C35, 1));
        rings.addView(middle, new FrameLayout.LayoutParams(dp(46), dp(46), Gravity.CENTER));
        View inner = new View(this);
        inner.setBackground(oval(0x1AFF5C35));
        rings.addView(inner, new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER));
        ImageView antenna = new ImageView(this);
        antenna.setImageResource(R.drawable.ic_menu_server);
        antenna.setColorFilter(TvUi.SIGNAL);
        rings.addView(antenna, new FrameLayout.LayoutParams(dp(17), dp(17), Gravity.CENTER));
        body.addView(rings, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView title = label("Rastreando emisoras…", 22f, TvUi.INK, TvUi.W_EXTRABOLD, false);
        title.setLineSpacing(0, 1.02f);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = dp(18);
        body.addView(title, titleParams);

        TextView desc = TvUi.sans(this,
                "Preguntando por servidores DLNA/UPnP. Puede tardar unos segundos.",
                12.5f, TvUi.INK_2, TvUi.W_REGULAR);
        desc.setLineSpacing(0, 1.35f);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        descParams.topMargin = dp(8);
        body.addView(desc, descParams);

        FrameLayout track = new FrameLayout(this);
        track.setBackground(TvUi.shape(this, TvUi.LINE_STRONG, Color.TRANSPARENT, 0, 1f));
        track.setClipChildren(false);
        View sweep = new View(this);
        sweep.setBackground(TvUi.shape(this, TvUi.SIGNAL, Color.TRANSPARENT, 0, 1f));
        track.addView(sweep, new FrameLayout.LayoutParams(dp(64), dp(2), Gravity.START));
        LinearLayout.LayoutParams trackParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(2));
        trackParams.topMargin = dp(22);
        body.addView(track, trackParams);
        serversSweepTrack = track;
        serversSweep = sweep;

        serversPanel.addView(body, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        serversPanel.addView(hairline(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(dp(17), dp(10), dp(17), dp(10));
        TextView dot = mono("●", 7.3f, TvUi.SIGNAL, TvUi.W_SEMIBOLD);
        foot.addView(dot);
        TextView waiting = mono("ESPERANDO RESPUESTA DE LA RED", 8.3f, TvUi.INK_3, TvUi.W_MEDIUM);
        waiting.setLetterSpacing(0.1f);
        LinearLayout.LayoutParams waitParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        waitParams.leftMargin = dp(6);
        foot.addView(waiting, waitParams);
        serversPanel.addView(foot);
    }

    private void buildEmptyServerPanel() {
        serversList = null;
        serversSweep = null;
        serversSweepTrack = null;
        stopServersSweep();
        serversPanel.removeAllViews();
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(24), dp(24), dp(24));

        FrameLayout iconFrame = new FrameLayout(this);
        iconFrame.setBackground(TvUi.shape(this, TvUi.SURFACE_2, TvUi.LINE_STRONG, 1, 4f));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.main_ic_search);
        icon.setColorFilter(TvUi.INK_2);
        iconFrame.addView(icon, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        body.addView(iconFrame, new LinearLayout.LayoutParams(dp(38), dp(38)));

        TextView title = label("No hay ninguna emisora al aire.", 21f, TvUi.INK,
                TvUi.W_EXTRABOLD, false);
        title.setLineSpacing(0, 1.05f);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = dp(16);
        body.addView(title, titleParams);

        TextView desc = TvUi.sans(this,
                "Enciende VibeDLNA en el PC y comprueba que la TV y el PC comparten red. "
                        + "La búsqueda se repite sola cada pocos segundos.",
                12f, TvUi.INK_2, TvUi.W_REGULAR);
        desc.setLineSpacing(0, 1.35f);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        descParams.topMargin = dp(8);
        body.addView(desc, descParams);

        serversRetryButton = actionButton("Volver a buscar", TvUi.BUTTON_PRIMARY,
                R.drawable.ic_menu_reload);
        TvUi.clickable(serversRetryButton, () -> startDiscovery(false));
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        buttonParams.topMargin = dp(18);
        body.addView(serversRetryButton, buttonParams);

        View offline = offlineServerRow();
        if (offline != null) {
            LinearLayout.LayoutParams offlineParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(78));
            offlineParams.topMargin = dp(17);
            body.addView(offline, offlineParams);
        }
        serversPanel.addView(body, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private void buildResultsServerPanel() {
        serversSweep = null;
        serversSweepTrack = null;
        stopServersSweep();
        serversRetryButton = null;
        serversPanel.removeAllViews();
        serversPanel.addView(panelHeader("EMISORAS EN LA RED",
                online.size() + " AL AIRE", TvUi.SIGNAL));
        serversPanel.addView(hairline(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        serversList = new LinearLayout(this);
        serversList.setOrientation(LinearLayout.VERTICAL);
        serversList.setClipChildren(false);
        serversList.setPadding(dp(8), dp(8), dp(8), dp(8));
        for (int i = 0; i < online.size(); i++) {
            final DlnaServer server = online.get(i);
            String summary = server.getSummary().isEmpty() ? server.subtitle() : server.getSummary();
            View row = serverRowView(String.format(Locale.ROOT, "%02d", i + 1),
                    server.getFriendlyName(), summary, true, () -> enterServer(server));
            LinearLayout.LayoutParams params =
                    (LinearLayout.LayoutParams) row.getLayoutParams();
            params.bottomMargin = dp(7);
            serversList.addView(row, params);
        }
        if (savedServerOffline()) {
            View offline = offlineServerRow();
            if (offline != null) serversList.addView(offline);
        }
        serversPanel.addView(serversList, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private boolean savedServerOffline() {
        String savedUdn = library.getServerUdn();
        return !savedUdn.isBlank() && findOnline(savedUdn) == null;
    }

    private View offlineServerRow() {
        if (!savedServerOffline()) return null;
        String savedUdn = library.getServerUdn();
        long seen = settings.lastSeen(savedUdn);
        String since = seen > 0L
                ? new SimpleDateFormat("HH:mm", new Locale("es")).format(new Date(seen))
                : "";
        String detail = since.isEmpty() ? "No responde" : "No responde desde las " + since;
        String name = library.getServerName();
        if (name == null || name.isBlank()) name = "Emisora guardada";
        return serverRowView("—", name, detail, false, null);
    }

    /**
     * Fila de emisora: índice mono, nombre, resumen y estado. En línea enfocada se rellena de
     * {@link TvUi#SIGNAL} con tinta (autoFocusColors); sin conexión queda en INK_3 sobre borde
     * LINE_STRONG, sin opacidad global y sin foco.
     */
    private View serverRowView(String indexText, String name, String subtitle, boolean online,
                               Runnable onSelect) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClipChildren(false);
        row.setFocusable(online);
        row.setFocusableInTouchMode(false);
        row.setBackground(TvUi.rowSelector(this,
                online ? TvUi.SURFACE : Color.TRANSPARENT,
                online ? TvUi.LINE : TvUi.LINE_STRONG,
                TvUi.SIGNAL, TvUi.SIGNAL, 6f));
        row.setPadding(dp(14), 0, dp(18), 0);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(78)));

        TextView index = mono(indexText, 9.3f, TvUi.INK_3, TvUi.W_MEDIUM);
        index.setGravity(Gravity.CENTER_VERTICAL);
        index.setSingleLine(true);
        index.setMinWidth(dp(24));
        row.addView(index);

        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams namesParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        namesParams.leftMargin = dp(12);
        row.addView(names, namesParams);

        TextView nameView = TvUi.text(this, name, 27.3f, online ? TvUi.INK : TvUi.INK_3,
                TvUi.W_BOLD, true);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        names.addView(nameView);

        TextView subView = mono(subtitle, 10.7f, TvUi.INK_3, TvUi.W_REGULAR);
        subView.setSingleLine(true);
        subView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = dp(2);
        names.addView(subView, subParams);

        LinearLayout state = new LinearLayout(this);
        state.setOrientation(LinearLayout.HORIZONTAL);
        state.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams stateParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stateParams.leftMargin = dp(14);
        row.addView(state, stateParams);

        int stateColor = online ? TvUi.LINK : TvUi.INK_3;
        TextView dot = mono(online ? "●" : "○", 8.7f, stateColor, TvUi.W_SEMIBOLD);
        dot.setSingleLine(true);
        state.addView(dot);
        TextView live = mono(online ? "AL AIRE" : "SIN SEÑAL", 8.7f, stateColor, TvUi.W_SEMIBOLD);
        live.setLetterSpacing(0.1f);
        live.setSingleLine(true);
        LinearLayout.LayoutParams liveParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        liveParams.leftMargin = dp(6);
        state.addView(live, liveParams);

        if (online) {
            TextView arrow = TvUi.text(this, "→", 14f, TvUi.SIGNAL_INK, TvUi.W_BOLD, true);
            arrow.setTextColor(TvUi.stateColor(Color.TRANSPARENT, TvUi.SIGNAL_INK));
            arrow.setDuplicateParentStateEnabled(true);
            LinearLayout.LayoutParams arrowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            arrowParams.leftMargin = dp(10);
            state.addView(arrow, arrowParams);
        }

        if (online) {
            TvUi.autoFocusColors(row, TvUi.SIGNAL_INK, index, nameView, subView, dot, live);
            TvUi.clickable(row, onSelect);
            row.setContentDescription(name + ", " + subtitle + ", al aire");
        } else {
            row.setContentDescription(name + ", sin señal");
        }
        return row;
    }

    private void renderSearchingServers() {
        serversMode = SERVERS_SEARCHING;
        setServersIntro("BUSCANDO SEÑAL.",
                "Estamos preguntando por emisoras DLNA/UPnP activas en tu red local. "
                        + "Suele tardar unos segundos.");
        buildSearchingServerPanel();
        updateTopBars();
        setHint(hintServers, SERVERS_SEARCHING_HINTS, NOTE);
        showScreen(Screen.SERVERS);
        if (!menuOpen && !exitOpen && screen == Screen.SERVERS) {
            final View menu = serversTopBar.getMenuView();
            menu.post(menu::requestFocus);
        }
    }

    /**
     * Redibuja la lista de emisoras (o su estado vacío). {@code searching} se conserva en la firma
     * para el flujo de descubrimiento: la búsqueda activa se pinta con {@link #renderSearchingServers()}
     * y la cabecera usa el estado real de {@link #online}; nunca se anuncia un recuento falso.
     */
    private void renderServers(List<DlnaServer> servers, boolean searching) {
        if (searching) {
            renderSearchingServers();
            return;
        }
        int previousMode = serversMode;
        View focused = getCurrentFocus();
        boolean focusOnMenu = focused == serversTopBar.getMenuView();
        int focusedIndex = -1;
        if (focused != null && serversList != null) focusedIndex = serversList.indexOfChild(focused);

        boolean empty = servers == null || servers.isEmpty();
        if (empty) {
            setServersIntro("NO HAY SEÑAL.",
                    "No encontramos ninguna emisora VibeDLNA en esta red. Comprueba que el PC "
                            + "esté encendido y en la misma red que la TV.");
            buildEmptyServerPanel();
        } else {
            int count = servers.size();
            setServersIntro("ELIGE UNA EMISORA.",
                    count == 1
                            ? "1 emisora está al aire en tu red. Elige una para abrir su biblioteca en la TV."
                            : count + " emisoras están al aire en tu red. Elige una para abrir su biblioteca en la TV.");
            buildResultsServerPanel();
        }
        serversMode = empty ? SERVERS_EMPTY : SERVERS_RESULTS;
        updateTopBars();
        setHint(hintServers, empty ? SERVERS_EMPTY_HINTS : SERVERS_HINTS, NOTE);
        if (screen != Screen.SERVERS || menuOpen || exitOpen) return;

        boolean cameFromSearching = previousMode == SERVERS_SEARCHING || previousMode == SERVERS_NONE;
        if (focusOnMenu && !cameFromSearching) return;
        if (!empty && focusedIndex >= 0 && serversList != null) {
            int target = Math.min(focusedIndex, serversList.getChildCount() - 1);
            while (target >= 0) {
                View row = serversList.getChildAt(target);
                // La fila sin conexión no es enfocable: se baja hasta la última emisora en línea.
                if (row != null && row.isFocusable()) {
                    row.post(row::requestFocus);
                    return;
                }
                target--;
            }
        }
        focusServersDefault();
    }

    private void focusServersDefault() {
        if (screen != Screen.SERVERS || menuOpen || exitOpen) return;
        if (serversMode == SERVERS_RESULTS && serversList != null
                && serversList.getChildCount() > 0) {
            View row = serversList.getChildAt(0);
            row.post(row::requestFocus);
        } else if (serversMode == SERVERS_EMPTY && serversRetryButton != null) {
            serversRetryButton.post(serversRetryButton::requestFocus);
        } else if (serversMode == SERVERS_SEARCHING) {
            View menu = serversTopBar.getMenuView();
            menu.post(menu::requestFocus);
        }
    }

    private void startServersSweep() {
        if (serversSweep == null || serversSweepTrack == null) return;
        stopServersSweep();
        if (TvUi.reduceMotion(this)) {
            serversSweep.setTranslationX(0f);
            return;
        }
        serversSweepTrack.post(() -> {
            if (serversSweep == null || serversSweepTrack == null
                    || screen != Screen.SERVERS || serversMode != SERVERS_SEARCHING) return;
            int distance = serversSweepTrack.getWidth() - serversSweep.getWidth();
            if (distance <= 0) return;
            ObjectAnimator animator = ObjectAnimator.ofFloat(serversSweep, "translationX", 0f, distance);
            animator.setDuration(1800L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setRepeatMode(ValueAnimator.RESTART);
            animator.setInterpolator(new LinearInterpolator());
            serversSweepAnimator = animator;
            animator.start();
        });
    }

    private void stopServersSweep() {
        if (serversSweepAnimator != null) {
            serversSweepAnimator.cancel();
            serversSweepAnimator = null;
        }
    }

    private void updateTopBars() {
        String server = currentServer == null ? "" : currentServer.getFriendlyName();
        if (searching) {
            if (serversTopBar != null) serversTopBar.setLink(TvChrome.LINK_SEARCHING, "", 0);
            if (libraryTopBar != null) libraryTopBar.setLink(TvChrome.LINK_SEARCHING, "", 0);
            if (detailTopBar != null) detailTopBar.setLink(TvChrome.LINK_SEARCHING, "", 0);
            return;
        }
        if (serversTopBar != null) {
            serversTopBar.setLink(online.isEmpty() ? TvChrome.LINK_EMPTY : TvChrome.LINK_IDLE,
                    "", online.size());
        }
        boolean currentOnline = currentServer != null && findOnline(currentServer.getUdn()) != null;
        int state = currentOnline
                ? TvChrome.LINK_LIVE
                : (online.isEmpty() ? TvChrome.LINK_EMPTY : TvChrome.LINK_IDLE);
        if (libraryTopBar != null) libraryTopBar.setLink(state, server, online.size());
        if (detailTopBar != null) detailTopBar.setLink(state, server, online.size());
    }

    // ---------------------------------------------------------------- biblioteca: construcción

    private void buildLibrary() {
        libraryTopBar = TvChrome.topBar(this, LibraryUiState.rootContext(),
                TvChrome.LINK_IDLE, "", 0, this::openMenu);
        screenLibrary.addView(libraryTopBar.getView(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(CardLayoutMath.TOPBAR_HEIGHT_DP)));
        bodyLibrary = new FrameLayout(this);
        screenLibrary.addView(bodyLibrary, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        hintLibrary = hintSlot();
        screenLibrary.addView(hintLibrary, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        libraryContent = new FrameLayout(this);
        bodyLibrary.addView(libraryContent, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        buildRail();
        buildLibraryMain();

        rootPickerPane = new FrameLayout(this);
        rootPickerPane.setVisibility(View.GONE);
        bodyLibrary.addView(rootPickerPane, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        setHint(hintLibrary, LIBRARY_HINTS, NOTE);
    }

    private void buildRail() {
        rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams railParams = new FrameLayout.LayoutParams(
                dp(RAIL_WIDTH_DP), FrameLayout.LayoutParams.MATCH_PARENT);
        railParams.leftMargin = dp(LIBRARY_MARGIN_DP);
        railParams.topMargin = dp(HERO_TOP_DP);
        railParams.bottomMargin = dp(9);
        libraryContent.addView(rail, railParams);

        LinearLayout railHead = new LinearLayout(this);
        railHead.setOrientation(LinearLayout.HORIZONTAL);
        railHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView railTitle = mono("CARPETAS", 8.7f, TvUi.INK_3, TvUi.W_MEDIUM);
        railTitle.setLetterSpacing(0.12f);
        railHead.addView(railTitle, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        railCount = mono("", 8.7f, TvUi.INK_4, TvUi.W_MEDIUM);
        railCount.setLetterSpacing(0.08f);
        railCount.setSingleLine(true);
        railHead.addView(railCount);
        rail.addView(railHead);

        View line = hairline();
        LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        lineParams.topMargin = dp(8);
        lineParams.bottomMargin = dp(6);
        rail.addView(line, lineParams);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFocusable(false);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(false);
        folderList = new LinearLayout(this);
        folderList.setOrientation(LinearLayout.VERTICAL);
        folderList.setClipChildren(false);
        scroll.addView(folderList, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        rail.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        rail.addView(hairline(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(0, dp(7), 0, dp(2));
        TextView footLabel = mono("EMISORA", 8.3f, TvUi.INK_4, TvUi.W_MEDIUM);
        footLabel.setLetterSpacing(0.12f);
        footLabel.setSingleLine(true);
        foot.addView(footLabel);
        railServer = mono("", 8.3f, TvUi.INK_2, TvUi.W_SEMIBOLD);
        railServer.setLetterSpacing(0.06f);
        railServer.setSingleLine(true);
        railServer.setEllipsize(TextUtils.TruncateAt.END);
        railServer.setGravity(Gravity.END);
        LinearLayout.LayoutParams serverParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        serverParams.leftMargin = dp(8);
        foot.addView(railServer, serverParams);
        rail.addView(foot);
    }

    private void buildLibraryMain() {
        heroContext = mono("", 9.3f, TvUi.INK_3, TvUi.W_MEDIUM);
        heroContext.setLetterSpacing(0.1f);
        heroContext.setSingleLine(true);
        heroContext.setEllipsize(TextUtils.TruncateAt.END);
        framePlace(libraryContent, heroContext, CardLayoutMath.GRID_LEFT_DP, HERO_TOP_DP, 610);

        heroTitle = label("", 27.3f, TvUi.INK, TvUi.W_EXTRABOLD, true);
        heroTitle.setEllipsize(TextUtils.TruncateAt.END);
        framePlace(libraryContent, heroTitle, CardLayoutMath.GRID_LEFT_DP, HERO_TITLE_TOP_DP, 610);

        heroMeta = label("", 11.3f, TvUi.INK_2, TvUi.W_REGULAR, true);
        heroMeta.setEllipsize(TextUtils.TruncateAt.END);
        framePlace(libraryContent, heroMeta, CardLayoutMath.GRID_LEFT_DP, HERO_META_TOP_DP, 610);

        buildHeroRight();

        librarySection = mono("CARTELERA", 8.7f, TvUi.INK_3, TvUi.W_MEDIUM);
        librarySection.setLetterSpacing(0.14f);
        framePlace(libraryContent, librarySection, CardLayoutMath.GRID_LEFT_DP, SECTION_TOP_DP, -1);

        libraryNotice = mono("● " + LibraryUiState.INCOMPLETE_NOTICE, 8.7f, TvUi.WARNING,
                TvUi.W_MEDIUM);
        libraryNotice.setSingleLine(true);
        libraryNotice.setVisibility(View.GONE);
        framePlace(libraryContent, libraryNotice, CardLayoutMath.GRID_LEFT_DP + 70,
                SECTION_TOP_DP, 520);

        libraryHidden = mono("", 8.7f, TvUi.INK_3, TvUi.W_MEDIUM);
        libraryHidden.setSingleLine(true);
        libraryHidden.setGravity(Gravity.END);
        libraryHidden.setVisibility(View.GONE);
        FrameLayout.LayoutParams hiddenParams = new FrameLayout.LayoutParams(
                dp(CardLayoutMath.GRID_VIEW_WIDTH_DP), FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        hiddenParams.leftMargin = dp(CardLayoutMath.GRID_VIEW_LEFT_DP);
        hiddenParams.topMargin = dp(SECTION_TOP_DP);
        libraryContent.addView(libraryHidden, hiddenParams);

        buildGrid();

        // Esqueleto de carga: 12 bloques (3 × 4) mientras llega la carpeta.
        buildLibrarySkeleton();

        // Panel de vacío / todos ocultos / error con el botón «Volver a leer».
        libraryMessagePane = new FrameLayout(this);
        libraryMessagePane.setVisibility(View.GONE);
        FrameLayout.LayoutParams paneParams = new FrameLayout.LayoutParams(
                dp(CardLayoutMath.GRID_VIEW_WIDTH_DP), dp(CardLayoutMath.GRID_VIEW_HEIGHT_DP),
                Gravity.TOP | Gravity.START);
        paneParams.leftMargin = dp(CardLayoutMath.GRID_VIEW_LEFT_DP);
        paneParams.topMargin = dp(GRID_BODY_TOP_DP);
        libraryContent.addView(libraryMessagePane, paneParams);

        LinearLayout messageColumn = new LinearLayout(this);
        messageColumn.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams columnParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        columnParams.leftMargin = dp(CardLayoutMath.GRID_SIDE_PAD_DP);
        columnParams.topMargin = dp(170);
        libraryMessagePane.addView(messageColumn, columnParams);

        FrameLayout iconFrame = new FrameLayout(this);
        iconFrame.setBackground(TvUi.shape(this, TvUi.SURFACE_2, TvUi.LINE_STRONG, 1, 4f));
        messageIcon = new ImageView(this);
        messageIcon.setImageResource(R.drawable.ic_folder_large);
        messageIcon.setColorFilter(TvUi.INK_2);
        iconFrame.addView(messageIcon, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        messageColumn.addView(iconFrame, new LinearLayout.LayoutParams(dp(38), dp(38)));

        messageTitle = label("", 29.3f, TvUi.INK, TvUi.W_EXTRABOLD, false);
        messageTitle.setLineSpacing(0, 0.98f);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = dp(16);
        messageColumn.addView(messageTitle, titleParams);

        messageDescription = TvUi.sans(this, "", 14.7f, TvUi.INK_2, TvUi.W_REGULAR);
        messageDescription.setLineSpacing(0, 1.3f);
        messageDescription.setMaxWidth(dp(600));
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        descParams.topMargin = dp(8);
        messageColumn.addView(messageDescription, descParams);

        libraryAction = actionButton(LibraryUiState.ACTION_REREAD, TvUi.BUTTON_PRIMARY,
                R.drawable.ic_menu_reload);
        libraryAction.setContentDescription("Volver a leer la carpeta");
        TvUi.clickable(libraryAction, this::reloadCurrentLibrary);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        actionParams.topMargin = dp(16);
        messageColumn.addView(libraryAction, actionParams);
    }

    private void buildHeroRight() {
        heroRight = new LinearLayout(this);
        heroRight.setOrientation(LinearLayout.VERTICAL);
        heroRight.setGravity(Gravity.END);
        heroRight.setClipChildren(false);
        heroRight.setVisibility(View.GONE);
        FrameLayout.LayoutParams rightParams = new FrameLayout.LayoutParams(
                dp(330), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        rightParams.topMargin = dp(HERO_TOP_DP);
        rightParams.rightMargin = dp(LIBRARY_MARGIN_DP);
        libraryContent.addView(heroRight, rightParams);

        heroResumeGroup = new LinearLayout(this);
        heroResumeGroup.setOrientation(LinearLayout.VERTICAL);
        heroResumeGroup.setGravity(Gravity.END);
        heroResumeLabel = mono("", 8.7f, TvUi.SIGNAL_HI, TvUi.W_SEMIBOLD);
        heroResumeLabel.setLetterSpacing(0.1f);
        heroResumeLabel.setSingleLine(true);
        heroResumeLabel.setGravity(Gravity.END);
        heroResumeGroup.addView(heroResumeLabel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout resumeRow = new LinearLayout(this);
        resumeRow.setOrientation(LinearLayout.HORIZONTAL);
        resumeRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        heroPercent = mono("", 19.3f, TvUi.INK, TvUi.W_SEMIBOLD);
        heroPercent.setSingleLine(true);
        resumeRow.addView(heroPercent);
        heroTimes = mono("", 9.3f, TvUi.INK_2, TvUi.W_REGULAR);
        heroTimes.setSingleLine(true);
        LinearLayout.LayoutParams timesParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        timesParams.leftMargin = dp(10);
        resumeRow.addView(heroTimes, timesParams);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = dp(1);
        heroResumeGroup.addView(resumeRow, rowParams);

        FrameLayout barTrack = new FrameLayout(this);
        barTrack.setClipChildren(false);
        View barBase = new View(this);
        barBase.setBackground(TvUi.shape(this, TvUi.LINE_STRONG, Color.TRANSPARENT, 0, 1.5f));
        barTrack.addView(barBase, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(3), Gravity.CENTER_VERTICAL));
        heroBarFill = new View(this);
        heroBarFill.setBackground(TvUi.shape(this, TvUi.SIGNAL, Color.TRANSPARENT, 0, 1.5f));
        barTrack.addView(heroBarFill, new FrameLayout.LayoutParams(0, dp(3),
                Gravity.CENTER_VERTICAL | Gravity.START));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                dp(HERO_BAR_WIDTH_DP), dp(10));
        barParams.gravity = Gravity.END;
        barParams.topMargin = dp(3);
        heroResumeGroup.addView(barTrack, barParams);
        heroRight.addView(heroResumeGroup, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        heroFallbackGroup = new LinearLayout(this);
        heroFallbackGroup.setOrientation(LinearLayout.VERTICAL);
        heroFallbackGroup.setGravity(Gravity.END);
        heroFallbackLabel = mono("", 8.7f, TvUi.INK_3, TvUi.W_MEDIUM);
        heroFallbackLabel.setLetterSpacing(0.12f);
        heroFallbackLabel.setSingleLine(true);
        heroFallbackLabel.setGravity(Gravity.END);
        heroFallbackGroup.addView(heroFallbackLabel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout fallbackRow = new LinearLayout(this);
        fallbackRow.setOrientation(LinearLayout.HORIZONTAL);
        fallbackRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        heroFallbackMain = mono("", 19.3f, TvUi.INK, TvUi.W_SEMIBOLD);
        heroFallbackMain.setSingleLine(true);
        fallbackRow.addView(heroFallbackMain);
        heroFallbackQuality = mono("", 10f, TvUi.SIGNAL, TvUi.W_SEMIBOLD);
        heroFallbackQuality.setSingleLine(true);
        LinearLayout.LayoutParams qualityParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        qualityParams.leftMargin = dp(8);
        fallbackRow.addView(heroFallbackQuality, qualityParams);
        LinearLayout.LayoutParams fallbackRowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        fallbackRowParams.topMargin = dp(1);
        heroFallbackGroup.addView(fallbackRow, fallbackRowParams);

        heroFallbackCaption = mono("", 9.3f, TvUi.INK_3, TvUi.W_REGULAR);
        heroFallbackCaption.setSingleLine(true);
        heroFallbackCaption.setGravity(Gravity.END);
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        captionParams.topMargin = dp(2);
        heroFallbackGroup.addView(heroFallbackCaption, captionParams);
        heroRight.addView(heroFallbackGroup, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private void buildGrid() {
        grid = new RecyclerView(this);
        grid.setLayoutManager(new RowGridLayoutManager(this, CardLayoutMath.GRID_COLUMNS));
        // Margen para que la tarjeta con foco (crece 3,5 % y sube 2 dp) quepa entera; el alto de
        // la vista corresponde a tres filas exactas y recorta la cuarta.
        grid.setClipToPadding(false);
        grid.setClipChildren(true);
        grid.setPadding(
                dp(CardLayoutMath.GRID_SIDE_PAD_DP),
                dp(CardLayoutMath.GRID_TOP_PAD_DP),
                dp(CardLayoutMath.GRID_SIDE_PAD_DP),
                0);
        grid.setItemAnimator(null);
        grid.setAdapter(adapter);
        grid.setVisibility(View.GONE);
        grid.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView view, int state) {
                if (state != RecyclerView.SCROLL_STATE_IDLE || screen != Screen.LIBRARY) return;
                View focused = view.getFocusedChild();
                if (focused == null) return;
                RecyclerView.ViewHolder holder = view.getChildViewHolder(focused);
                if (holder instanceof VideoAdapter.VideoHolder) {
                    TvUi.ring(focusRing, ((VideoAdapter.VideoHolder) holder).thumbFrame, root,
                            MainActivity.this);
                }
            }
        });
        grid.addItemDecoration(new RecyclerView.ItemDecoration() {
            @Override
            public void getItemOffsets(@NonNull Rect outRect, @NonNull View view,
                                       @NonNull RecyclerView parent,
                                       @NonNull RecyclerView.State state) {
                int position = parent.getChildAdapterPosition(view);
                if (position == RecyclerView.NO_POSITION) {
                    outRect.setEmpty();
                    return;
                }
                int column = CardLayoutMath.columnOf(position);
                outRect.left = dp(CardLayoutMath.insetLeftDp(column));
                outRect.right = dp(CardLayoutMath.insetRightDp(column));
                outRect.top = 0;
                outRect.bottom = dp(CardLayoutMath.ROW_GAP_DP);
            }
        });
        FrameLayout.LayoutParams gridParams = new FrameLayout.LayoutParams(
                dp(CardLayoutMath.GRID_VIEW_WIDTH_DP),
                dp(CardLayoutMath.GRID_VIEW_HEIGHT_DP),
                Gravity.TOP | Gravity.START);
        gridParams.leftMargin = dp(CardLayoutMath.GRID_VIEW_LEFT_DP);
        gridParams.topMargin = dp(GRID_BODY_TOP_DP);
        libraryContent.addView(grid, gridParams);
    }

    private void buildLibrarySkeleton() {
        librarySkeleton = new FrameLayout(this);
        librarySkeleton.setVisibility(View.GONE);
        FrameLayout.LayoutParams skeletonParams = new FrameLayout.LayoutParams(
                dp(CardLayoutMath.GRID_VIEW_WIDTH_DP),
                dp(CardLayoutMath.GRID_VIEW_HEIGHT_DP),
                Gravity.TOP | Gravity.START);
        skeletonParams.leftMargin = dp(CardLayoutMath.GRID_VIEW_LEFT_DP);
        skeletonParams.topMargin = dp(GRID_BODY_TOP_DP);
        libraryContent.addView(librarySkeleton, skeletonParams);

        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams rowsParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        rowsParams.leftMargin = dp(CardLayoutMath.GRID_SIDE_PAD_DP);
        rowsParams.topMargin = dp(CardLayoutMath.GRID_TOP_PAD_DP);
        rowsParams.rightMargin = dp(CardLayoutMath.GRID_SIDE_PAD_DP);
        librarySkeleton.addView(rows, rowsParams);
        for (int row = 0; row < CardLayoutMath.VISIBLE_ROWS; row++) {
            LinearLayout columns = new LinearLayout(this);
            columns.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams columnsParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            columnsParams.bottomMargin = dp(CardLayoutMath.ROW_GAP_DP);
            rows.addView(columns, columnsParams);
            for (int column = 0; column < CardLayoutMath.GRID_COLUMNS; column++) {
                LinearLayout cell = new LinearLayout(this);
                cell.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams cellParams = new LinearLayout.LayoutParams(
                        dp(CardLayoutMath.CARD_WIDTH_DP), LinearLayout.LayoutParams.WRAP_CONTENT);
                if (column < CardLayoutMath.GRID_COLUMNS - 1) {
                    cellParams.rightMargin = dp(CardLayoutMath.COLUMN_GAP_DP);
                }
                columns.addView(cell, cellParams);
                View thumb = new View(this);
                thumb.setBackground(TvUi.shape(this, TvUi.SURFACE_2, Color.TRANSPARENT, 0, 6f));
                cell.addView(thumb, new LinearLayout.LayoutParams(
                        dp(CardLayoutMath.CARD_WIDTH_DP), dp(CardLayoutMath.THUMB_HEIGHT_DP)));
                View bar = new View(this);
                bar.setBackground(TvUi.shape(this, TvUi.SURFACE_2, Color.TRANSPARENT, 0, 3f));
                LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(dp(150), dp(9));
                barParams.topMargin = dp(10);
                cell.addView(bar, barParams);
                View bar2 = new View(this);
                bar2.setBackground(TvUi.shape(this, TvUi.SURFACE, Color.TRANSPARENT, 0, 3f));
                LinearLayout.LayoutParams bar2Params = new LinearLayout.LayoutParams(dp(92), dp(7));
                bar2Params.topMargin = dp(6);
                cell.addView(bar2, bar2Params);
            }
        }
    }

    // ---------------------------------------------------------------- biblioteca: pintura y foco

    private String libraryFolderLabelName() {
        if (folderLoadFailed) {
            return errorFolderName != null ? errorFolderName
                    : (selectedFolder != null ? selectedFolder.getName() : "Inicio");
        }
        if (loadingLibrary) {
            return loadingFolderName != null ? loadingFolderName
                    : (selectedFolder != null ? selectedFolder.getName() : "Inicio");
        }
        return selectedFolder != null ? selectedFolder.getName() : "Inicio";
    }

    private int rawVideoCount() {
        int count = 0;
        for (VideoItem entry : rawFolderEntries) {
            if (!entry.isContainer()) count++;
        }
        return count;
    }

    /**
     * Pinta la zona principal de la Biblioteca según el estado: grilla, esqueleto de carga o
     * panel de vacío/error con «Volver a leer», además del héroe (contexto) y los avisos.
     */
    private void renderGrid() {
        int hidden = LibraryUiState.hiddenCount(rawVideoCount(), videos.size());
        LibraryUiState.Mode mode = LibraryUiState.mode(
                loadingLibrary, false, folderLoadFailed, videos.size(), hidden);
        boolean loading = mode == LibraryUiState.Mode.LOADING;
        boolean content = mode == LibraryUiState.Mode.CONTENT;
        boolean message = mode == LibraryUiState.Mode.ERROR
                || mode == LibraryUiState.Mode.EMPTY
                || mode == LibraryUiState.Mode.ALL_HIDDEN;

        String folder = libraryFolderLabelName();
        String upper = folder.toUpperCase(new Locale("es"));
        if (loading) {
            heroContext.setText(upper + " · LEYENDO…");
        } else {
            heroContext.setText(DlnaMediaFormat.join(Arrays.asList(
                    upper,
                    LibraryUiState.libraryCountLabel(videos.size()),
                    LibraryUiState.sortLabelUpper(settings.sortOrder())), " · "));
        }

        grid.setVisibility(content ? View.VISIBLE : View.GONE);
        submitGrid(content ? videos : new ArrayList<>());
        librarySkeleton.setVisibility(loading ? View.VISIBLE : View.GONE);
        libraryMessagePane.setVisibility(message ? View.VISIBLE : View.GONE);
        libraryActionShown = message;
        if (message) {
            messageTitle.setText(LibraryUiState.emptyTitle(mode));
            messageDescription.setText(LibraryUiState.emptyDescription(mode));
            messageIcon.setImageResource(mode == LibraryUiState.Mode.ERROR
                    ? R.drawable.ic_menu_reload
                    : R.drawable.ic_folder_large);
        }

        boolean showSection = content || mode == LibraryUiState.Mode.EMPTY
                || mode == LibraryUiState.Mode.ALL_HIDDEN;
        librarySection.setVisibility(showSection ? View.VISIBLE : View.GONE);
        libraryNotice.setVisibility(content && folderIncomplete ? View.VISIBLE : View.GONE);
        boolean showHidden = hidden > 0 && !loading && !folderLoadFailed;
        libraryHidden.setVisibility(showHidden ? View.VISIBLE : View.GONE);
        libraryHidden.setText(LibraryUiState.hiddenLabel(hidden));

        if (optionsScreen != null && screen == Screen.OPTIONS && !loading && !folderLoadFailed) {
            optionsScreen.setLibraryStats(videos.size(), hidden);
        }
        updateLibraryChrome();
    }

    private void submitGrid(List<VideoItem> list) {
        TvUi.hide(focusRing);
        adapter.submit(list);
    }

    private String[][] libraryHints() {
        if (rootPicker) return LIBRARY_ROOT_HINTS;
        if (loadingLibrary) return LIBRARY_LOADING_HINTS;
        boolean message = folderLoadFailed || videos.isEmpty();
        if (levels.isRoot()) {
            // En la raíz, Atrás sale (servidor sin carpetas) o vuelve al selector de raíz.
            return message
                    ? new String[][]{
                            {"◀", "Carpetas"},
                            {"OK", "Volver a leer"},
                            {"ATRÁS", "Salir"},
                            {"MENÚ", "Acciones"}}
                    : new String[][]{
                            {"◀ ▶ ▲ ▼", "Mover foco"},
                            {"OK", "Abrir"},
                            {"ATRÁS", "Salir"},
                            {"MENÚ", "Acciones"}};
        }
        if (message) {
            return railFocusables.isEmpty() ? LIBRARY_EMPTY_MENU_HINTS : LIBRARY_EMPTY_RAIL_HINTS;
        }
        return LIBRARY_HINTS;
    }

    private String libraryContextPath() {
        if (rootPicker) return LibraryUiState.rootContext();
        if (folderLoadFailed && errorFolderName != null) {
            return "Biblioteca / " + errorFolderName;
        }
        if (loadingLibrary && loadingFolderName != null) {
            return "Biblioteca / " + loadingFolderName;
        }
        if (selectedFolder != null) {
            return LibraryUiState.folderContext(selectedFolder.getId(), selectedFolder.getName());
        }
        return LibraryUiState.rootContext();
    }

    private void updateLibraryChrome() {
        if (libraryTopBar == null) return;
        libraryTopBar.setContext(libraryContextPath());
        updateTopBars();
        if (railServer != null) {
            railServer.setText(currentServer == null
                    ? ""
                    : currentServer.getFriendlyName().toUpperCase(new Locale("es")));
        }
        setHint(hintLibrary, libraryHints(), NOTE);
    }

    private void updateRailHeader() {
        if (railCount == null) return;
        int count = folders == null ? 0 : folders.size();
        railCount.setText(count + (count == 1 ? " CARPETA" : " CARPETAS"));
    }

    private LinearLayout.LayoutParams railRowParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(1);
        return params;
    }

    private StateListDrawable portBackground(boolean open) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, oval(TvUi.SIGNAL));
        states.addState(new int[]{}, open ? oval(TvUi.SIGNAL) : ovalStroke(TvUi.INK_4, 1));
        return states;
    }

    /** Fila de navegación del rail: «‹ Inicio» o «‹ padre», sin puerto. */
    private View railNavRow(String text, String tag, Runnable action) {
        return railRow(text, tag, false, action, true, 0);
    }

    /** Fila de carpeta del rail: puerto hueco/naranja, nombre y foco crema. */
    private View railFolderRow(String name, boolean open, int indentDp, Runnable action, String tag) {
        return railRow(name, tag, open, action, false, indentDp);
    }

    private LinearLayout railRow(String text, String tag, boolean open,
                                 Runnable action, boolean nav, int indentDp) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setFocusableInTouchMode(false);
        row.setClipChildren(false);
        row.setTag(tag);
        row.setMinimumHeight(dp(30));
        row.setPadding(dp(6 + indentDp), 0, dp(4), 0);
        row.setBackground(TvUi.rowSelector(this, Color.TRANSPARENT, Color.TRANSPARENT,
                TvUi.INK, Color.TRANSPARENT, 4f));
        if (!nav) {
            View port = new View(this);
            port.setBackground(portBackground(open));
            port.setDuplicateParentStateEnabled(true);
            LinearLayout.LayoutParams portParams = new LinearLayout.LayoutParams(dp(6), dp(6));
            portParams.rightMargin = dp(8);
            row.addView(port, portParams);
        }
        TextView labelView = TvUi.text(this, text, 12.5f, open ? TvUi.INK : TvUi.INK_2,
                open ? TvUi.W_BOLD : TvUi.W_MEDIUM, true);
        labelView.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(labelView, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TvUi.autoFocusColors(row, TvUi.ROOM, labelView);
        TvUi.clickable(row, action);
        return row;
    }

    /**
     * Columna de carpetas. «‹ Inicio» vuelve al selector de raíz; si hay niveles anteriores se
     * muestra «‹ padre» y la cadena de ancestros; la carpeta abierta va en crema con puerto naranja
     * y sus hijas sangradas 16 dp.
     */
    private void renderFolders() {
        if (folderList == null) return;
        folderList.removeAllViews();
        railFocusables.clear();
        if (rootPicker) {
            updateRailHeader();
            return;
        }
        boolean hasRoots = rootFolders != null && !rootFolders.isEmpty();
        if (hasRoots) {
            String tag = "rail:root";
            View rootRow = railNavRow("‹ Inicio", tag,
                    () -> showRootBrowser(rootFocusId != null ? rootFocusId : rootTopId()));
            folderList.addView(rootRow, railRowParams());
            railFocusables.add(rootRow);
        }
        List<BrowseStack.Level> path = levels.path();
        if (path.size() >= 3) {
            BrowseStack.Level parent = levels.parent();
            if (parent != null) {
                View parentRow = railNavRow("‹ " + parent.name, "rail:parent", this::goUpLibrary);
                folderList.addView(parentRow, railRowParams());
                railFocusables.add(parentRow);
            }
            for (int i = 1; i < path.size() - 1; i++) {
                final BrowseStack.Level level = path.get(i);
                View row = railFolderRow(level.name, false, 0, () -> openLevel(level), level.id);
                folderList.addView(row, railRowParams());
                railFocusables.add(row);
            }
        }
        if (!levels.isRoot()) {
            BrowseStack.Level top = levels.top();
            boolean open = selectedFolder != null && top.id.equals(selectedFolder.getId());
            View row = railFolderRow(top.name, open, 0, () -> openLevel(top), top.id);
            folderList.addView(row, railRowParams());
            railFocusables.add(row);
        } else if (!hasRoots) {
            // Servidor sin carpetas raíz: el contenedor raíz es el único nivel del rail.
            String name = selectedFolder != null ? selectedFolder.getName() : BrowseStack.ROOT_NAME;
            boolean open = selectedFolder != null;
            View row = railFolderRow(name, open, 0, () -> {
            }, BrowseStack.ROOT_ID);
            folderList.addView(row, railRowParams());
            railFocusables.add(row);
        }
        int indent = levels.isRoot() ? 0 : SUBFOLDER_INDENT_DP;
        for (VideoItem folder : folders) {
            boolean open = selectedFolder != null && folder.getId().equals(selectedFolder.getId());
            View row = railFolderRow(folder.getName(), open, indent,
                    () -> onRailFolderClicked(folder), folder.getId());
            folderList.addView(row, railRowParams());
            railFocusables.add(row);
        }
        updateRailHeader();
    }

    private String rootTopId() {
        List<BrowseStack.Level> path = levels.path();
        return path.size() >= 2 ? path.get(1).id : null;
    }

    private View findRailRow(String id) {
        if (id == null || folderList == null) return null;
        for (int i = folderList.getChildCount() - 1; i >= 0; i--) {
            View child = folderList.getChildAt(i);
            if (id.equals(child.getTag())) return child;
        }
        return null;
    }

    private View defaultRailRow() {
        if (railFocusables.isEmpty()) return null;
        View open = selectedFolder != null ? findRailRow(selectedFolder.getId()) : null;
        if (open != null) return open;
        return railFocusables.get(0);
    }

    private void focusFolderRow(String id) {
        if (folderList == null) return;
        folderList.post(() -> {
            if (screen != Screen.LIBRARY || rootPicker || menuOpen || exitOpen) return;
            View target = findRailRow(id);
            if (target == null) target = defaultRailRow();
            if (target != null) target.requestFocus();
        });
    }

    private void focusRailDefaultOrMenu() {
        if (screen != Screen.LIBRARY || rootPicker || menuOpen || exitOpen) return;
        View target = defaultRailRow();
        if (target != null) {
            target.post(target::requestFocus);
        } else {
            View menu = libraryTopBar.getMenuView();
            menu.post(menu::requestFocus);
        }
    }

    private void focusLibraryAction() {
        if (libraryAction == null) return;
        libraryAction.post(() -> {
            if (screen == Screen.LIBRARY && !rootPicker && !menuOpen && !exitOpen) {
                libraryAction.requestFocus();
            }
        });
    }

    private void focusLibraryOnReturn() {
        if (screen != Screen.LIBRARY) return;
        if (rootPicker) {
            focusRootTile(rootFocusId);
            return;
        }
        View railRow = defaultRailRow();
        if (railRow != null) {
            railRow.post(railRow::requestFocus);
            return;
        }
        if (libraryActionShown) {
            focusLibraryAction();
            return;
        }
        if (!videos.isEmpty()) {
            focusGridPosition(0, 10);
            return;
        }
        View menu = libraryTopBar.getMenuView();
        menu.post(menu::requestFocus);
    }

    private void focusRootTile(String id) {
        if (screen != Screen.LIBRARY || !rootPicker || menuOpen || exitOpen) return;
        rootPickerPane.post(() -> {
            if (screen != Screen.LIBRARY || !rootPicker || menuOpen || exitOpen) return;
            View target = null;
            for (View tile : rootTiles) {
                if (id != null && id.equals(tile.getTag())) target = tile;
            }
            if (target == null && !rootTiles.isEmpty()) target = rootTiles.get(0);
            if (target != null) target.requestFocus();
        });
    }

    // ---------------------------------------------------------------- biblioteca: estados y navegación

    private void showRootLoading(String meta) {
        loadingLibrary = true;
        folderLoadFailed = false;
        errorFolderName = null;
        loadingFolderName = null;
        folderIncomplete = false;
        videos = new ArrayList<>();
        rawFolderEntries = new ArrayList<>();
        rootPicker = false;
        if (rootPickerPane != null) rootPickerPane.setVisibility(View.GONE);
        if (libraryContent != null) libraryContent.setVisibility(View.VISIBLE);
        renderFolders();
        heroTitle.setText("Inicio");
        heroMeta.setText(meta == null ? "" : meta);
        hideHeroRight();
        renderGrid();
        focusRailDefaultOrMenu();
    }

    /** Carga visual de una carpeta: esqueleto, héroe con su nombre y foco donde ya estaba el rail. */
    private void prepareFolderLoading(VideoItem folder) {
        loadingLibrary = true;
        folderLoadFailed = false;
        errorFolderName = null;
        loadingFolderName = folder == null ? null : folder.getName();
        folderIncomplete = false;
        videos = new ArrayList<>();
        rawFolderEntries = new ArrayList<>();
        if (folder != null) selectedFolder = folder;
        rootPicker = false;
        if (rootPickerPane != null) rootPickerPane.setVisibility(View.GONE);
        if (libraryContent != null) libraryContent.setVisibility(View.VISIBLE);
        if (folder != null) {
            heroTitle.setText(folder.getName());
            heroMeta.setText("Leyendo la carpeta del servidor…");
        }
        hideHeroRight();
        renderGrid();
    }

    private void hideHeroRight() {
        if (heroRight != null) heroRight.setVisibility(View.GONE);
    }

    /** Vuelve a pintar el selector de raíz con fichas grandes (0 raíces nunca llega aquí). */
    private void showRootBrowser(String focusId) {
        if (currentServer == null || rootFolders == null || rootFolders.isEmpty()) return;
        // Con videos directos en la raíz, «Inicio» es el contenedor raíz (videos + carpetas en el
        // rail), no el selector de fichas; así no se pierde el acceso a esos videos al volver.
        if (rootDirectVideoCount > 0 && rootRawEntries != null && !rootRawEntries.isEmpty()) {
            showRootFolderContents(currentServer, rootRawEntries);
            return;
        }
        if (focusId != null) rootFocusId = focusId;
        rootPicker = true;
        loadingLibrary = false;
        loadingFolderName = null;
        folderLoadFailed = false;
        errorFolderName = null;
        folderIncomplete = false;
        selectedFolder = null;
        levels.reset();
        folderListStack.clear();
        folders = new ArrayList<>(rootFolders);
        videos = new ArrayList<>();
        rawFolderEntries = new ArrayList<>();
        railFocusables.clear();
        showScreen(Screen.LIBRARY);
        libraryContent.setVisibility(View.GONE);
        rootPickerPane.setVisibility(View.VISIBLE);
        buildRootPicker();
        updateLibraryChrome();
        focusRootTile(rootFocusId);
    }

    private void buildRootPicker() {
        rootPickerPane.removeAllViews();
        rootTiles.clear();
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setFocusable(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(dp(LIBRARY_MARGIN_DP), dp(HERO_TOP_DP), dp(LIBRARY_MARGIN_DP), dp(24));
        rootPickerPane.addView(scroll, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setClipChildren(false);
        scroll.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        FrameLayout header = new FrameLayout(this);
        content.addView(header, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        TextView eyebrow = mono(LibraryUiState.rootEyebrow(rootFolders.size()),
                9.3f, TvUi.INK_3, TvUi.W_MEDIUM);
        eyebrow.setLetterSpacing(0.12f);
        left.addView(eyebrow);
        TextView title = label("Elige una carpeta.", 27.3f, TvUi.INK, TvUi.W_EXTRABOLD, true);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = dp(6);
        left.addView(title, titleParams);
        TextView desc = label(LibraryUiState.rootDescription(rootFolders.size()),
                12.5f, TvUi.INK_2, TvUi.W_REGULAR, true);
        LinearLayout.LayoutParams descParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        descParams.topMargin = dp(6);
        left.addView(desc, descParams);
        if (rootIncomplete) {
            TextView notice = mono("● " + LibraryUiState.INCOMPLETE_NOTICE, 8.7f,
                    TvUi.WARNING, TvUi.W_MEDIUM);
            notice.setSingleLine(true);
            LinearLayout.LayoutParams noticeParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            noticeParams.topMargin = dp(8);
            left.addView(notice, noticeParams);
        }
        FrameLayout.LayoutParams leftParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        header.addView(left, leftParams);

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.END);
        TextView statsLabel = mono("BIBLIOTECA", 8.7f, TvUi.INK_3, TvUi.W_MEDIUM);
        statsLabel.setLetterSpacing(0.12f);
        statsLabel.setGravity(Gravity.END);
        right.addView(statsLabel);
        LinearLayout numberRow = new LinearLayout(this);
        numberRow.setOrientation(LinearLayout.HORIZONTAL);
        numberRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        TextView number = mono(String.valueOf(rootFolders.size()), 20f, TvUi.INK, TvUi.W_SEMIBOLD);
        number.setSingleLine(true);
        numberRow.addView(number);
        TextView unit = mono(LibraryUiState.rootStats(rootFolders.size()),
                9.3f, TvUi.INK_3, TvUi.W_MEDIUM);
        unit.setSingleLine(true);
        LinearLayout.LayoutParams unitParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        unitParams.leftMargin = dp(6);
        numberRow.addView(unit, unitParams);
        LinearLayout.LayoutParams numberRowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        numberRowParams.topMargin = dp(4);
        right.addView(numberRow, numberRowParams);
        String captionText = rootDirectVideoCount > 0
                ? rootDirectVideoCount + (rootDirectVideoCount == 1 ? " video en inicio" : " videos en inicio")
                : "Elige una carpeta para entrar";
        TextView caption = mono(captionText, 8.7f, TvUi.INK_4, TvUi.W_MEDIUM);
        caption.setGravity(Gravity.END);
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        captionParams.topMargin = dp(2);
        right.addView(caption, captionParams);
        FrameLayout.LayoutParams rightParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        header.addView(right, rightParams);

        View spacer = new View(this);
        content.addView(spacer, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(18)));

        for (int i = 0; i < rootFolders.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setClipChildren(false);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rowParams.bottomMargin = dp(20);
            content.addView(row, rowParams);
            for (int column = 0; column < 2 && i + column < rootFolders.size(); column++) {
                VideoItem root = rootFolders.get(i + column);
                View tile = buildRootTile(root, i + column);
                LinearLayout.LayoutParams tileParams = new LinearLayout.LayoutParams(
                        dp(ROOT_TILE_WIDTH_DP), LinearLayout.LayoutParams.WRAP_CONTENT);
                if (column == 0) tileParams.rightMargin = dp(ROOT_TILE_GAP_DP);
                row.addView(tile, tileParams);
                rootTiles.add(tile);
            }
        }
    }

    /** Ficha grande de raíz: portada degradada (el contrato no anuncia arte de carpetas), índice, nombre. */
    private View buildRootTile(VideoItem root, int index) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setFocusable(true);
        tile.setFocusableInTouchMode(false);
        tile.setClipChildren(false);
        tile.setTag(root.getId());
        tile.setContentDescription(root.getName() + ", carpeta raíz");

        FrameLayout frame = new FrameLayout(this);
        frame.setDuplicateParentStateEnabled(true);
        StateListDrawable frameBackground = new StateListDrawable();
        frameBackground.addState(new int[]{android.R.attr.state_focused},
                TvUi.shape(this, TvUi.SURFACE_2, TvUi.INK, 2, 6f));
        frameBackground.addState(new int[]{},
                TvUi.shape(this, TvUi.SURFACE_2, TvUi.LINE, 1, 6f));
        frame.setBackground(frameBackground);
        frame.setPadding(dp(2), dp(2), dp(2), dp(2));
        frame.setClipToOutline(true);
        frame.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(ROOT_THUMB_HEIGHT_DP)));

        GradientDrawable paint = (GradientDrawable) TvUi.gradientFor(root.getName());
        paint = (GradientDrawable) paint.mutate();
        paint.setCornerRadius(dp(6));
        View paintLayer = new View(this);
        paintLayer.setBackground(paint);
        frame.addView(paintLayer, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        ImageView folder = new ImageView(this);
        folder.setImageResource(R.drawable.ic_folder_large);
        folder.setColorFilter(0x66EDEEE7);
        frame.addView(folder, new FrameLayout.LayoutParams(dp(60), dp(49), Gravity.CENTER));

        TextView number = mono(String.format(Locale.ROOT, "%02d", index + 1),
                9.3f, TvUi.INK, TvUi.W_SEMIBOLD);
        number.setBackground(TvUi.shape(this, 0xCC0D0F0E, Color.TRANSPARENT, 0, 3f));
        number.setPadding(dp(5), dp(2), dp(5), dp(2));
        FrameLayout.LayoutParams numberParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.START);
        numberParams.leftMargin = dp(12);
        numberParams.bottomMargin = dp(12);
        frame.addView(number, numberParams);
        tile.addView(frame);

        LinearLayout labelRow = new LinearLayout(this);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams labelRowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        labelRowParams.topMargin = dp(10);
        tile.addView(labelRow, labelRowParams);

        FrameLayout iconBox = new FrameLayout(this);
        iconBox.setBackground(TvUi.shape(this, TvUi.SIGNAL, Color.TRANSPARENT, 0, 4f));
        ImageView folderSmall = new ImageView(this);
        folderSmall.setImageResource(R.drawable.ic_folder_small);
        folderSmall.setColorFilter(TvUi.SIGNAL_INK);
        iconBox.addView(folderSmall, new FrameLayout.LayoutParams(dp(13), dp(11), Gravity.CENTER));
        labelRow.addView(iconBox, new LinearLayout.LayoutParams(dp(24), dp(24)));

        TextView name = label(root.getName(), 20f, TvUi.INK, TvUi.W_BOLD, true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        nameParams.leftMargin = dp(10);
        labelRow.addView(name, nameParams);

        TextView meta = mono("CARPETA RAÍZ · OK PARA ENTRAR", 8.3f, TvUi.INK_3, TvUi.W_MEDIUM);
        meta.setLetterSpacing(0.08f);
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        metaParams.topMargin = dp(5);
        metaParams.leftMargin = dp(34);
        tile.addView(meta, metaParams);

        tile.setOnFocusChangeListener((view, focused) -> {
            name.setTypeface(TvUi.sans(this, focused ? TvUi.W_EXTRABOLD : TvUi.W_BOLD));
            if (focused) rootFocusId = root.getId();
        });
        TvUi.clickable(tile, () -> onRootTileSelected(root));
        return tile;
    }

    private void onRootTileSelected(VideoItem root) {
        if (currentServer == null || root == null) return;
        rootFocusId = root.getId();
        selectedFolder = root;
        rootPicker = false;
        rootPickerPane.setVisibility(View.GONE);
        libraryContent.setVisibility(View.VISIBLE);
        renderFolders();
        focusFolderRow(root.getId());
        prepareFolderLoading(root);
        selectFolder(root, true, true);
    }

    private void onRailFolderClicked(VideoItem folder) {
        if (currentServer == null || folder == null) return;
        prepareFolderLoading(folder);
        selectFolder(folder, true, false);
    }

    private void goUpLibrary() {
        if (currentServer == null) {
            showExitPanel();
            return;
        }
        if (rootPicker) {
            showExitPanel();
            return;
        }
        if (levels.isRoot()) {
            if (rootFolders != null && !rootFolders.isEmpty() && rootDirectVideoCount <= 0) {
                showRootBrowser(rootFocusId != null ? rootFocusId : rootTopId());
            } else {
                showExitPanel();
            }
            return;
        }
        if (levels.depth() == 2) {
            String leaving = levels.top().id;
            showRootBrowser(leaving);
            return;
        }
        BrowseStack.Level parent = levels.parent();
        if (parent == null) {
            showExitPanel();
            return;
        }
        levels.pop();
        if (!folderListStack.isEmpty()) {
            folders = folderListStack.remove(folderListStack.size() - 1);
        }
        VideoItem parentFolder = VideoItem.container(currentServer.getUdn(),
                parent.id, "", parent.name);
        selectedFolder = parentFolder;
        renderFolders();
        focusFolderRow(parent.id);
        prepareFolderLoading(parentFolder);
        selectFolder(parentFolder, false, false);
    }

    /** Salta a un nivel de la cadena del rail (ancestro o la carpeta abierta). */
    private void openLevel(BrowseStack.Level level) {
        if (currentServer == null || level == null) return;
        int guard = 0;
        while (levels.depth() > 1 && !level.id.equals(levels.top().id) && guard++ < 64) {
            levels.pop();
            if (!folderListStack.isEmpty()) {
                folders = folderListStack.remove(folderListStack.size() - 1);
            }
        }
        if (!level.id.equals(levels.top().id)) return;
        VideoItem target = VideoItem.container(currentServer.getUdn(), level.id, "", level.name);
        selectedFolder = target;
        renderFolders();
        focusFolderRow(level.id);
        prepareFolderLoading(target);
        selectFolder(target, false, false);
    }

    /**
     * Repite la lectura de lo que se está viendo: la carpeta abierta, el contenedor raíz o el
     * inicio (también en raíz, donde antes fallaba porque no había carpeta seleccionada).
     */
    private void reloadCurrentLibrary() {
        DlnaServer server = currentServer;
        if (server == null) return;
        if (rootPicker) {
            reloadRoot(server, false, rootFocusId);
            return;
        }
        if (selectedFolder != null && !BrowseStack.ROOT_ID.equals(selectedFolder.getId())) {
            VideoItem folder = selectedFolder;
            // Si la carpeta aún no es el nivel superior (falló al entrar), al reintentar se
            // desciende igual que en la navegación normal; si ya es el nivel, no se duplica.
            boolean descend = !folder.getId().equals(levels.top().id);
            prepareFolderLoading(folder);
            focusRailDefaultOrMenu();
            selectFolder(folder, descend, false);
            return;
        }
        if (selectedFolder == null) {
            // Error o vacío en la raíz: se repite la entrada completa (respeta la carpeta guardada).
            enterServer(server);
        } else if (!loadingLibrary) {
            reloadRoot(server, false, null);
        }
    }

    private void reloadRoot(DlnaServer server, boolean restoreSaved, String focusId) {
        rootPicker = false;
        loadingLibrary = true;
        loadingFolderName = null;
        folderLoadFailed = false;
        errorFolderName = null;
        folderIncomplete = false;
        videos = new ArrayList<>();
        rawFolderEntries = new ArrayList<>();
        rootPickerPane.setVisibility(View.GONE);
        libraryContent.setVisibility(View.VISIBLE);
        renderFolders();
        heroTitle.setText("Inicio");
        heroMeta.setText("Leyendo el inicio del servidor…");
        hideHeroRight();
        renderGrid();
        focusRailDefaultOrMenu();
        browseAsync(server, BrowseStack.ROOT_ID, result -> {
            if (server != currentServer) return;
            applyRootResult(server, result, restoreSaved, focusId);
        });
    }

    private void enterServer(DlnaServer server) {
        if (server == null) return;
        if (!server.getUdn().equals(library.getServerUdn())) {
            library.selectServer(server);
        }
        currentServer = server;
        selectedFolder = null;
        detailEntry = null;
        detailPoint = null;
        levels.reset();
        folderListStack.clear();
        rootFolders = new ArrayList<>();
        rootRawEntries = new ArrayList<>();
        rootDirectVideoCount = 0;
        rootIncomplete = false;
        folders = new ArrayList<>();
        videos = new ArrayList<>();
        rawFolderEntries = new ArrayList<>();
        folderLoadFailed = false;
        folderIncomplete = false;
        loadingFolderName = null;
        errorFolderName = null;
        rootPicker = false;
        rootFocusId = null;
        libraryContent.setVisibility(View.VISIBLE);
        rootPickerPane.setVisibility(View.GONE);
        showScreen(Screen.LIBRARY);
        showRootLoading("Leyendo el inicio del servidor…");
        browseAsync(server, BrowseStack.ROOT_ID, result -> {
            if (server != currentServer) return;
            applyRootResult(server, result, true, null);
        });
    }

    /**
     * Aplica la lectura de la raíz: si hay carpeta guardada se restaura su cadena; si hay raíces
     * se muestra el selector de fichas; si no hay ninguna, se abren los videos del contenedor raíz.
     */
    private void applyRootResult(DlnaServer server, DlnaContentRepository.BrowseResult result,
                                 boolean restoreSaved, String focusRootId) {
        // Si el usuario salió de Biblioteca mientras llegaba la raíz (Recepción, Opciones,
        // Detalle), el resultado no debe secuestrar la pantalla; al volver se repite la lectura.
        if (server != currentServer || rootPicker || screen != Screen.LIBRARY) return;
        if (result == null) {
            rootFolders = new ArrayList<>();
            folders = new ArrayList<>();
            showLibraryError(null);
            return;
        }
        rootRawEntries = new ArrayList<>(result.entries);
        rootFolders = containersSorted(result.entries);
        rootIncomplete = result.incomplete;
        rootDirectVideoCount = countVideos(result.entries);
        if (restoreSaved) {
            String savedId = library.getContainerId();
            if (savedId != null && !savedId.isBlank() && !BrowseStack.ROOT_ID.equals(savedId)) {
                VideoItem saved = VideoItem.container(server.getUdn(), savedId,
                        library.getParentId(), library.getContainerName());
                // Si la carpeta guardada ya no existe, se olvida y se vuelve a la raíz.
                Runnable forget = () -> {
                    if (server != currentServer) return;
                    Log.i(TAG, "La carpeta guardada " + savedId
                            + " ya no está en el servidor: se vuelve a la raíz");
                    library.forgetContainer();
                    enterServer(server);
                };
                loadingLibrary = true;
                folderLoadFailed = false;
                loadingFolderName = null;
                errorFolderName = null;
                folders = new ArrayList<>(rootFolders);
                renderFolders();
                heroTitle.setText("Inicio");
                heroMeta.setText("Volviendo a la carpeta…");
                hideHeroRight();
                renderGrid();
                updateLibraryChrome();
                restoreChain(server, savedChain(), 0, saved, forget);
                return;
            }
        }
        if (LibraryUiState.usesRootPicker(rootFolders.size(), rootDirectVideoCount)) {
            showRootBrowser(focusRootId);
        } else {
            showRootFolderContents(server, result.entries);
        }
    }

    private int countVideos(List<VideoItem> entries) {
        int count = 0;
        for (VideoItem entry : entries) {
            if (!entry.isContainer()) count++;
        }
        return count;
    }

    /** Servidor con videos directamente en la raíz y ninguna carpeta: se muestran sin ficha. */
    private void showRootFolderContents(DlnaServer server, List<VideoItem> entries) {
        selectedFolder = VideoItem.container(server.getUdn(), BrowseStack.ROOT_ID, "",
                BrowseStack.ROOT_NAME);
        rootRawEntries = new ArrayList<>(entries);
        levels.reset();
        folderListStack.clear();
        // Si además hay videos directos en la raíz, las carpetas raíz siguen disponibles en el
        // rail y «‹ Inicio» vuelve al selector; no se pierde ninguna entrada del contenedor.
        folders = rootFolders == null ? new ArrayList<>() : new ArrayList<>(rootFolders);
        rawFolderEntries = new ArrayList<>(entries);
        folderLoadFailed = false;
        loadingLibrary = false;
        loadingFolderName = null;
        errorFolderName = null;
        folderIncomplete = rootIncomplete;
        rootPicker = false;
        rootPickerPane.setVisibility(View.GONE);
        libraryContent.setVisibility(View.VISIBLE);
        library.selectContainer(BrowseStack.ROOT_ID, BrowseStack.ROOT_NAME,
                BrowseStack.ROOT_ID, BrowseStack.ROOT_NAME, BrowseStack.encode(levels.path()));
        videos = arrange(rawFolderEntries);
        renderFolders();
        if (videos.isEmpty()) setFolderHero(selectedFolder, 0);
        else setHero(videos.get(0));
        renderGrid();
        if (videos.isEmpty()) focusLibraryAction();
        else focusGridEntry(videos.get(0).stableKey());
    }

    /**
     * Niveles por donde se llega a la carpeta guardada, sin la raíz. Una versión anterior guardaba
     * solo el nivel padre: en ese caso ese es el único nivel.
     */
    private List<BrowseStack.Level> savedChain() {
        List<BrowseStack.Level> chain = new ArrayList<>();
        for (BrowseStack.Level level : BrowseStack.decode(library.getContainerPath())) {
            if (!BrowseStack.ROOT_ID.equals(level.id)) chain.add(level);
        }
        if (chain.isEmpty()) {
            String parentId = library.getParentId();
            if (parentId != null && !parentId.isBlank() && !BrowseStack.ROOT_ID.equals(parentId)) {
                chain.add(new BrowseStack.Level(parentId, library.getParentName()));
            }
        }
        return chain;
    }

    /**
     * Restaura la columna nivel por nivel, desde la raíz, hasta dejar abierta la carpeta guardada.
     * Así cada nivel tiene su padre real. Si un nivel ya no existe, se olvida y se vuelve a la raíz.
     */
    private void restoreChain(DlnaServer server, List<BrowseStack.Level> chain, int index,
                              VideoItem target, Runnable onMissing) {
        if (server != currentServer) return;
        if (index >= chain.size()) {
            selectFolder(target, false, false, onMissing, null);
            return;
        }
        BrowseStack.Level level = chain.get(index);
        VideoItem entry = VideoItem.container(server.getUdn(), level.id, "", level.name);
        selectFolder(entry, true, false, onMissing, () -> {
            // Sin subcarpetas no hay nivel que abrir: la ruta guardada ya no coincide.
            if (!level.id.equals(levels.top().id)) {
                onMissing.run();
                return;
            }
            restoreChain(server, chain, index + 1, target, onMissing);
        });
    }

    /**
     * Lee una carpeta y aplica el resultado: actualiza la columna, la grilla, el héroe y el foco.
     * La UI de carga la prepara quien navega ({@link #prepareFolderLoading}); la restauración de
     * la carpeta guardada encadena lecturas sin parpadeo.
     */
    private void selectFolder(VideoItem folder, boolean descend, boolean focusGrid) {
        selectFolder(folder, descend, focusGrid, null, null);
    }

    private void selectFolder(VideoItem folder, boolean descend, boolean focusGrid,
                              Runnable onMissing, Runnable onLoaded) {
        DlnaServer server = currentServer;
        if (server == null || folder == null) return;
        browseAsync(server, folder.getId(), result -> {
            if (server != currentServer || rootPicker) return;
            if (result == null) {
                if (onMissing != null) onMissing.run();
                else showLibraryError(folder.getName());
                return;
            }
            selectedFolder = folder;
            rawFolderEntries = new ArrayList<>(result.entries);
            folderLoadFailed = false;
            loadingLibrary = false;
            loadingFolderName = null;
            errorFolderName = null;
            folderIncomplete = result.incomplete;
            rootPicker = false;
            if (rootPickerPane != null) rootPickerPane.setVisibility(View.GONE);
            if (libraryContent != null) libraryContent.setVisibility(View.VISIBLE);
            // El nivel donde estaba la columna es el padre de la carpeta elegida (respaldo para
            // versiones anteriores); la ruta completa se guarda después de abrir sus subcarpetas.
            String parentId = levels.top().id;
            String parentName = levels.top().name;
            List<VideoItem> children = containersSorted(result.entries);
            if (descend && !children.isEmpty()) {
                folderListStack.add(new ArrayList<>(folders));
                levels.push(folder.getId(), folder.getName());
                folders = children;
            }
            library.selectContainer(folder.getId(), folder.getName(), parentId, parentName,
                    BrowseStack.encode(levels.path()));
            // Primero los videos: la columna cuenta la carpeta abierta con ellos.
            videos = arrange(rawFolderEntries);
            renderFolders();
            if (videos.isEmpty()) setFolderHero(folder, children.size());
            else setHero(videos.get(0));
            renderGrid();
            if (onLoaded != null) {
                onLoaded.run();
                return;
            }
            // Al volver del reproductor con la biblioteca recreada, el foco va al video que se veía.
            if (pendingFocusKey != null && indexOfVideo(pendingFocusKey) >= 0) {
                String key = pendingFocusKey;
                pendingFocusKey = null;
                focusGridEntry(key);
                return;
            }
            if (videos.isEmpty()) {
                focusLibraryAction();
            } else if (focusGrid) {
                focusGridEntry(videos.get(0).stableKey());
            } else {
                focusFolderRow(folder.getId());
            }
        });
    }

    /** Error de lectura: la columna y el contexto se conservan; el foco va a «Volver a leer». */
    private void showLibraryError(String folderName) {
        loadingLibrary = false;
        loadingFolderName = null;
        folderLoadFailed = true;
        errorFolderName = folderName;
        folderIncomplete = false;
        videos = new ArrayList<>();
        rawFolderEntries = new ArrayList<>();
        rootPicker = false;
        if (rootPickerPane != null) rootPickerPane.setVisibility(View.GONE);
        if (libraryContent != null) libraryContent.setVisibility(View.VISIBLE);
        renderFolders();
        heroTitle.setText(folderName != null ? folderName
                : (selectedFolder != null ? selectedFolder.getName() : "Inicio"));
        heroMeta.setText("No se pudo leer la carpeta del servidor.");
        hideHeroRight();
        renderGrid();
        focusLibraryAction();
    }

    private void reapplyLibraryOptions() {
        if (folderLoadFailed || loadingLibrary || rootPicker || selectedFolder == null) return;
        videos = arrange(rawFolderEntries);
        if (videos.isEmpty()) {
            setFolderHero(selectedFolder, containersSorted(rawFolderEntries).size());
        } else {
            int focusedIndex = focusedGridIndex();
            setHero(focusedIndex >= 0 && focusedIndex < videos.size()
                    ? videos.get(focusedIndex)
                    : videos.get(0));
        }
        renderGrid();
        if (optionsScreen != null && screen == Screen.OPTIONS) {
            optionsScreen.setLibraryStats(videos.size(),
                    LibraryUiState.hiddenCount(rawVideoCount(), videos.size()));
        }
    }

    private int focusedGridIndex() {
        View focused = getCurrentFocus();
        if (focused == null || grid == null) return -1;
        RecyclerView.ViewHolder holder = grid.findContainingViewHolder(focused);
        if (holder == null) return -1;
        int position = holder.getBindingAdapterPosition();
        return position == RecyclerView.NO_POSITION ? -1 : position;
    }

    private Set<String> supportedMimes() {
        if (!supportedMimesLoaded) {
            supportedMimes = DlnaMediaFormat.supportedDecoderMimes();
            supportedMimesLoaded = true;
        }
        return supportedMimes;
    }

    /** Videos de la carpeta: sin los que la TV no puede abrir (si la opción lo pide) y en el orden elegido. */
    private List<VideoItem> arrange(List<VideoItem> entries) {
        boolean showUnplayable = settings.showUnplayable();
        return LibraryArrangement.arrange(
                entries,
                settings.sortOrder(),
                showUnplayable,
                showUnplayable ? null : supportedMimes()
        );
    }

    private List<VideoItem> containersSorted(List<VideoItem> entries) {
        List<VideoItem> list = new ArrayList<>();
        for (VideoItem entry : entries) {
            if (entry.isContainer()) list.add(entry);
        }
        Collections.sort(list, (left, right) -> left.getName().toLowerCase(Locale.ROOT)
                .compareTo(right.getName().toLowerCase(Locale.ROOT)));
        return list;
    }

    private void browseAsync(DlnaServer server, String containerId, BrowseCallback callback) {
        int generation = ++browseGeneration;
        dlnaExecutor.submit(() -> {
            DlnaContentRepository.BrowseResult loaded;
            try {
                loaded = contentRepository.browse(server, containerId);
            } catch (Exception error) {
                Log.w(TAG, "No se pudo leer la carpeta DLNA " + containerId, error);
                loaded = null;
            }
            DlnaContentRepository.BrowseResult result = loaded;
            mainHandler.post(() -> {
                if (generation != browseGeneration || isFinishing()) return;
                callback.onBrowsed(result);
            });
        });
    }

    private interface BrowseCallback {
        void onBrowsed(DlnaContentRepository.BrowseResult result);
    }

    // ---------------------------------------------------------------- héroe de la biblioteca

    private void clearHero() {
        heroTitle.setText("");
        heroMeta.setText("");
        hideHeroRight();
    }

    /** Héroe con el video enfocado: título, línea técnica y avance guardado o duración/calidad. */
    private void setHero(VideoItem entry) {
        if (entry == null) return;
        MediaInfo media = entry.getMedia();
        String year = DlnaMediaFormat.year(media.date);
        String technical = DlnaMediaFormat.mediaLine(media);
        heroTitle.setText(entry.getName());
        heroMeta.setText(DlnaMediaFormat.join(Arrays.asList(year, technical), " · "));

        PlaybackResumeStore.ResumePoint point = resumeStore == null
                ? null
                : resumeStore.get(entry.stableKey(), System.currentTimeMillis());
        heroRight.setVisibility(View.VISIBLE);
        if (point != null) {
            heroResumeGroup.setVisibility(View.VISIBLE);
            heroFallbackGroup.setVisibility(View.GONE);
            heroResumeLabel.setText("● RETOMAR · " + retentionPhrase().toUpperCase(new Locale("es")));
            int percent = DlnaMediaFormat.percent(point.positionMs, point.durationMs);
            heroPercent.setText(percent + " %");
            heroTimes.setText(DlnaMediaFormat.duration(point.positionMs) + " / "
                    + DlnaMediaFormat.duration(point.durationMs));
            FrameLayout.LayoutParams fillParams =
                    (FrameLayout.LayoutParams) heroBarFill.getLayoutParams();
            fillParams.width = Math.round(dp(HERO_BAR_WIDTH_DP) * percent / 100f);
            heroBarFill.setLayoutParams(fillParams);
        } else {
            heroResumeGroup.setVisibility(View.GONE);
            heroFallbackGroup.setVisibility(View.VISIBLE);
            heroFallbackLabel.setText("DURACIÓN");
            heroFallbackMain.setText(entry.getDurationMs() > 0L
                    ? DlnaMediaFormat.duration(entry.getDurationMs()) : "—");
            String quality = DlnaMediaFormat.qualityLabel(media.height());
            heroFallbackQuality.setText(quality);
            heroFallbackQuality.setVisibility(quality.isEmpty() ? View.GONE : View.VISIBLE);
            heroFallbackCaption.setText("Sin empezar");
        }
        showBackdrop(entry);
    }

    /** Carpeta sin videos visibles: el héroe lleva su nombre y el estado (ocultos o subcarpetas). */
    private void setFolderHero(VideoItem folder, int subfolders) {
        if (folder == null) {
            clearHero();
            return;
        }
        heroTitle.setText(folder.getName());
        int hidden = LibraryUiState.hiddenCount(rawVideoCount(), videos.size());
        if (hidden > 0) {
            heroMeta.setText(hidden == 1 ? "1 archivo oculto" : hidden + " archivos ocultos");
        } else if (subfolders > 0) {
            heroMeta.setText(subfolders == 1 ? "1 subcarpeta" : subfolders + " subcarpetas");
        } else {
            heroMeta.setText("Sin videos en esta carpeta.");
        }
        hideHeroRight();
    }

    /**
     * Fondo ambiente: reduce la miniatura 16 veces y la vuelve a ampliar. Así se pierde
     * el detalle y queda como luz de fondo, no como imagen nítida a pantalla completa.
     */
    private static Bitmap ambient(Bitmap source) {
        if (source == null || source.getWidth() < 2 || source.getHeight() < 2) return source;
        int smallWidth = Math.max(1, source.getWidth() / 16);
        int smallHeight = Math.max(1, source.getHeight() / 16);
        Bitmap small = Bitmap.createScaledBitmap(source, smallWidth, smallHeight, true);
        return Bitmap.createScaledBitmap(small, source.getWidth(), source.getHeight(), true);
    }

    /** Fondo: la miniatura del video marcado con cruce de 500 ms, o un degradado si no hay. */
    private void showBackdrop(VideoItem entry) {
        String token = entry.stableKey() + ":" + backdropFlip;
        backdropToken = token;
        thumbnailRepository.load(entry, (bitmap, ignoredSource) -> {
            if (!token.equals(backdropToken)) return;
            // Cruce: la capa oculta recibe la imagen y la visible se desvanece.
            ImageView incoming = backdropFlip % 2 == 0 ? backdropA : backdropB;
            ImageView outgoing = incoming == backdropA ? backdropB : backdropA;
            incoming.setImageBitmap(ambient(bitmap));
            incoming.setBackground(bitmap == null ? TvUi.gradientFor(entry.getName()) : null);
            incoming.animate().alpha(1f).setDuration(500L).start();
            outgoing.animate().alpha(0f).setDuration(500L).start();
            backdropFlip++;
        });
    }

    private void openEntry(VideoItem entry) {
        PlaybackResumeStore.ResumePoint point = resumeStore.get(
                entry.stableKey(), System.currentTimeMillis());
        if (point != null) {
            openDetail(entry, point);
        } else {
            startPlayer(entry, 0L);
        }
    }

    /** Lleva el foco a la tarjeta de un video, con la grilla desplazada para que se vea entera. */
    private void focusGridEntry(String key) {
        int index = indexOfVideo(key);
        if (index < 0) return;
        grid.scrollToPosition(index);
        focusGridPosition(index, 10);
    }

    /** La grilla se dibuja después de desplazarse: se reintenta unas veces hasta encontrar la tarjeta. */
    private void focusGridPosition(int index, int attemptsLeft) {
        if (grid == null) return;
        grid.post(() -> {
            if (screen != Screen.LIBRARY || rootPicker || menuOpen || exitOpen) return;
            RecyclerView.ViewHolder holder = grid.findViewHolderForAdapterPosition(index);
            if (holder != null) {
                View tile = holder.itemView;
                tile.requestFocus();
                // El foco puede llegar antes del layout: cuando la tarjeta ya tiene posición, se
                // repite su camino de foco (marco y título), igual que un foco normal.
                tile.post(() -> VideoAdapter.replayFocus(tile));
            } else if (attemptsLeft > 1) {
                grid.postDelayed(() -> focusGridPosition(index, attemptsLeft - 1), 30L);
            }
        });
    }

    private int indexOfVideo(String key) {
        if (key == null || key.isEmpty()) return -1;
        for (int i = 0; i < videos.size(); i++) {
            if (key.equals(videos.get(i).stableKey())) return i;
        }
        return -1;
    }

    /** Video que sigue al dado en la carpeta, o null si era el último. */
    private VideoItem videoAfter(String key) {
        int index = indexOfVideo(key);
        return index >= 0 && index + 1 < videos.size() ? videos.get(index + 1) : null;
    }

    // ---------------------------------------------------------------- detalle

    private void buildDetail() {
        detailTopBar = TvChrome.topBar(this, "Biblioteca / inicio / Detalle",
                TvChrome.LINK_IDLE, "", 0, this::openMenu);
        screenDetail.addView(detailTopBar.getView(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(CardLayoutMath.TOPBAR_HEIGHT_DP)));
        bodyDetail = new FrameLayout(this);
        screenDetail.addView(bodyDetail, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        hintDetail = hintSlot();
        screenDetail.addView(hintDetail, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        setHint(hintDetail, DETAIL_HINTS, NOTE);

        // Portada a sangre + velos de lectura (el fondo ambiente vive en la raíz).
        View shade = new View(this);
        shade.setBackgroundColor(0x66000000);
        bodyDetail.addView(shade, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        View leftShade = new View(this);
        leftShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xD90D0F0E, 0xA60D0F0E, 0x330D0F0E, 0x00000000}));
        bodyDetail.addView(leftShade, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        View bottomShade = new View(this);
        bottomShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xF20D0F0E, 0xA60D0F0E, 0x00000000}));
        bodyDetail.addView(bottomShade, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        View topShade = new View(this);
        topShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xB3000000, 0x00000000}));
        bodyDetail.addView(topShade, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(110)));

        // Meta de ruta y técnica, arriba a la derecha.
        LinearLayout metaBlock = new LinearLayout(this);
        metaBlock.setOrientation(LinearLayout.VERTICAL);
        metaBlock.setGravity(Gravity.END);
        detailFile = mono("", 8.7f, TvUi.INK_2, TvUi.W_REGULAR);
        detailFile.setSingleLine(true);
        detailFile.setEllipsize(TextUtils.TruncateAt.END);
        detailFile.setGravity(Gravity.END);
        metaBlock.addView(detailFile);
        detailTech = mono("", 8.7f, TvUi.INK_3, TvUi.W_REGULAR);
        detailTech.setSingleLine(true);
        detailTech.setEllipsize(TextUtils.TruncateAt.END);
        detailTech.setGravity(Gravity.END);
        LinearLayout.LayoutParams techParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        techParams.topMargin = dp(4);
        metaBlock.addView(detailTech, techParams);
        FrameLayout.LayoutParams metaBlockParams = new FrameLayout.LayoutParams(
                dp(660), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        metaBlockParams.topMargin = dp(20);
        metaBlockParams.rightMargin = dp(LIBRARY_MARGIN_DP);
        bodyDetail.addView(metaBlock, metaBlockParams);

        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        FrameLayout.LayoutParams blockParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.START);
        blockParams.leftMargin = dp(37);
        blockParams.rightMargin = dp(37);
        blockParams.bottomMargin = dp(40);
        bodyDetail.addView(block, blockParams);

        detailEyebrow = mono("", 9.3f, TvUi.SIGNAL, TvUi.W_SEMIBOLD);
        detailEyebrow.setLetterSpacing(0.14f);
        detailEyebrow.setSingleLine(true);
        block.addView(detailEyebrow);

        detailTitle = TvUi.text(this, "", 61.3f, TvUi.INK, TvUi.W_EXTRABOLD, false);
        detailTitle.setLineSpacing(0, 0.94f);
        detailTitle.setMaxLines(2);
        detailTitle.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        titleParams.topMargin = dp(8);
        block.addView(detailTitle, titleParams);

        detailFacts = new LinearLayout(this);
        detailFacts.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams factsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        factsParams.topMargin = dp(22);
        block.addView(detailFacts, factsParams);

        FrameLayout progressHead = new FrameLayout(this);
        progressHead.setLayoutParams(new LinearLayout.LayoutParams(
                dp(DETAIL_BAR_WIDTH_DP), LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView progressLabel = mono("AVANCE GUARDADO", 8.7f, TvUi.INK_3, TvUi.W_MEDIUM);
        progressLabel.setLetterSpacing(0.12f);
        progressLabel.setSingleLine(true);
        progressHead.addView(progressLabel, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START));
        detailPercent = mono("", 19.3f, TvUi.INK, TvUi.W_SEMIBOLD);
        detailPercent.setSingleLine(true);
        detailPercent.setGravity(Gravity.END);
        progressHead.addView(detailPercent, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END));
        LinearLayout.LayoutParams headParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        headParams.topMargin = dp(20);
        block.addView(progressHead, headParams);

        FrameLayout barTrack = new FrameLayout(this);
        barTrack.setClipChildren(false);
        View barBase = new View(this);
        barBase.setBackground(TvUi.shape(this, TvUi.LINE_STRONG, Color.TRANSPARENT, 0, 1.5f));
        barTrack.addView(barBase, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(3), Gravity.CENTER_VERTICAL));
        detailBarFill = new View(this);
        detailBarFill.setBackground(TvUi.shape(this, TvUi.SIGNAL, Color.TRANSPARENT, 0, 1.5f));
        barTrack.addView(detailBarFill, new FrameLayout.LayoutParams(0, dp(3),
                Gravity.CENTER_VERTICAL | Gravity.START));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                dp(DETAIL_BAR_WIDTH_DP), dp(10));
        barParams.topMargin = dp(6);
        block.addView(barTrack, barParams);

        detailProgress = mono("", 9.3f, TvUi.INK_3, TvUi.W_REGULAR);
        detailProgress.setSingleLine(true);
        detailProgress.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        progressParams.topMargin = dp(8);
        block.addView(detailProgress, progressParams);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setClipChildren(false);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        actionsParams.topMargin = dp(16);
        block.addView(actions, actionsParams);
        detailResume = actionButton("Reanudar", TvUi.BUTTON_PRIMARY, R.drawable.ic_play_outline);
        detailFromStart = actionButton("Desde el inicio", TvUi.BUTTON_SECONDARY,
                R.drawable.ic_menu_reload);
        detailBack = actionButton("← Volver a la carpeta", TvUi.BUTTON_GHOST, 0);
        LinearLayout.LayoutParams resumeParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        resumeParams.rightMargin = dp(9);
        actions.addView(detailResume, resumeParams);
        LinearLayout.LayoutParams startParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        startParams.rightMargin = dp(9);
        actions.addView(detailFromStart, startParams);
        actions.addView(detailBack);
        TvUi.clickable(detailResume, () -> startPlayer(detailEntry, detailStart()));
        TvUi.clickable(detailFromStart, () -> startPlayer(detailEntry, 0L));
        TvUi.clickable(detailBack, this::backToLibraryFromDetail);
    }

    private void openDetail(VideoItem entry, PlaybackResumeStore.ResumePoint point) {
        detailEntry = entry;
        detailPoint = point;
        returnScreen = Screen.LIBRARY;
        MediaInfo media = entry.getMedia();
        String folder = selectedFolder == null ? "" : selectedFolder.getName();
        String server = currentServer == null ? "" : currentServer.getFriendlyName();
        String year = DlnaMediaFormat.year(media.date);
        String duration = entry.getDurationMs() > 0L
                ? DlnaMediaFormat.duration(entry.getDurationMs()) : "";
        detailEyebrow.setText(DlnaMediaFormat.join(Arrays.asList(
                point != null ? "REANUDAR" : "DISPONIBLE", year, duration), " · "));
        detailTitle.setText(entry.getName());

        detailFacts.removeAllViews();
        addFact(detailFacts, "Imagen", DlnaMediaFormat.qualityLabel(media.height()), 0);
        addFact(detailFacts, "Formato", DlnaMediaFormat.channelWords(media.codecs), 28);
        String file = DlnaMediaFormat.join(Arrays.asList(
                DlnaMediaFormat.size(media.sizeBytes),
                DlnaMediaFormat.mbps(media.bitrateBytesPerSecond)), " · ");
        addFact(detailFacts, "Archivo", file, 28);

        // En el detalle el video no está sonando: la barra muestra el avance guardado.
        int percent = point == null ? 0 : DlnaMediaFormat.percent(point.positionMs, point.durationMs);
        detailPercent.setText(point == null ? "0 %" : percent + " %");
        FrameLayout.LayoutParams fillParams =
                (FrameLayout.LayoutParams) detailBarFill.getLayoutParams();
        fillParams.width = Math.round(dp(DETAIL_BAR_WIDTH_DP) * percent / 100f);
        detailBarFill.setLayoutParams(fillParams);
        if (point != null) {
            detailProgress.setText(DlnaMediaFormat.duration(point.positionMs) + " de "
                    + DlnaMediaFormat.duration(point.durationMs) + " · Quedan "
                    + DlnaMediaFormat.remaining(point.durationMs - point.positionMs)
                    + " · Se recuerda " + retentionPhrase());
            detailResume.setText("Reanudar desde " + DlnaMediaFormat.duration(point.positionMs));
        } else {
            detailProgress.setText("Sin empezar · Duración "
                    + DlnaMediaFormat.duration(entry.getDurationMs()));
            detailResume.setText("Reproducir");
        }
        detailFile.setText(DlnaMediaFormat.join(
                Arrays.asList(server, folder.isEmpty() ? "Inicio" : folder, entry.getName()), " / "));
        detailTech.setText(DlnaMediaFormat.mediaLine(media));
        detailTopBar.setContext(LibraryUiState.detailContext(
                selectedFolder != null ? selectedFolder.getId() : null,
                selectedFolder != null ? selectedFolder.getName() : null));
        updateTopBars();
        showScreen(Screen.DETAIL);
        showBackdrop(entry);
        View primary = detailResume;
        primary.post(() -> {
            if (screen == Screen.DETAIL && !menuOpen && !exitOpen) primary.requestFocus();
        });
    }

    private long detailStart() {
        return detailPoint == null ? 0L : detailPoint.positionMs;
    }

    private void addFact(LinearLayout row, String label, String value, int rightMarginDp) {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.rightMargin = dp(rightMarginDp);
        column.setLayoutParams(params);
        TextView name = mono(label.toUpperCase(new Locale("es")), 8.7f, TvUi.INK_3, TvUi.W_MEDIUM);
        name.setLetterSpacing(0.12f);
        name.setSingleLine(true);
        column.addView(name);
        TextView content = label(value == null || value.isEmpty() ? "—" : value,
                14f, TvUi.INK, TvUi.W_BOLD, true);
        content.setSingleLine(true);
        LinearLayout.LayoutParams contentParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        contentParams.topMargin = dp(4);
        column.addView(content, contentParams);
        row.addView(column);
    }

    private void backToLibraryFromDetail() {
        VideoItem entry = detailEntry;
        if (screen != Screen.DETAIL) {
            showScreen(Screen.LIBRARY);
            updateLibraryChrome();
            return;
        }
        if (loadingLibrary && currentServer != null) {
            // La lectura de la raíz quedó pendiente mientras se veía el detalle: se retoma.
            enterServer(currentServer);
            return;
        }
        showScreen(Screen.LIBRARY);
        updateLibraryChrome();
        if (entry != null && indexOfVideo(entry.stableKey()) >= 0) {
            focusGridEntry(entry.stableKey());
        } else {
            focusLibraryOnReturn();
        }
    }

    private String retentionPhrase() {
        switch (settings.resumeRetention()) {
            case PlayerSettings.RETENTION_DAY:
                return "por 1 día";
            case PlayerSettings.RETENTION_FOREVER:
                return "siempre";
            default:
                return "por 1 hora";
        }
    }

    // ---------------------------------------------------------------- reproductor

    private void startPlayer(VideoItem entry, long startMs) {
        if (entry == null || entry.getUri() == null) return;
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra(PlayerActivity.EXTRA_URI, entry.getUri().toString());
        intent.putExtra(PlayerActivity.EXTRA_TITLE, entry.getName());
        intent.putExtra(PlayerActivity.EXTRA_DURATION, entry.getDurationMs());
        intent.putExtra(PlayerActivity.EXTRA_RESUME_KEY, entry.stableKey());
        intent.putExtra(PlayerActivity.EXTRA_START_MS, startMs);
        intent.putExtra(PlayerActivity.EXTRA_RETENTION_MS, settings.resumeRetentionMs());
        intent.putExtra(PlayerActivity.EXTRA_SERVER,
                currentServer == null ? "" : currentServer.getFriendlyName());
        intent.putExtra(PlayerActivity.EXTRA_FOLDER,
                selectedFolder == null ? "" : selectedFolder.getName());
        Uri uri = entry.getUri();
        intent.putExtra(PlayerActivity.EXTRA_HOST, uri.getHost() == null ? "" : uri.getHost());
        int index = videos.indexOf(entry);
        if (index >= 0 && index + 1 < videos.size()) {
            VideoItem next = videos.get(index + 1);
            intent.putExtra(PlayerActivity.EXTRA_NEXT_TITLE, next.getName());
            intent.putExtra(PlayerActivity.EXTRA_NEXT_DURATION, next.getDurationMs());
        }
        playingKey = entry.stableKey();
        thumbnailRepository.pause();
        startActivityForResult(intent, REQUEST_PLAYER);
    }

    /**
     * Vuelve del reproductor. Si el video terminó y hay otro en la carpeta, sigue con él; si no,
     * la biblioteca queda con el foco en el video que se reprodujo.
     */
    private void handlePlayerResult(int resultCode, Intent data) {
        String key = data == null ? "" : data.getStringExtra(PlayerActivity.EXTRA_RESULT_KEY);
        if (key == null || key.isEmpty()) key = playingKey;
        boolean ended = resultCode == RESULT_OK
                && data != null
                && data.getBooleanExtra(PlayerActivity.EXTRA_RESULT_ENDED, false);
        if (ended) {
            VideoItem next = videoAfter(key);
            if (next != null) {
                startPlayer(next, -1L);
                return;
            }
            showScreen(Screen.LIBRARY);
        }
        pendingFocusKey = key;
    }

    /**
     * Grilla que desplaza por filas completas, siempre en múltiplos del alto de fila:
     * <ul>
     *   <li>si la tarjeta con foco está en una fila por encima de la vista, esa fila se alinea
     *   al padding superior (queda entera, sin media fila arriba);</li>
     *   <li>si está en una fila por debajo, la grilla baja lo justo, en filas enteras, para que
     *   esa fila entre completa (con su separación).</li>
     * </ul>
     * Una fila ya visible por completo no mueve nada (el desplazamiento horizontal no salta).
     */
    private static final class RowGridLayoutManager extends GridLayoutManager {
        RowGridLayoutManager(android.content.Context context, int spanCount) {
            super(context, spanCount);
        }

        @Override
        public boolean requestChildRectangleOnScreen(@NonNull RecyclerView parent,
                                                     @NonNull View child,
                                                     @NonNull Rect rect, boolean immediate,
                                                     boolean focusedChildVisible) {
            if (parent.isComputingLayout()) return false;
            int visibleTop = parent.getPaddingTop();
            int visibleBottom = parent.getHeight() - parent.getPaddingBottom();
            int top = getDecoratedTop(child);
            int bottom = getDecoratedBottom(child);
            // La altura decorada incluye la separación de la fila: es el paso de una fila a otra.
            int stride = getDecoratedMeasuredHeight(child);
            if (top < visibleTop) {
                parent.scrollBy(0, top - visibleTop);
                return true;
            }
            if (bottom > visibleBottom && stride > 0) {
                int missing = bottom - visibleBottom;
                int rows = (missing + stride - 1) / stride;
                parent.scrollBy(0, rows * stride);
                return true;
            }
            return false;
        }
    }

    // ---------------------------------------------------------------- opciones

    private void buildOptions() {
        // OptionsScreen se construye al abrirla: su TopBar recibe el servidor actual y el botón
        // Menú abre el panel D-pad (también desde Opciones).
        screenOptions.setBackgroundColor(TvUi.ROOM);
    }

    private OptionsScreen.Host optionsHost() {
        return new OptionsScreen.Host() {
            @Override
            public void onLibraryOptionsChanged() {
                reapplyLibraryOptions();
            }

            @Override
            public void onRetentionChanged() {
                resumeStore = new PlaybackResumeStore(MainActivity.this,
                        settings.resumeRetentionMs());
                adapter.setResume(resumeStore);
            }

            @Override
            public void onClearThumbnails() {
                showClearThumbnailsDialog();
            }

            @Override
            public void onOpenServersRequested() {
                closeOptions();
                startDiscovery(false);
            }

            @Override
            public void onCheckUpdatesRequested() {
                appUpdater.checkForUpdates(true);
            }
        };
    }

    private void showOptions() {
        if (screen == Screen.OPTIONS) return;
        returnScreen = screen;
        optionsReturnFocus = getCurrentFocus();
        String serverName = currentServer == null ? "Sin emisora" : currentServer.getFriendlyName();
        optionsScreen = new OptionsScreen(this, settings, optionsHost(), APP_VERSION,
                serverName, this::openMenu);
        if (!rootPicker && !loadingLibrary && !folderLoadFailed && selectedFolder != null) {
            optionsScreen.setLibraryStats(videos.size(),
                    LibraryUiState.hiddenCount(rawVideoCount(), videos.size()));
        }
        optionsScreen.setServerAddress(serverAddress());
        screenOptions.removeAllViews();
        screenOptions.addView(optionsScreen.getView(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.MATCH_PARENT));
        showScreen(Screen.OPTIONS);
        optionsScreen.show(optionsTab);
        final OptionsScreen opened = optionsScreen;
        View first = opened.firstFocus();
        if (first != null) {
            first.post(() -> {
                if (screen == Screen.OPTIONS && optionsScreen == opened
                        && !menuOpen && !exitOpen) {
                    first.requestFocus();
                }
            });
        }
        adapter.refresh();
        updateThumbnailStats();
    }

    private void closeOptions() {
        if (screen != Screen.OPTIONS) return;
        if (optionsScreen != null) optionsTab = optionsScreen.selectedTab();
        Screen back = returnScreen == Screen.OPTIONS ? Screen.LIBRARY : returnScreen;
        showScreen(back);
        boolean recoverLibrary = back == Screen.LIBRARY && loadingLibrary && currentServer != null;
        View target = optionsReturnFocus;
        optionsReturnFocus = null;
        optionsScreen = null;
        screenOptions.removeAllViews();
        if (recoverLibrary) {
            enterServer(currentServer);
            enterImmersiveMode();
            return;
        }
        if (target != null && target.isAttachedToWindow() && target.isShown()
                && target.requestFocus()) {
            // Foco devuelto al origen (fila que abrió Opciones, botón Menú, etc.).
        } else {
            focusReturnFallback(back);
        }
        if (back == Screen.SERVERS && serversMode == SERVERS_SEARCHING) startServersSweep();
        enterImmersiveMode();
    }

    private void focusReturnFallback(Screen back) {
        if (back == null) return;
        switch (back) {
            case SERVERS:
                focusServersDefault();
                break;
            case DETAIL:
                if (detailResume != null) detailResume.post(detailResume::requestFocus);
                break;
            case LIBRARY:
                focusLibraryOnReturn();
                break;
            default:
                break;
        }
    }

    private void updateThumbnailStats() {
        thumbnailCacheExecutor.submit(() -> {
            long[] stats = thumbnailRepository.cacheStats();
            mainHandler.post(() -> {
                if (isFinishing()) return;
                lastThumbnailCount = stats[0];
                lastThumbnailBytes = stats[1];
                if (optionsScreen != null && screen == Screen.OPTIONS) {
                    optionsScreen.setThumbnailStats(stats[0], stats[1]);
                }
            });
        });
    }

    private void showClearThumbnailsDialog() {
        Dialog dialog = new Dialog(this);
        clearDialog = dialog;
        dialog.setCanceledOnTouchOutside(false);
        // El layout y la tipografía los prepara el port de Opciones; con count/bytes rellena el
        // mensaje con el recuento real (si aún no hay estadísticas, deja el texto por defecto).
        View content = OptionsScreen.inflateClearThumbnailsDialog(
                this, dialog, lastThumbnailCount, lastThumbnailBytes);
        Button cancel = content.findViewById(R.id.cancel_clear_thumbnails);
        Button clear = content.findViewById(R.id.confirm_clear_thumbnails);
        cancel.setOnClickListener(view -> dialog.dismiss());
        clear.setOnClickListener(view -> {
            dialog.dismiss();
            thumbnailCacheExecutor.submit(() -> {
                thumbnailRepository.clearAll();
                mainHandler.post(() -> {
                    if (isFinishing()) return;
                    lastThumbnailCount = 0L;
                    lastThumbnailBytes = 0L;
                    adapter.refresh();
                    updateThumbnailStats();
                });
            });
        });
        // Decisión aprobada: el foco inicial del diálogo de borrado queda en «Cancelar».
        dialog.setOnShowListener(ignored -> cancel.requestFocus());
        dialog.setOnDismissListener(ignored -> {
            if (clearDialog == dialog) clearDialog = null;
            if (!isFinishing()) enterImmersiveMode();
        });
        dialog.show();
        OptionsScreen.sizeDialogWindow(this, dialog, 0.68f);
    }

    /** «ip:puerto» del servidor actual, leído del descriptor anunciado; vacío si no se conoce. */
    private String serverAddress() {
        if (currentServer == null || currentServer.getContentDirectoryService() == null) return "";
        try {
            org.jupnp.model.meta.Device<?, ?, ?> device =
                    currentServer.getContentDirectoryService().getDevice();
            if (device == null) return "";
            org.jupnp.model.meta.DeviceIdentity identity = device.getIdentity();
            if (!(identity instanceof org.jupnp.model.meta.RemoteDeviceIdentity)) return "";
            java.net.URL descriptor =
                    ((org.jupnp.model.meta.RemoteDeviceIdentity) identity).getDescriptorURL();
            if (descriptor == null || descriptor.getHost() == null
                    || descriptor.getHost().isEmpty()) {
                return "";
            }
            int port = descriptor.getPort();
            return port > 0 ? descriptor.getHost() + ":" + port : descriptor.getHost();
        } catch (Exception ignored) {
            return "";
        }
    }

    // ---------------------------------------------------------------- menú D-pad

    /**
     * Panel «Menú» anclado arriba a la izquierda sobre un velo: cabecera con contexto y chip
     * MANDO, secciones Ahora / Ir a / Sesión, filas con foco naranja y pie con atajos. Sin buscador.
     */
    private void buildMenu() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(TvUi.shape(this, TvUi.SURFACE, TvUi.LINE_STRONG, 1, 8f));
        panel.setClipChildren(false);
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(
                dp(MENU_PANEL_WIDTH_DP), FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        panelParams.leftMargin = dp(MENU_PANEL_LEFT_DP);
        panelParams.topMargin = dp(MENU_PANEL_TOP_DP);
        screenMenu = veiledScreen(panel, panelParams);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(20), dp(12), dp(18), dp(12));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_menu_lines);
        icon.setColorFilter(TvUi.SIGNAL);
        icon.setBackground(TvUi.shape(this, TvUi.SURFACE_2, TvUi.LINE_STRONG, 1, 4f));
        icon.setPadding(dp(8), dp(8), dp(8), dp(8));
        header.addView(icon, new LinearLayout.LayoutParams(dp(32), dp(32)));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titlesParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        titlesParams.leftMargin = dp(12);
        header.addView(titles, titlesParams);
        TextView title = label("Menú", 17.3f, TvUi.INK, TvUi.W_EXTRABOLD, true);
        titles.addView(title);
        menuContext = mono("", 8.3f, TvUi.INK_3, TvUi.W_MEDIUM);
        menuContext.setLetterSpacing(0.1f);
        menuContext.setAllCaps(true);
        menuContext.setSingleLine(true);
        menuContext.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams contextParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        contextParams.topMargin = dp(2);
        titles.addView(menuContext, contextParams);

        TextView chip = mono("MANDO", 7.3f, TvUi.INK_2, TvUi.W_SEMIBOLD);
        chip.setLetterSpacing(0.12f);
        chip.setSingleLine(true);
        chip.setBackground(TvUi.shape(this, Color.TRANSPARENT, TvUi.LINE_STRONG, 1, 3f));
        chip.setPadding(dp(7), dp(4), dp(7), dp(4));
        header.addView(chip);
        panel.addView(header);

        panel.addView(hairline(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));

        menuList = new LinearLayout(this);
        menuList.setOrientation(LinearLayout.VERTICAL);
        menuList.setClipChildren(false);
        menuList.setPadding(0, dp(5), 0, dp(5));
        panel.addView(menuList);

        panel.addView(hairline(), new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)));
        LinearLayout footer = new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(dp(18), dp(8), dp(18), dp(8));
        menuHint(footer, "▲ ▼", "Navegar");
        menuHint(footer, "OK", "Ejecutar");
        menuHint(footer, "ATRÁS", "Cerrar");
        View spacer = new View(this);
        footer.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView dPad = mono("D-PAD · SIN BUSCADOR", 7.3f, TvUi.INK_4, TvUi.W_MEDIUM);
        dPad.setLetterSpacing(0.08f);
        dPad.setSingleLine(true);
        footer.addView(dPad);
        panel.addView(footer);
    }

    private void menuHint(LinearLayout row, String keyText, String labelText) {
        TextView key = mono(keyText, 7.3f, TvUi.INK, TvUi.W_SEMIBOLD);
        key.setSingleLine(true);
        key.setLetterSpacing(0.03f);
        key.setBackground(TvUi.shape(this, TvUi.SURFACE_2, TvUi.LINE_STRONG, 1, 2f));
        key.setPadding(dp(4), dp(2), dp(4), dp(2));
        row.addView(key);
        TextView label = mono(labelText.toUpperCase(new Locale("es")), 7.3f, TvUi.INK_3,
                TvUi.W_MEDIUM);
        label.setSingleLine(true);
        label.setLetterSpacing(0.06f);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        labelParams.leftMargin = dp(5);
        labelParams.rightMargin = dp(11);
        row.addView(label, labelParams);
    }

    private String currentTopContext() {
        switch (screen) {
            case SERVERS:
                return "Recepción / red local";
            case DETAIL:
                return LibraryUiState.detailContext(
                        selectedFolder != null ? selectedFolder.getId() : null,
                        selectedFolder != null ? selectedFolder.getName() : null);
            case OPTIONS:
                return "Opciones";
            default:
                if (rootPicker) return LibraryUiState.rootContext();
                if (folderLoadFailed && errorFolderName != null) {
                    return "Biblioteca / " + errorFolderName;
                }
                if (loadingLibrary && loadingFolderName != null) {
                    return "Biblioteca / " + loadingFolderName;
                }
                if (selectedFolder != null) {
                    return LibraryUiState.folderContext(selectedFolder.getId(),
                            selectedFolder.getName());
                }
                return LibraryUiState.rootContext();
        }
    }

    /** Arma las filas del menú: acciones existentes + Biblioteca + Salir de VibeDLNA Player. */
    private void renderMenu() {
        menuList.removeAllViews();
        menuRows.clear();
        menuActions.clear();
        menuContext.setText(currentTopContext());

        addMenuSection("Ahora");
        if (currentServer == null || screen == Screen.SERVERS) {
            addMenuItem(R.drawable.ic_menu_reload, "Buscar emisoras", "Red local", () -> {
                closeMenu();
                if (screen == Screen.OPTIONS) closeOptions();
                startDiscovery(false);
            });
        } else {
            addMenuItem(R.drawable.ic_menu_reload, "Volver a leer la carpeta", "Actualizar", () -> {
                closeMenu();
                if (screen == Screen.OPTIONS) closeOptions();
                reloadCurrentLibrary();
            });
        }

        addMenuSection("Ir a");
        addMenuItem(R.drawable.ic_folder_small, "Biblioteca", "Cartelera", () -> {
            closeMenu();
            if (screen != Screen.LIBRARY) openLibraryFromMenu();
        });
        addMenuItem(R.drawable.ic_menu_server, "Cambiar de servidor", "Emisoras", () -> {
            if (screen == Screen.OPTIONS && optionsScreen != null) {
                optionsTab = optionsScreen.selectedTab();
            }
            closeMenu();
            if (screen == Screen.OPTIONS) closeOptions();
            startDiscovery(false);
        });
        addMenuItem(R.drawable.ic_menu_options, "Opciones", "Sistema", () -> {
            closeMenu();
            showOptions();
        });

        addMenuSection("Sesión");
        addMenuItem(R.drawable.ic_menu_update, "Buscar actualizaciones", APP_VERSION, () -> {
            closeMenu();
            appUpdater.checkForUpdates(true);
        });
        addMenuItem(R.drawable.main_ic_power, "Salir de VibeDLNA Player", "Cerrar", () -> {
            closeMenu();
            showExitPanel();
        });
    }

    private void addMenuSection(String text) {
        TextView section = mono(text.toUpperCase(new Locale("es")), 8.3f, TvUi.INK_4,
                TvUi.W_SEMIBOLD);
        section.setLetterSpacing(0.12f);
        section.setPadding(dp(20), dp(8), dp(20), dp(3));
        menuList.addView(section, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private void addMenuItem(int iconRes, String text, String meta, Runnable action) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setFocusable(true);
        row.setFocusableInTouchMode(false);
        row.setClipChildren(false);
        row.setMinimumHeight(dp(36));
        row.setPadding(dp(10), 0, dp(10), 0);
        row.setBackground(TvUi.rowSelector(this, Color.TRANSPARENT, Color.TRANSPARENT,
                TvUi.SIGNAL, Color.TRANSPARENT, 4f));

        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setImageTintList(TvUi.stateColor(TvUi.INK_2, TvUi.SIGNAL_INK));
        icon.setDuplicateParentStateEnabled(true);
        row.addView(icon, new LinearLayout.LayoutParams(dp(15), dp(15)));

        TextView labelView = label(text, 14f, TvUi.INK_2, TvUi.W_BOLD, true);
        labelView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        labelParams.leftMargin = dp(11);
        row.addView(labelView, labelParams);

        TextView metaView = mono(meta == null ? "" : meta, 8.3f, TvUi.INK_4, TvUi.W_MEDIUM);
        metaView.setAllCaps(true);
        metaView.setLetterSpacing(0.08f);
        metaView.setSingleLine(true);
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        metaParams.leftMargin = dp(12);
        row.addView(metaView, metaParams);

        TvUi.autoFocusColors(row, TvUi.SIGNAL_INK, labelView, metaView);
        TvUi.clickable(row, action);
        row.setContentDescription(text + (meta == null || meta.isEmpty() ? "" : ", " + meta));
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.leftMargin = dp(8);
        rowParams.rightMargin = dp(8);
        rowParams.bottomMargin = dp(1);
        menuList.addView(row, rowParams);
        menuRows.add(row);
        menuActions.add(action);
    }

    private void openMenu() {
        if (menuOpen || exitOpen) return;
        navConsumedKey = KeyEvent.KEYCODE_UNKNOWN;
        menuReturnFocus = getCurrentFocus();
        renderMenu();
        menuOpen = true;
        menuFocus = 0;
        TvUi.hide(focusRing);
        stopServersSweep();
        screenMenu.setVisibility(View.VISIBLE);
        if (!menuRows.isEmpty()) {
            final View first = menuRows.get(0);
            first.post(first::requestFocus);
        }
    }

    /** Cierra el panel y devuelve el foco al elemento de origen (no siempre al rail). */
    private void closeMenu() {
        if (!menuOpen) return;
        menuOpen = false;
        screenMenu.setVisibility(View.GONE);
        View back = menuReturnFocus;
        menuReturnFocus = null;
        boolean restored = back != null && back.isAttachedToWindow() && back.isShown()
                && back.requestFocus();
        if (!restored) focusAfterOverlayClose();
        if (screen == Screen.SERVERS && serversMode == SERVERS_SEARCHING && searching) {
            startServersSweep();
        }
    }

    private void focusAfterOverlayClose() {
        if (screen == Screen.OPTIONS) {
            if (optionsScreen != null) {
                View first = optionsScreen.firstFocus();
                if (first != null) first.post(first::requestFocus);
            }
            return;
        }
        if (screen == Screen.SERVERS) {
            focusServersDefault();
        } else if (screen == Screen.DETAIL) {
            if (detailResume != null) detailResume.post(detailResume::requestFocus);
        } else if (screen == Screen.LIBRARY) {
            if (rootPicker) {
                focusRootTile(rootFocusId);
            } else if (!railFocusables.isEmpty()) {
                focusFolderRow(selectedFolder != null ? selectedFolder.getId() : null);
            } else if (libraryActionShown) {
                focusLibraryAction();
            } else if (!videos.isEmpty()) {
                focusGridPosition(0, 10);
            }
        }
    }

    private void moveMenuFocus(int delta) {
        if (menuRows.isEmpty()) return;
        menuFocus = Math.max(0, Math.min(menuRows.size() - 1, menuFocus + delta));
        menuRows.get(menuFocus).requestFocus();
    }

    /**
     * Con el panel abierto las teclas son suyas: el foco no sale hacia la pantalla de atrás.
     * Devuelve false para las que no son del menú (volumen, por ejemplo). Atrás llega aquí como
     * tecla y también por el gesto de volver ({@link #handleBackAction}), que cierra el menú igual.
     */
    @SuppressLint("GestureBackNavigation")
    private boolean handleMenuKey(KeyEvent event) {
        int keyCode = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && event.getRepeatCount() == 0;
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
                if (down) moveMenuFocus(-1);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) moveMenuFocus(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (first && menuFocus >= 0 && menuFocus < menuActions.size()) {
                    menuActions.get(menuFocus).run();
                }
                return true;
            case KeyEvent.KEYCODE_BACK:
                // Se cierra al soltar: si se cerrara al apretar, el Atrás que llega al soltar
                // (y el gesto de volver) subiría además un nivel de carpetas.
                if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) closeMenu();
                return true;
            case KeyEvent.KEYCODE_MENU:
            case KeyEvent.KEYCODE_SETTINGS:
                if (first) closeMenu();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return true;
            default:
                return false;
        }
    }

    /** «Biblioteca» del menú: sale de Opciones si hace falta y enfoca la biblioteca. */
    private void openLibraryFromMenu() {
        if (currentServer == null) {
            startDiscovery(false);
            return;
        }
        if (screen == Screen.OPTIONS) {
            closeOptions();
            // Si Opciones volvió a Biblioteca, ya dejó el foco (o relanzó la lectura) allí.
            if (screen == Screen.LIBRARY) return;
        }
        if (loadingLibrary) {
            enterServer(currentServer);
            return;
        }
        showScreen(Screen.LIBRARY);
        updateLibraryChrome();
        focusLibraryOnReturn();
    }

    // ---------------------------------------------------------------- aviso de salir

    /**
     * Aviso «¿Salir de VibeDLNA Player?» centrado: icono, título, descripción, dos botones y nota.
     * Foco inicial en «Seguir explorando» (decisión aprobada); ◀▶/▲▼ mueven y Atrás = seguir.
     */
    private void buildExit() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(TvUi.shape(this, TvUi.SURFACE, TvUi.LINE_STRONG, 1, 8f));
        panel.setPadding(dp(30), dp(28), dp(30), dp(24));
        FrameLayout.LayoutParams panelParams = new FrameLayout.LayoutParams(
                dp(EXIT_PANEL_WIDTH_DP), FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        screenExit = veiledScreen(panel, panelParams);

        FrameLayout iconFrame = new FrameLayout(this);
        iconFrame.setBackground(TvUi.shape(this, TvUi.SURFACE_2, TvUi.LINE_STRONG, 1, 4f));
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.main_ic_power);
        icon.setColorFilter(TvUi.INK_2);
        iconFrame.addView(icon, new FrameLayout.LayoutParams(dp(17), dp(17), Gravity.CENTER));
        panel.addView(iconFrame, new LinearLayout.LayoutParams(dp(36), dp(36)));

        TextView question = label(getString(R.string.exit_dialog_title), 26.7f, TvUi.INK,
                TvUi.W_EXTRABOLD, false);
        question.setLineSpacing(0, 1.0f);
        LinearLayout.LayoutParams questionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        questionParams.topMargin = dp(16);
        panel.addView(question, questionParams);

        TextView description = label(
                "El punto de avance se guarda antes de cerrar. En Android, la TV vuelve a la "
                        + "pantalla de inicio; VibeDLNA sigue emitiendo en el PC.",
                13.7f, TvUi.INK_2, TvUi.W_REGULAR, false);
        description.setLineSpacing(0, 1.35f);
        LinearLayout.LayoutParams descriptionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        descriptionParams.topMargin = dp(10);
        panel.addView(description, descriptionParams);

        exitList = new LinearLayout(this);
        exitList.setOrientation(LinearLayout.HORIZONTAL);
        exitList.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        exitList.setClipChildren(false);
        LinearLayout.LayoutParams listParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        listParams.topMargin = dp(20);
        panel.addView(exitList, listParams);
        addExitButton(getString(R.string.stay_watching), TvUi.BUTTON_SECONDARY,
                this::closeExitPanel);
        addExitButton(getString(R.string.exit), TvUi.BUTTON_DANGER, () -> {
            closeExitPanel();
            finishAndRemoveTask();
        });

        TextView foot = mono("ATRÁS equivale a «Seguir explorando».", 8.6f, TvUi.INK_3,
                TvUi.W_MEDIUM);
        foot.setSingleLine(true);
        LinearLayout.LayoutParams footParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        footParams.topMargin = dp(18);
        panel.addView(foot, footParams);
    }

    private void addExitButton(String text, int kind, Runnable action) {
        TextView button = buttonText(text, kind, 0, 35, 12.7f);
        button.setContentDescription(text);
        TvUi.clickable(button, action);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        if (!exitRows.isEmpty()) params.leftMargin = dp(9);
        exitList.addView(button, params);
        exitRows.add(button);
        exitActions.add(action);
    }

    private FrameLayout veiledScreen(View panel, FrameLayout.LayoutParams panelParams) {
        FrameLayout overlay = new FrameLayout(this);
        overlay.setLayoutParams(new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        overlay.setVisibility(View.GONE);
        overlay.setClickable(true);

        View veil = new View(this);
        veil.setBackgroundColor(PANEL_VEIL);
        overlay.addView(veil, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        overlay.addView(panel, panelParams);
        root.addView(overlay);
        return overlay;
    }

    /**
     * Abre el aviso de salir con el foco en «Seguir explorando» (decisión aprobada). Lo que no es
     * ▲ ▼ ◀ ▶ OK o Atrás no hace nada mientras está abierto; el volumen sigue yendo al sistema.
     */
    private void showExitPanel() {
        if (exitOpen) return;
        navConsumedKey = KeyEvent.KEYCODE_UNKNOWN;
        exitReturnFocus = getCurrentFocus();
        exitOpen = true;
        exitBackDown = false;
        exitFocus = 0;
        TvUi.hide(focusRing);
        stopServersSweep();
        screenExit.setVisibility(View.VISIBLE);
        if (!exitRows.isEmpty()) {
            final View first = exitRows.get(0);
            first.post(first::requestFocus);
        }
    }

    /** Cierra el aviso y devuelve el foco a la vista que lo abrió. */
    private void closeExitPanel() {
        if (!exitOpen) return;
        exitOpen = false;
        exitBackDown = false;
        screenExit.setVisibility(View.GONE);
        View back = exitReturnFocus;
        exitReturnFocus = null;
        boolean restored = back != null && back.isAttachedToWindow() && back.isShown()
                && back.requestFocus();
        if (!restored) focusAfterOverlayClose();
        if (screen == Screen.SERVERS && serversMode == SERVERS_SEARCHING && searching) {
            startServersSweep();
        }
    }

    /**
     * Con el aviso abierto las teclas son suyas: ◀ ▶ ▲ ▼ recorren los dos botones y Enter activa.
     * Devuelve false solo para el volumen. Atrás cierra al soltar, como el menú; la subida del
     * Atrás que lo abrió no cuenta, porque el aviso no vio la bajada.
     */
    @SuppressLint("GestureBackNavigation")
    private boolean handleExitKey(KeyEvent event) {
        int keyCode = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && event.getRepeatCount() == 0;
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (down) moveExitFocus(-1);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) moveExitFocus(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (first && exitFocus >= 0 && exitFocus < exitActions.size()) {
                    exitActions.get(exitFocus).run();
                }
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (down) {
                    exitBackDown = true;
                } else if (exitBackDown && !event.isCanceled()) {
                    closeExitPanel();
                }
                return true;
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_VOLUME_MUTE:
                return false;
            default:
                return true;
        }
    }

    private void moveExitFocus(int delta) {
        if (exitRows.isEmpty()) return;
        exitFocus = Math.max(0, Math.min(exitRows.size() - 1, exitFocus + delta));
        exitRows.get(exitFocus).requestFocus();
    }

    // ---------------------------------------------------------------- teclas, foco y atrás

    private View activeMenuView() {
        switch (screen) {
            case SERVERS:
                return serversTopBar == null ? null : serversTopBar.getMenuView();
            case LIBRARY:
                return libraryTopBar == null ? null : libraryTopBar.getMenuView();
            case DETAIL:
                return detailTopBar == null ? null : detailTopBar.getMenuView();
            default:
                return null;
        }
    }

    private static boolean isDpadKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_UP
                || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                || keyCode == KeyEvent.KEYCODE_DPAD_LEFT
                || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT;
    }

    private void focusFromMenu() {
        if (screen == Screen.SERVERS) {
            focusServersDefault();
        } else if (screen == Screen.DETAIL) {
            if (detailResume != null) detailResume.post(detailResume::requestFocus);
        } else if (screen == Screen.LIBRARY) {
            focusLibraryFromMenu();
        }
    }

    private void focusLibraryFromMenu() {
        if (rootPicker) {
            focusRootTile(rootFocusId);
            return;
        }
        View target = defaultRailRow();
        if (target != null) {
            target.post(target::requestFocus);
        } else if (libraryActionShown) {
            focusLibraryAction();
        } else if (!videos.isEmpty()) {
            focusGridPosition(0, 10);
        }
    }

    /**
     * Navegación D-pad de la casa. Se atiende antes que el foco por defecto para que Menú sea
     * alcanzable con ▲ desde la primera fila/rail/raíz y ▼ desde Menú vuelva al contenido; ◀ en la
     * primera columna real de la grilla (CardLayoutMath.isFirstColumn) va al rail; en vacío/error
     * ◀/▲ del botón van al rail (o a Menú si no hay rail) y ▶ vuelve al botón.
     */
    private boolean handleNavigationKey(KeyEvent event) {
        int key = event.getKeyCode();
        if (!isDpadKey(key)) return false;
        View focused = getCurrentFocus();
        if (focused == null) return false;

        if (focused == activeMenuView()) {
            if (key == KeyEvent.KEYCODE_DPAD_DOWN) focusFromMenu();
            return true;
        }

        switch (screen) {
            case SERVERS:
                return handleServersNavigation(key, focused);
            case LIBRARY:
                return handleLibraryNavigation(key, focused);
            case DETAIL:
                return handleDetailNavigation(key, focused);
            default:
                return false;
        }
    }

    private boolean handleServersNavigation(int key, View focused) {
        boolean onRetry = focused == serversRetryButton;
        int rowIndex = serversList == null ? -1 : serversList.indexOfChild(focused);
        boolean onRow = rowIndex >= 0;
        if (key == KeyEvent.KEYCODE_DPAD_UP) {
            if (onRetry || (onRow && rowIndex == 0)) {
                serversTopBar.getMenuView().requestFocus();
                return true;
            }
        } else if (key == KeyEvent.KEYCODE_DPAD_LEFT) {
            if (onRetry) {
                serversTopBar.getMenuView().requestFocus();
                return true;
            }
        } else if (key == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (onRetry || onRow) return true;
        } else if (key == KeyEvent.KEYCODE_DPAD_DOWN) {
            if (onRetry) return true;
        }
        return false;
    }

    private boolean handleDetailNavigation(int key, View focused) {
        if (key == KeyEvent.KEYCODE_DPAD_LEFT) {
            if (focused == detailResume) {
                detailTopBar.getMenuView().requestFocus();
                return true;
            }
        } else if (key == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (focused == detailBack) return true;
        }
        return false;
    }

    private boolean handleLibraryNavigation(int key, View focused) {
        if (rootPicker) {
            int index = rootTiles.indexOf(focused);
            if (index < 0) return false;
            if (key == KeyEvent.KEYCODE_DPAD_UP) {
                if (index < 2) {
                    libraryTopBar.getMenuView().requestFocus();
                    return true;
                }
                return false;
            }
            if (key == KeyEvent.KEYCODE_DPAD_LEFT) {
                return index % 2 == 0;
            }
            if (key == KeyEvent.KEYCODE_DPAD_RIGHT) {
                return index % 2 == 1 || index == rootTiles.size() - 1;
            }
            return false;
        }

        boolean onAction = focused == libraryAction;
        if (onAction) {
            if (key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_UP) {
                View target = defaultRailRow();
                if (target != null) target.requestFocus();
                else libraryTopBar.getMenuView().requestFocus();
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_RIGHT) return true;
            return false;
        }

        boolean onRail = railFocusables.contains(focused);
        if (onRail) {
            if (key == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (libraryActionShown) {
                    libraryAction.requestFocus();
                } else if (!videos.isEmpty()) {
                    focusGridPosition(0, 10);
                }
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_UP && railFocusables.indexOf(focused) == 0) {
                libraryTopBar.getMenuView().requestFocus();
                return true;
            }
            return false;
        }

        if (grid != null) {
            RecyclerView.ViewHolder holder = grid.findContainingViewHolder(focused);
            if (holder != null) {
                int position = holder.getBindingAdapterPosition();
                if (key == KeyEvent.KEYCODE_DPAD_LEFT
                        && CardLayoutMath.isFirstColumn(position)) {
                    View target = defaultRailRow();
                    if (target != null) target.requestFocus();
                    else libraryTopBar.getMenuView().requestFocus();
                    return true;
                }
                if (key == KeyEvent.KEYCODE_DPAD_UP && position >= 0
                        && position < CardLayoutMath.GRID_COLUMNS) {
                    libraryTopBar.getMenuView().requestFocus();
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    @SuppressLint("GestureBackNavigation")
    public boolean dispatchKeyEvent(KeyEvent event) {
        int keyCode = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            backKeyDown = down;
        }
        if (exitOpen && handleExitKey(event)) return true;
        if (menuOpen && handleMenuKey(event)) return true;

        // La pulsación de navegación ya atendida consume también sus repeticiones y su «soltar».
        if (navConsumedKey != KeyEvent.KEYCODE_UNKNOWN) {
            if (keyCode == navConsumedKey) {
                if (!down) navConsumedKey = KeyEvent.KEYCODE_UNKNOWN;
                return true;
            }
            if (down) navConsumedKey = KeyEvent.KEYCODE_UNKNOWN;
        }
        if (down && event.getRepeatCount() == 0 && handleNavigationKey(event)) {
            navConsumedKey = keyCode;
            return true;
        }
        // Atrás se atiende al bajar la tecla; al soltarla se consume también, o el sistema la
        // convierte en OnBackInvoked y la acción se repetía (el panel de salida se abría y cerraba).
        if (keyCode == KeyEvent.KEYCODE_BACK && !down) {
            return true;
        }
        if ((keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_SETTINGS) && !down) {
            // El «soltar» de Menú no debe llegar a la vista enfocada tras cerrar el panel.
            return true;
        }
        if (down && event.getRepeatCount() == 0) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                handleBackAction();
                return true;
            }
            // La tecla Menú abre el panel D-pad en cualquier pantalla, también en Opciones.
            if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_SETTINGS) {
                openMenu();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private void registerBackCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    this::onBackInvoked
            );
        }
    }

    /**
     * Desde Android 13 la tecla Atrás, al soltarse, llega aquí y no a {@link #dispatchKeyEvent}.
     * Si la bajada ya pasó por dispatchKeyEvent, esto es solo el «soltar»: lo reciben el aviso de
     * salida y el menú (que cierran al soltar) y nada más; antes la acción se repetía y el aviso
     * se abría y cerraba en el mismo toque. Sin bajada previa es el gesto de volver.
     */
    private void onBackInvoked() {
        if (!backKeyDown) {
            handleBackAction();
            return;
        }
        backKeyDown = false;
        KeyEvent up = new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK);
        if (exitOpen) handleExitKey(up);
        else if (menuOpen) handleMenuKey(up);
    }

    private void handleBackAction() {
        // Con el menú abierto, Atrás solo lo cierra (llega también por el gesto de volver).
        if (menuOpen) {
            closeMenu();
            return;
        }
        // Lo mismo con el aviso de salir: Atrás equivale a «Seguir explorando».
        if (exitOpen) {
            closeExitPanel();
            return;
        }
        if (clearDialog != null && clearDialog.isShowing()) return;
        switch (screen) {
            case OPTIONS:
                closeOptions();
                break;
            case DETAIL:
                backToLibraryFromDetail();
                break;
            case SERVERS:
                if (currentServer != null && !library.getServerUdn().isBlank()) {
                    if (loadingLibrary) {
                        // La lectura de la raíz quedó atrás al entrar en Recepción: se retoma.
                        enterServer(currentServer);
                    } else {
                        showScreen(Screen.LIBRARY);
                        updateLibraryChrome();
                        focusLibraryOnReturn();
                    }
                } else {
                    showExitPanel();
                }
                break;
            default:
                // Biblioteca: Atrás sube un nivel; en el selector de raíz (o sin raíces) sale.
                goUpLibrary();
                break;
        }
    }

    private void showScreen(Screen next) {
        screen = next;
        if (next != Screen.SERVERS) mainHandler.removeCallbacks(retrySearch);
        screenServers.setVisibility(next == Screen.SERVERS ? View.VISIBLE : View.GONE);
        screenLibrary.setVisibility(next == Screen.LIBRARY ? View.VISIBLE : View.GONE);
        screenDetail.setVisibility(next == Screen.DETAIL ? View.VISIBLE : View.GONE);
        screenOptions.setVisibility(next == Screen.OPTIONS ? View.VISIBLE : View.GONE);
        // La línea y el marco de la tarjeta no sobreviven a un cambio de pantalla.
        TvUi.hide(focusRing);

        boolean ambient = next == Screen.LIBRARY || next == Screen.DETAIL;
        int backdropVisibility = ambient ? View.VISIBLE : View.INVISIBLE;
        backdropA.setVisibility(backdropVisibility);
        backdropB.setVisibility(backdropVisibility);
        // La Biblioteca lleva el velo de la sala sobre el fondo ambiente; el Detalle, los suyos.
        int libraryOverlay = next == Screen.LIBRARY ? View.VISIBLE : View.GONE;
        rootVeil.setVisibility(libraryOverlay);
        rootLeftScrim.setVisibility(libraryOverlay);
        rootBottomScrim.setVisibility(libraryOverlay);

        if (next == Screen.SERVERS) {
            if (serversMode == SERVERS_SEARCHING) startServersSweep();
            if (!searching && (serversMode == SERVERS_RESULTS || serversMode == SERVERS_EMPTY)) {
                // Al volver a Recepción (p. ej. desde Opciones) se reanuda el refresco periódico.
                mainHandler.removeCallbacks(retrySearch);
                mainHandler.postDelayed(retrySearch, SEARCH_RETRY_MS);
            }
        } else {
            stopServersSweep();
        }
    }

    // ---------------------------------------------------------------- descubrimiento

    private void discoverServers(boolean automatic) {
        startDiscovery(automatic, true);
    }

    private void startDiscovery(boolean automatic) {
        startDiscovery(automatic, true);
    }

    /**
     * Busca servidores. Con {@code automatic}, entra directo al último si es el único en línea y
     * la preferencia lo pide. {@code showSearching} pinta el estado «Buscando señal.»; el refresco
     * periódico de la lista lo deja en segundo plano y solo cambia el chip de la cabecera.
     */
    private void startDiscovery(boolean automatic, boolean showSearching) {
        int generation = ++discoveryGeneration;
        searching = true;
        mainHandler.removeCallbacks(retrySearch);
        if (returningToLibrary) {
            // Se espera al servidor sin mostrar la lista: la biblioteca dice que está volviendo.
            showScreen(Screen.LIBRARY);
            showRootLoading("Volviendo a la carpeta…");
            updateLibraryChrome();
        } else {
            showScreen(Screen.SERVERS);
            if (showSearching || serversMode == SERVERS_NONE || serversMode == SERVERS_SEARCHING) {
                renderSearchingServers();
            } else {
                // Refresco silencioso: se conserva la lista/estado y solo cambia el chip a buscar.
                updateTopBars();
            }
        }
        updateTopBars();
        String url = debugUrl;
        boolean registerUrl = url != null && !debugRegistered;
        dlnaExecutor.submit(() -> {
            if (registerUrl) {
                try {
                    discovery.registerDebugServer(url);
                    debugRegistered = true;
                    Log.i(TAG, "Servidor de depuración registrado: " + url);
                } catch (Exception failure) {
                    Log.w(TAG, "No se pudo registrar el servidor de depuración " + url, failure);
                }
            }
            List<DlnaServer> found = discovery.discover(5_000L);
            Log.i(TAG, "Búsqueda: " + found.size() + " servidor(es) en línea");
            for (DlnaServer server : found) {
                server.setSummary(contentRepository.rootSummary(server));
            }
            mainHandler.post(() -> {
                if (generation != discoveryGeneration || isFinishing()) return;
                searching = false;
                online.clear();
                online.addAll(found);
                long now = System.currentTimeMillis();
                for (DlnaServer server : online) settings.markSeen(server.getUdn(), now);
                DlnaServer saved = findOnline(library.getServerUdn());
                if (returningToLibrary) {
                    returningToLibrary = false;
                    if (saved != null) {
                        enterServer(saved);
                        return;
                    }
                    // El servidor ya no está: se muestra la lista, como al abrir la app.
                    showScreen(Screen.SERVERS);
                }
                if (automatic && online.size() == 1 && saved != null
                        && settings.openAtLastServer()) {
                    enterServer(saved);
                    return;
                }
                // Se pinta siempre el resultado real (también si el usuario está en Opciones o
                // Biblioteca) para que al volver a Recepción no quede un «Buscando…» fosilizado.
                renderServers(online, false);
                if (screen == Screen.SERVERS) {
                    // Sin salida: mientras la pantalla siga abierta se vuelve a buscar.
                    mainHandler.removeCallbacks(retrySearch);
                    mainHandler.postDelayed(retrySearch, SEARCH_RETRY_MS);
                }
            });
        });
    }

    /** Vuelve a buscar servidores cada cierto tiempo mientras la pantalla de Servidores esté abierta. */
    private final Runnable retrySearch = () -> {
        if (screen == Screen.SERVERS && !searching) startDiscovery(false, false);
    };

    private DlnaServer findOnline(String udn) {
        if (udn == null || udn.isBlank()) return null;
        for (DlnaServer server : online) {
            if (udn.equals(server.getUdn())) return server;
        }
        return null;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (!isDebuggable()) return;
        String url = intent.getStringExtra(EXTRA_DEBUG_SERVER_URL);
        if (url == null) return;
        if (!url.equals(debugUrl)) {
            debugUrl = url;
            debugRegistered = false;
        }
        startDiscovery(false);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_PLAYER) {
            handlePlayerResult(resultCode, data);
            return;
        }
        if (appUpdater != null) appUpdater.onActivityResult(requestCode);
    }

    @Override
    protected void onResume() {
        super.onResume();
        thumbnailRepository.resume();
        resumeStore = new PlaybackResumeStore(this, settings.resumeRetentionMs());
        adapter.setResume(resumeStore);
        // Recargar la grilla quita el foco de sus tarjetas: el marco se esconde y, si hay una
        // tarjeta pendiente (al volver del reproductor), el foco vuelve a ella.
        TvUi.hide(focusRing);
        adapter.refresh();
        // Si la carpeta todavía no cargó (biblioteca recreada), la tarjeta pendiente se enfoca
        // cuando llegue la carpeta (selectFolder), así que no se descarta aquí.
        String key = pendingFocusKey;
        if (key != null && screen == Screen.LIBRARY && indexOfVideo(key) >= 0) {
            pendingFocusKey = null;
            focusGridEntry(key);
        }
        if (getCurrentFocus() == null && screen == Screen.DETAIL && detailResume != null) {
            // Al volver del reproductor al Detalle, el foco regresa a la acción primaria.
            detailResume.post(detailResume::requestFocus);
        }
        if (appUpdater != null) appUpdater.onHostResume();
        if (screen == Screen.SERVERS && serversMode == SERVERS_SEARCHING) startServersSweep();
        enterImmersiveMode();
    }

    @Override
    protected void onPause() {
        thumbnailRepository.pause();
        if (appUpdater != null) appUpdater.onHostPause();
        stopServersSweep();
        super.onPause();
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

    private boolean isDebuggable() {
        return (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }

    @Override
    protected void onDestroy() {
        discoveryGeneration++;
        browseGeneration++;
        mainHandler.removeCallbacksAndMessages(null);
        stopServersSweep();
        if (clearDialog != null) clearDialog.dismiss();
        if (appUpdater != null) appUpdater.destroy();
        thumbnailRepository.destroy();
        discovery.close();
        dlnaExecutor.shutdownNow();
        updateExecutor.shutdownNow();
        thumbnailCacheExecutor.shutdownNow();
        super.onDestroy();
    }
}

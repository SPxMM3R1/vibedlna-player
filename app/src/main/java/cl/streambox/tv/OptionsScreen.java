package cl.streambox.tv;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pantalla Opciones de «Sala de proyección»: cabecera, pestañas con punto de señal, tarjeta de
 * filas (acción, interruptor o información), panel lateral por pestaña y nota de guardado.
 *
 * <p>Toda la lógica de ajustes es la de siempre ({@link PlayerSettings} + {@link Host}); las filas
 * se describen en {@link OptionsModel}. El foco D-pad está resuelto aquí: ◀▶ cambia de pestaña
 * desde pestañas y filas, ▲ desde la primera fila va a la pestaña, ▲ desde la pestaña va a Menú y
 * ▼ desde Menú vuelve a la pestaña activa.</p>
 */
final class OptionsScreen {
    interface Host {
        void onLibraryOptionsChanged();

        void onRetentionChanged();

        void onClearThumbnails();

        void onOpenServersRequested();

        void onCheckUpdatesRequested();
    }

    static final String[] TABS = OptionsModel.TABS;

    // Medidas base 1280×720 (prototipo 1920×1080 × 2/3), pasadas siempre por TvUi.dp/text.
    private static final float BODY_PAD_X_DP = 37.3f;
    private static final float BODY_PAD_TOP_DP = 16f;
    private static final float BODY_PAD_BOTTOM_DP = 8f;
    private static final float TAB_BAND_DP = 36f;
    private static final float TAB_HEIGHT_DP = 26.7f;
    private static final float TAB_PAD_DP = 6.7f;
    private static final float TAB_GAP_DP = 5.3f;
    private static final float CONTENT_GAP_DP = 14.7f;
    private static final float ASIDE_WIDTH_DP = 286.7f;
    private static final float ROW_MIN_HEIGHT_DP = 85.3f;
    private static final float ROW_PAD_X_DP = 17.3f;
    private static final float ROW_PAD_Y_DP = 14.7f;
    private static final float ICON_FRAME_DP = 30.7f;
    private static final float ICON_DP = 16f;
    private static final float COLUMN_GAP_DP = 13.3f;

    private static final int COLOR_ON_SIGNAL_SECONDARY = 0xE0180C07;
    private static final int COLOR_ICON_FRAME_REST_FILL = 0x660D0F0E;
    private static final int COLOR_ICON_FRAME_REST_STROKE = 0x1FEDEEE7;
    private static final int COLOR_ICON_FRAME_FOCUS_FILL = 0x14180C07;
    private static final int COLOR_ICON_FRAME_FOCUS_STROKE = 0x3D180C07;
    private static final int COLOR_SIGNAL_SOFT = 0x33FF5C35;

    private final Activity activity;
    private final PlayerSettings settings;
    private final Host host;
    private final String version;
    private final String serverName;
    private final FrameLayout root;
    private final TvChrome.TopBar topBar;

    private final List<LinearLayout> tabViews = new ArrayList<>();
    private final List<TextView> tabLabels = new ArrayList<>();
    private final List<View> tabDots = new ArrayList<>();
    private final List<OptionsModel.Row> currentRows = new ArrayList<>();
    private final List<View> rowViews = new ArrayList<>();

    private LinearLayout tabRow;
    private LinearLayout rows;
    private LinearLayout aside;
    private LinearLayout hintBar;

    private int tab;
    private long thumbnailCount;
    private long thumbnailBytes;
    private int libraryVisible = -1;
    private int libraryHidden = -1;
    private String serverAddress = "";

    OptionsScreen(Activity activity, PlayerSettings settings, Host host, String version,
                  String serverName, Runnable onMenu) {
        this.activity = activity;
        this.settings = settings;
        this.host = host;
        this.version = version == null ? "" : version;
        this.serverName = serverName == null ? "" : serverName;
        this.root = new FrameLayout(activity);
        // Con una emisora real el enlace va en verde; si MainActivity pasa el marcador
        // «Sin emisora» (no hay servidor), la cabecera no finge un enlace activo.
        boolean live = OptionsModel.hasServer(this.serverName);
        this.topBar = TvChrome.topBar(activity, "Sistema / Opciones",
                live ? TvChrome.LINK_LIVE : TvChrome.LINK_EMPTY,
                this.serverName, 1, onMenu);
        buildUi();
    }

    /** Vista a pantalla completa: TopBar + cuerpo + HintBar. */
    View getView() {
        return root;
    }

    /** Selecciona la pestaña, reconstruye y deja el foco en la primera fila (o en la pestaña). */
    void show(int index) {
        tab = OptionsModel.clampTab(index);
        updateTabs();
        rebuildRows();
        rebuildAside();
        View target = firstFocus();
        if (target == null) return;
        if (!target.requestFocus()) {
            root.post(() -> {
                if (!root.isShown()) return;
                View current = firstFocus();
                if (current != null) current.requestFocus();
            });
        }
    }

    /** Primera fila enfocable de la pestaña actual, o la pestaña activa si no hubiera filas. */
    View firstFocus() {
        int index = OptionsModel.firstFocusableRow(currentRows);
        if (index >= 0 && index < rowViews.size()) return rowViews.get(index);
        return activeTabView();
    }

    void setThumbnailStats(long count, long bytes) {
        thumbnailCount = Math.max(0L, count);
        thumbnailBytes = Math.max(0L, bytes);
        if (tab == 0) rebuildRowsPreservingFocus();
    }

    int selectedTab() {
        return tab;
    }

    /** Compatibilidad con la API anterior; MainActivity ya no lo necesita. */
    View firstTab() {
        return tabViews.isEmpty() ? null : tabViews.get(0);
    }

    /**
     * Recuento real de la carpeta abierta (visible y oculto por códec). Opcional: si no se llama,
     * el panel lateral muestra «—» y lo explica en vez de inventar cifras.
     */
    void setLibraryStats(int visible, int hidden) {
        if (visible < 0 || hidden < 0) {
            libraryVisible = -1;
            libraryHidden = -1;
        } else {
            libraryVisible = visible;
            libraryHidden = hidden;
        }
        if (tab == 0) rebuildRowsPreservingFocus();
    }

    /** Dirección anunciada del servidor activo (host:puerto). Opcional; si falta, no se inventa. */
    void setServerAddress(String address) {
        serverAddress = address == null ? "" : address.trim();
        rebuildHintBar();
        if (tab == 2) rebuildAside();
    }

    // ------------------------------------------------------------------ construcción

    private void buildUi() {
        root.setBackgroundColor(TvUi.ROOM);
        root.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.setClipChildren(false);

        root.addView(topBar.getView(), new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dp(TvChrome.TOPBAR_HEIGHT_DP),
                Gravity.TOP));

        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(BODY_PAD_X_DP), dp(BODY_PAD_TOP_DP),
                dp(BODY_PAD_X_DP), dp(BODY_PAD_BOTTOM_DP));
        FrameLayout.LayoutParams bodyParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT);
        bodyParams.topMargin = dp(TvChrome.TOPBAR_HEIGHT_DP);
        bodyParams.bottomMargin = dp(TvChrome.HINTBAR_HEIGHT_DP);
        root.addView(body, bodyParams);

        // Cabecera de página.
        TextView title = TvUi.sans(activity, s(R.string.options_title), 52f,
                TvUi.INK, TvUi.W_EXTRABOLD);
        title.setLetterSpacing(-0.036f);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        body.addView(title, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView subtitle = TvUi.sans(activity, s(R.string.options_subtitle), 15f,
                TvUi.INK_2, TvUi.W_REGULAR);
        subtitle.setLineSpacing(0f, 1.25f);
        LinearLayout.LayoutParams subtitleParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        subtitleParams.topMargin = dp(8.7f);
        body.addView(subtitle, subtitleParams);

        // Bloque central: pestañas + contenido, centrado en la altura útil.
        FrameLayout centerHost = new FrameLayout(activity);
        LinearLayout.LayoutParams centerHostParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        body.addView(centerHost, centerHostParams);

        LinearLayout centerBlock = new LinearLayout(activity);
        centerBlock.setOrientation(LinearLayout.VERTICAL);
        centerHost.addView(centerBlock, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL));

        LinearLayout tabBand = new LinearLayout(activity);
        tabBand.setOrientation(LinearLayout.VERTICAL);
        tabRow = new LinearLayout(activity);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setGravity(Gravity.CENTER_VERTICAL);
        tabRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        tabBand.addView(tabRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(TAB_BAND_DP - 1f)));
        View tabHairline = new View(activity);
        tabHairline.setBackgroundColor(TvUi.LINE);
        tabBand.addView(tabHairline, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1f)));
        centerBlock.addView(tabBand, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(TAB_BAND_DP)));

        LinearLayout contentRow = new LinearLayout(activity);
        contentRow.setOrientation(LinearLayout.HORIZONTAL);
        contentRow.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams contentParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        contentParams.topMargin = dp(12f);
        centerBlock.addView(contentRow, contentParams);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(TvUi.shape(activity, TvUi.SURFACE, TvUi.LINE, 1, 8f));
        card.setClipToOutline(true);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        cardParams.rightMargin = dp(CONTENT_GAP_DP);
        contentRow.addView(card, cardParams);

        rows = new LinearLayout(activity);
        rows.setOrientation(LinearLayout.VERTICAL);
        card.addView(rows, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        aside = new LinearLayout(activity);
        aside.setOrientation(LinearLayout.VERTICAL);
        aside.setBackground(TvUi.shape(activity, TvUi.SURFACE, TvUi.LINE, 1, 8f));
        aside.setPadding(dp(18f), dp(15.3f), dp(18f), dp(16f));
        contentRow.addView(aside, new LinearLayout.LayoutParams(
                dp(ASIDE_WIDTH_DP), LinearLayout.LayoutParams.WRAP_CONTENT));

        // Pie: los cambios se guardan solos.
        LinearLayout foot = new LinearLayout(activity);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(0, dp(10.7f), 0, 0);
        View footDot = new View(activity);
        footDot.setBackground(TvUi.shape(activity, TvUi.SIGNAL, Color.TRANSPARENT, 0, 50f));
        foot.addView(footDot, new LinearLayout.LayoutParams(dp(4f), dp(4f)));
        TextView footText = TvUi.mono(activity,
                s(R.string.options_footnote).toUpperCase(new Locale("es")),
                9.3f, TvUi.INK_4, TvUi.W_MEDIUM);
        footText.setLetterSpacing(0.08f);
        footText.setSingleLine(true);
        LinearLayout.LayoutParams footTextParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        footTextParams.leftMargin = dp(5.3f);
        foot.addView(footText, footTextParams);
        body.addView(foot, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        rebuildHintBar();

        topBar.setMenuKeyListener((view, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) activeTabView().requestFocus();
                return true;
            }
            return false;
        });

        buildTabs();
        updateTabs();
        rebuildRows();
        rebuildAside();
    }

    private void rebuildHintBar() {
        if (hintBar != null) root.removeView(hintBar);
        String[][] legends = {
                {"▲ ▼", s(R.string.options_hint_move)},
                {"◀ ▶", s(R.string.options_hint_tabs)},
                {"OK", s(R.string.options_hint_ok)},
                {"ATRÁS", s(R.string.options_hint_back)}
        };
        hintBar = TvChrome.hintBar(activity, legends, hintNote());
        root.addView(hintBar, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dp(TvChrome.HINTBAR_HEIGHT_DP),
                Gravity.BOTTOM));
    }

    private String hintNote() {
        String name = OptionsModel.serverDisplayName(serverName);
        String address = serverAddress == null ? "" : serverAddress.trim();
        return address.isEmpty() ? name + " · DLNA local" : name + " · " + address;
    }

    // ------------------------------------------------------------------ pestañas

    private void buildTabs() {
        for (int i = 0; i < TABS.length; i++) {
            final int index = i;
            LinearLayout tabView = new LinearLayout(activity);
            tabView.setOrientation(LinearLayout.HORIZONTAL);
            tabView.setGravity(Gravity.CENTER_VERTICAL);
            tabView.setFocusable(true);
            tabView.setFocusableInTouchMode(false);
            tabView.setClickable(true);
            tabView.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            tabView.setBackground(tabSelector());
            tabView.setPadding(dp(TAB_PAD_DP), 0, dp(TAB_PAD_DP), 0);

            FrameLayout dotWrap = new FrameLayout(activity);
            dotWrap.setBackground(TvUi.shape(activity, COLOR_SIGNAL_SOFT,
                    Color.TRANSPARENT, 0, 50f));
            View dot = new View(activity);
            dot.setBackground(TvUi.shape(activity, TvUi.SIGNAL, Color.TRANSPARENT, 0, 50f));
            dotWrap.addView(dot, new FrameLayout.LayoutParams(dp(4f), dp(4f), Gravity.CENTER));
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(
                    dp(9.3f), dp(9.3f));
            dotParams.rightMargin = dp(TAB_GAP_DP);
            tabView.addView(dotWrap, dotParams);

            TextView label = TvUi.sans(activity, TABS[i].toUpperCase(new Locale("es")),
                    13.67f, TvUi.INK_3, TvUi.W_BOLD);
            label.setLetterSpacing(0.05f);
            label.setSingleLine(true);
            tabView.addView(label, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));

            LinearLayout.LayoutParams tabParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, dp(TAB_HEIGHT_DP));
            tabParams.rightMargin = dp(TAB_GAP_DP);
            tabRow.addView(tabView, tabParams);

            tabView.setOnClickListener(view -> selectTab(index, true));
            tabView.setOnKeyListener((view, keyCode, event) ->
                    handleTabKey(index, keyCode, event));
            tabView.setOnFocusChangeListener((view, hasFocus) -> styleTab(index));

            tabViews.add(tabView);
            tabLabels.add(label);
            tabDots.add(dotWrap);
        }
    }

    private StateListDrawable tabSelector() {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused},
                TvUi.shape(activity, TvUi.SURFACE_2, TvUi.INK, 2, 3f));
        states.addState(new int[]{},
                TvUi.shape(activity, Color.TRANSPARENT, Color.TRANSPARENT, 0, 3f));
        return states;
    }

    private void updateTabs() {
        for (int i = 0; i < tabViews.size(); i++) styleTab(i);
    }

    private void styleTab(int index) {
        if (index < 0 || index >= tabViews.size()) return;
        boolean selected = index == tab;
        boolean focused = tabViews.get(index).hasFocus();
        TextView label = tabLabels.get(index);
        label.setTextColor(selected || focused ? TvUi.INK : TvUi.INK_3);
        label.setTypeface(TvUi.sans(activity, selected ? TvUi.W_EXTRABOLD : TvUi.W_BOLD));
        tabDots.get(index).setVisibility(selected ? View.VISIBLE : View.GONE);
        tabViews.get(index).setSelected(selected);
        tabViews.get(index).setContentDescription(
                TABS[index] + (selected ? ", seleccionada" : ""));
    }

    private LinearLayout activeTabView() {
        return tabViews.get(OptionsModel.clampTab(tab));
    }

    private void selectTab(int index, boolean focusTab) {
        tab = OptionsModel.clampTab(index);
        updateTabs();
        rebuildRows();
        rebuildAside();
        if (focusTab) activeTabView().requestFocus();
    }

    private boolean handleTabKey(int index, int keyCode, KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (down) selectTab(OptionsModel.nextTab(index, -1), true);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) selectTab(OptionsModel.nextTab(index, 1), true);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) {
                    if (tab != index) selectTab(index, false);
                    View first = firstFocus();
                    if (first != null && first != activeTabView()) first.requestFocus();
                    else activeTabView().requestFocus();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (down) topBar.getMenuView().requestFocus();
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (down && event.getRepeatCount() == 0) selectTab(index, true);
                return true;
            default:
                return false;
        }
    }

    // ------------------------------------------------------------------ filas

    private void rebuildRows() {
        rows.removeAllViews();
        rowViews.clear();
        currentRows.clear();
        currentRows.addAll(OptionsModel.rows(tab, settings.sortOrder(),
                settings.showUnplayable(), settings.resumeRetention(),
                settings.openAtLastServer(), thumbnailCount, thumbnailBytes,
                version, serverName));
        for (int i = 0; i < currentRows.size(); i++) {
            if (i > 0) {
                View divider = new View(activity);
                divider.setBackgroundColor(TvUi.LINE);
                rows.addView(divider, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(1f)));
            }
            View rowView = buildRow(currentRows.get(i), i);
            rowViews.add(rowView);
            rows.addView(rowView, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
    }

    /**
     * Reconstruye filas y panel lateral sin quitar el foco de donde estaba: si estaba en una fila,
     * vuelve a la misma; si estaba en una pestaña, a la pestaña activa; si el foco está en Menú,
     * en un diálogo o en otra pantalla, no se toca.
     */
    private void rebuildRowsPreservingFocus() {
        View focused = rows.findFocus();
        int logical = focused == null ? -1 : rowViews.indexOf(focused);
        boolean tabHadFocus = false;
        for (View tabView : tabViews) {
            if (tabView.hasFocus()) {
                tabHadFocus = true;
                break;
            }
        }
        rebuildRows();
        rebuildAside();
        if (!root.isShown()) return;
        if (logical >= 0 && logical < rowViews.size()) {
            rowViews.get(logical).requestFocus();
        } else if (tabHadFocus) {
            activeTabView().requestFocus();
        }
    }

    private View buildRow(OptionsModel.Row row, int logicalIndex) {
        boolean info = row.kind == OptionsModel.Kind.INFO;
        boolean switching = row.kind == OptionsModel.Kind.SWITCH;

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setMinimumHeight(dp(ROW_MIN_HEIGHT_DP));
        box.setPadding(dp(ROW_PAD_X_DP), dp(ROW_PAD_Y_DP),
                dp(ROW_PAD_X_DP), dp(ROW_PAD_Y_DP));
        box.setClipChildren(false);
        box.setFocusable(!info);
        box.setFocusableInTouchMode(false);
        box.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);

        RowParts parts = new RowParts();
        parts.info = info;

        FrameLayout iconFrame = new FrameLayout(activity);
        parts.iconFrame = iconFrame;
        ImageView icon = new ImageView(activity);
        parts.icon = icon;
        icon.setImageResource(iconFor(row.icon));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        iconFrame.addView(icon, new FrameLayout.LayoutParams(
                dp(ICON_DP), dp(ICON_DP), Gravity.CENTER));
        box.addView(iconFrame, new LinearLayout.LayoutParams(
                dp(ICON_FRAME_DP), dp(ICON_FRAME_DP)));

        LinearLayout copy = new LinearLayout(activity);
        copy.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        copyParams.leftMargin = dp(COLUMN_GAP_DP);
        copyParams.rightMargin = dp(COLUMN_GAP_DP);
        box.addView(copy, copyParams);

        TextView title = TvUi.sans(activity, row.label, 18.67f,
                info ? TvUi.INK_2 : TvUi.INK, info ? TvUi.W_SEMIBOLD : TvUi.W_BOLD);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLetterSpacing(-0.016f);
        parts.title = title;
        copy.addView(title, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView hint = TvUi.sans(activity, row.hint, 12.67f,
                info ? TvUi.INK_4 : TvUi.INK_3, TvUi.W_REGULAR);
        hint.setLineSpacing(0f, 1.2f);
        parts.hint = hint;
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        hintParams.topMargin = dp(3.3f);
        copy.addView(hint, hintParams);

        if (switching) {
            boolean checked = settings.showUnplayable();
            parts.switchChecked = checked;
            FrameLayout track = new FrameLayout(activity);
            View thumb = new View(activity);
            FrameLayout.LayoutParams thumbParams = new FrameLayout.LayoutParams(
                    dp(17.3f), dp(17.3f), Gravity.CENTER_VERTICAL | Gravity.START);
            thumbParams.leftMargin = dp(2f);
            track.addView(thumb, thumbParams);
            parts.switchTrack = track;
            parts.switchThumb = thumb;
            box.addView(track, new LinearLayout.LayoutParams(
                    dp(42.7f), dp(22.7f)));
            box.setContentDescription(row.label + ": "
                    + (checked ? "activado" : "desactivado") + ". " + row.hint);
        } else if (!row.value.isEmpty() || row.chevron) {
            LinearLayout trailing = new LinearLayout(activity);
            trailing.setOrientation(LinearLayout.HORIZONTAL);
            trailing.setGravity(Gravity.CENTER_VERTICAL);
            if (!row.value.isEmpty()) {
                TextView value = TvUi.mono(activity, row.value, 12.33f,
                        info ? TvUi.INK_3 : TvUi.INK_2,
                        info ? TvUi.W_MEDIUM : TvUi.W_SEMIBOLD);
                value.setLetterSpacing(0.015f);
                value.setSingleLine(true);
                value.setEllipsize(TextUtils.TruncateAt.END);
                value.setGravity(Gravity.END);
                value.setMaxWidth(dp(230f));
                parts.value = value;
                trailing.addView(value, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT));
            }
            if (row.chevron) {
                ImageView chevron = new ImageView(activity);
                chevron.setImageResource(R.drawable.option_ic_chevron_down);
                chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                parts.chevron = chevron;
                LinearLayout.LayoutParams chevronParams = new LinearLayout.LayoutParams(
                        dp(14.7f), dp(14.7f));
                if (parts.value != null) chevronParams.leftMargin = dp(7.3f);
                trailing.addView(chevron, chevronParams);
            }
            box.addView(trailing, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        if (row.focusable()) {
            if (!switching) {
                StringBuilder description = new StringBuilder(row.label);
                if (!row.value.isEmpty()) description.append(", ").append(row.value);
                description.append(". ").append(row.hint);
                box.setContentDescription(description);
            }
            box.setBackground(TvUi.rowSelector(activity, Color.TRANSPARENT,
                    Color.TRANSPARENT, TvUi.SIGNAL, Color.TRANSPARENT, 0f));
            box.setOnClickListener(view -> {
                view.requestFocus();
                activateRow(logicalIndex);
            });
            box.setOnKeyListener((view, keyCode, event) ->
                    handleRowKey(view, keyCode, event));
            box.setOnFocusChangeListener((view, hasFocus) ->
                    applyRowStyle(parts, hasFocus));
        } else {
            box.setFocusable(false);
            box.setClickable(false);
        }
        applyRowStyle(parts, false);
        return box;
    }

    private void applyRowStyle(RowParts parts, boolean focused) {
        int titleRest = parts.info ? TvUi.INK_2 : TvUi.INK;
        int hintRest = parts.info ? TvUi.INK_4 : TvUi.INK_3;
        parts.title.setTextColor(focused ? TvUi.SIGNAL_INK : titleRest);
        parts.hint.setTextColor(focused ? COLOR_ON_SIGNAL_SECONDARY : hintRest);
        parts.icon.setColorFilter(focused ? TvUi.SIGNAL_INK : TvUi.INK_2);
        parts.iconFrame.setBackground(TvUi.shape(activity,
                focused ? COLOR_ICON_FRAME_FOCUS_FILL : COLOR_ICON_FRAME_REST_FILL,
                focused ? COLOR_ICON_FRAME_FOCUS_STROKE : COLOR_ICON_FRAME_REST_STROKE,
                1, 3.3f));
        if (parts.value != null) {
            parts.value.setTextColor(focused ? TvUi.SIGNAL_INK
                    : (parts.info ? TvUi.INK_3 : TvUi.INK_2));
        }
        if (parts.chevron != null) {
            parts.chevron.setColorFilter(focused ? TvUi.SIGNAL_INK : TvUi.INK_3);
        }
        if (parts.switchTrack != null) applySwitchStyle(parts, focused);
    }

    private void applySwitchStyle(RowParts parts, boolean focused) {
        int trackFill;
        int trackStroke;
        int thumbFill;
        if (parts.switchChecked) {
            if (focused) {
                trackFill = TvUi.SIGNAL_INK;
                trackStroke = TvUi.SIGNAL_INK;
                thumbFill = TvUi.SIGNAL;
            } else {
                trackFill = TvUi.SIGNAL;
                trackStroke = TvUi.SIGNAL;
                thumbFill = TvUi.SIGNAL_INK;
            }
        } else if (focused) {
            trackFill = 0x1F180C07;
            trackStroke = 0x7A180C07;
            thumbFill = TvUi.SIGNAL_INK;
        } else {
            trackFill = TvUi.ROOM;
            trackStroke = TvUi.LINE_STRONG;
            thumbFill = TvUi.INK_2;
        }
        parts.switchTrack.setBackground(TvUi.shape(activity,
                trackFill, trackStroke, 1, 2.7f));
        parts.switchThumb.setBackground(TvUi.shape(activity,
                thumbFill, Color.TRANSPARENT, 0, 1.3f));
        parts.switchThumb.setTranslationX(parts.switchChecked ? dp(21.4f) : 0f);
    }

    private boolean handleRowKey(View rowView, int keyCode, KeyEvent event) {
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        switch (keyCode) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (down) selectTab(OptionsModel.nextTab(tab, -1), true);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) selectTab(OptionsModel.nextTab(tab, 1), true);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP: {
                if (down) {
                    int from = rowViews.indexOf(rowView);
                    int target = OptionsModel.rowFocus(currentRows, from, -1);
                    if (target < 0 || target >= rowViews.size()) {
                        activeTabView().requestFocus();
                    } else {
                        rowViews.get(target).requestFocus();
                    }
                }
                return true;
            }
            case KeyEvent.KEYCODE_DPAD_DOWN: {
                if (down) {
                    int from = rowViews.indexOf(rowView);
                    int target = OptionsModel.rowFocus(currentRows, from, 1);
                    if (target >= 0 && target < rowViews.size()) {
                        rowViews.get(target).requestFocus();
                    }
                }
                return true;
            }
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                if (down && event.getRepeatCount() == 0) {
                    activateRow(rowViews.indexOf(rowView));
                }
                return true;
            default:
                return false;
        }
    }

    private void activateRow(int logicalIndex) {
        if (logicalIndex < 0 || logicalIndex >= currentRows.size()) return;
        OptionsModel.Row row = currentRows.get(logicalIndex);
        if (row == null || !row.focusable()) return;
        switch (row.action) {
            case SORT:
                settings.setSortOrder(OptionsModel.nextSortOrder(settings.sortOrder()));
                rebuildRowsPreservingFocus();
                host.onLibraryOptionsChanged();
                break;
            case SHOW_UNPLAYABLE:
                settings.setShowUnplayable(!settings.showUnplayable());
                rebuildRowsPreservingFocus();
                host.onLibraryOptionsChanged();
                break;
            case CLEAR_THUMBNAILS:
                host.onClearThumbnails();
                break;
            case RETENTION:
                settings.setResumeRetention(OptionsModel.nextRetention(settings.resumeRetention()));
                rebuildRowsPreservingFocus();
                host.onRetentionChanged();
                break;
            case OPEN_AT_LAST:
                settings.setOpenAtLastServer(!settings.openAtLastServer());
                rebuildRowsPreservingFocus();
                break;
            case OPEN_SERVERS:
                host.onOpenServersRequested();
                break;
            case CHECK_UPDATES:
                host.onCheckUpdatesRequested();
                break;
            default:
                break;
        }
    }

    private int iconFor(OptionsModel.Icon icon) {
        switch (icon) {
            case SORT:
                return R.drawable.option_ic_sort;
            case EYE_OFF:
                return R.drawable.option_ic_eye_off;
            case IMAGES:
                return R.drawable.option_ic_images;
            case TRASH:
                return R.drawable.option_ic_trash;
            case HISTORY:
                return R.drawable.option_ic_history;
            case SAVE:
                return R.drawable.option_ic_save;
            case ANTENNA:
                return R.drawable.option_ic_antenna;
            case REFRESH:
                return R.drawable.option_ic_refresh;
            case SERVER:
                return R.drawable.option_ic_server;
            default:
                return R.drawable.option_ic_info;
        }
    }

    // ------------------------------------------------------------------ panel lateral

    private void rebuildAside() {
        aside.removeAllViews();
        switch (tab) {
            case 0:
                buildLibraryAside();
                break;
            case 1:
                buildPlaybackAside();
                break;
            case 2:
                buildServersAside();
                break;
            default:
                buildAboutAside();
                break;
        }
    }

    private void addAsideBlocks(View... blocks) {
        for (int i = 0; i < blocks.length; i++) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i < blocks.length - 1) params.bottomMargin = dp(10f);
            aside.addView(blocks[i], params);
        }
    }

    private View buildAsideHead(String label, int iconRes) {
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head = new LinearLayout(activity);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView text = TvUi.mono(activity, label.toUpperCase(new Locale("es")),
                9.33f, TvUi.INK_3, TvUi.W_SEMIBOLD);
        text.setLetterSpacing(0.15f);
        text.setSingleLine(true);
        text.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(text, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        ImageView icon = new ImageView(activity);
        icon.setImageResource(iconRes);
        icon.setColorFilter(TvUi.INK_3);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        head.addView(icon, new LinearLayout.LayoutParams(dp(14.7f), dp(14.7f)));
        wrap.addView(head, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        View divider = new View(activity);
        divider.setBackgroundColor(TvUi.LINE);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1f));
        dividerParams.topMargin = dp(8.7f);
        wrap.addView(divider, dividerParams);
        return wrap;
    }

    private View buildFigures(String first, String firstCaption,
                              String second, String secondCaption,
                              String contentDescription) {
        LinearLayout figures = new LinearLayout(activity);
        figures.setOrientation(LinearLayout.HORIZONTAL);
        figures.setContentDescription(contentDescription);
        addFigure(figures, first, firstCaption, true);
        addFigure(figures, second, secondCaption, false);
        return figures;
    }

    private void addFigure(LinearLayout parent, String value, String caption, boolean first) {
        LinearLayout column = new LinearLayout(activity);
        column.setOrientation(LinearLayout.VERTICAL);
        TextView number = TvUi.mono(activity, value, 38.67f, TvUi.INK, TvUi.W_SEMIBOLD);
        number.setLetterSpacing(-0.04f);
        number.setSingleLine(true);
        column.addView(number, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView label = TvUi.mono(activity, caption.toUpperCase(new Locale("es")),
                9f, TvUi.INK_4, TvUi.W_MEDIUM);
        label.setLetterSpacing(0.07f);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        labelParams.topMargin = dp(2.7f);
        column.addView(label, labelParams);
        LinearLayout.LayoutParams columnParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (first) columnParams.rightMargin = dp(12f);
        parent.addView(column, columnParams);
    }

    private View buildKeyValueList(String[][] pairs) {
        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        for (String[] pair : pairs) {
            View divider = new View(activity);
            divider.setBackgroundColor(TvUi.LINE);
            list.addView(divider, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(1f)));
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(6f), 0, dp(6f));
            TextView key = TvUi.mono(activity, pair[0].toUpperCase(new Locale("es")),
                    8.67f, TvUi.INK_4, TvUi.W_MEDIUM);
            key.setLetterSpacing(0.09f);
            key.setSingleLine(true);
            row.addView(key, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            TextView value = TvUi.sans(activity, pair[1], 12f,
                    TvUi.INK_2, TvUi.W_SEMIBOLD);
            value.setGravity(Gravity.END);
            value.setSingleLine(true);
            value.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            valueParams.leftMargin = dp(10.7f);
            row.addView(value, valueParams);
            list.addView(row, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
        }
        return list;
    }

    private TextView asideNote(String text, float sp, int color) {
        TextView note = TvUi.sans(activity, text, sp, color, TvUi.W_REGULAR);
        note.setLineSpacing(0f, 1.3f);
        return note;
    }

    private void buildLibraryAside() {
        boolean known = libraryVisible >= 0 && libraryHidden >= 0;
        String visible = known ? String.valueOf(libraryVisible) : "\u2014";
        String hidden = known ? String.valueOf(libraryHidden) : "\u2014";
        String description = known
                ? libraryVisible + " " + s(R.string.options_aside_visible) + ", "
                + libraryHidden + " " + s(R.string.options_aside_hidden)
                : s(R.string.options_aside_counts_unknown);
        View figures = buildFigures(visible, s(R.string.options_aside_visible),
                hidden, s(R.string.options_aside_hidden), description);
        View list = buildKeyValueList(new String[][]{
                {s(R.string.options_aside_order), OptionsModel.sortLabel(settings.sortOrder())},
                {s(R.string.options_aside_folders), s(R.string.options_aside_folders_value)},
                {s(R.string.options_aside_thumbs),
                        thumbnailCount + " · " + OptionsModel.sizeLabel(thumbnailBytes)}
        });
        String note = s(known ? R.string.options_aside_library_note
                : R.string.options_aside_library_unknown);
        addAsideBlocks(
                buildAsideHead(s(R.string.options_aside_library),
                        R.drawable.option_ic_library),
                figures,
                list,
                asideNote(note, 12f, TvUi.INK_3)
        );
    }

    private void buildPlaybackAside() {
        int retention = settings.resumeRetention();
        TextView big = TvUi.sans(activity, OptionsModel.retentionLabel(retention),
                32f, TvUi.INK, TvUi.W_EXTRABOLD);
        big.setLetterSpacing(-0.032f);
        big.setSingleLine(true);
        String note = activity.getString(R.string.options_aside_progress_note,
                OptionsModel.retentionPhrase(retention));
        addAsideBlocks(
                buildAsideHead(s(R.string.options_aside_progress),
                        R.drawable.option_ic_history),
                big,
                asideNote(note, 12f, TvUi.INK_3),
                buildSampleCard(),
                asideNote(s(R.string.options_aside_progress_saved), 10.67f, TvUi.INK_4)
        );
    }

    /** Muestra de cómo se lee un avance guardado; va rotulada como ejemplo, no como dato real. */
    private View buildSampleCard() {
        LinearLayout cardView = new LinearLayout(activity);
        cardView.setOrientation(LinearLayout.VERTICAL);
        cardView.setBackground(TvUi.shape(activity, 0x730D0F0E, TvUi.LINE, 1, 4f));
        cardView.setPadding(dp(10.7f), dp(10f), dp(10.7f), dp(8f));

        LinearLayout head = new LinearLayout(activity);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = TvUi.sans(activity, OptionsModel.SAMPLE_TITLE, 10.67f,
                TvUi.INK_2, TvUi.W_BOLD);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(name, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView percent = TvUi.mono(activity,
                OptionsModel.SAMPLE_PERCENT + " %", 11.33f, TvUi.SIGNAL_HI,
                TvUi.W_SEMIBOLD);
        percent.setSingleLine(true);
        head.addView(percent, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        cardView.addView(head, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));

        FrameLayout barWrap = new FrameLayout(activity);
        LinearLayout track = new LinearLayout(activity);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(TvUi.shape(activity, 0x29EDEEE7, Color.TRANSPARENT, 0, 2f));
        View fill = new View(activity);
        fill.setBackground(TvUi.shape(activity, TvUi.SIGNAL, Color.TRANSPARENT, 0, 2f));
        track.addView(fill, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, OptionsModel.SAMPLE_PERCENT));
        View rest = new View(activity);
        track.addView(rest, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 100 - OptionsModel.SAMPLE_PERCENT));
        barWrap.addView(track, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, dp(4f), Gravity.CENTER_VERTICAL));
        View knob = new View(activity);
        knob.setBackground(TvUi.shape(activity, TvUi.INK, Color.TRANSPARENT, 0, 50f));
        barWrap.addView(knob, new FrameLayout.LayoutParams(
                dp(6.7f), dp(6.7f), Gravity.CENTER_VERTICAL | Gravity.START));
        barWrap.addOnLayoutChangeListener((view, left, top, right, bottom,
                                           oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = right - left;
            int knobWidth = knob.getWidth();
            if (width > 0 && knobWidth > 0) {
                knob.setTranslationX((width - knobWidth)
                        * (OptionsModel.SAMPLE_PERCENT / 100f));
            }
        });
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(10f));
        barParams.topMargin = dp(7f);
        cardView.addView(barWrap, barParams);

        LinearLayout meta = new LinearLayout(activity);
        meta.setOrientation(LinearLayout.HORIZONTAL);
        TextView from = TvUi.mono(activity, OptionsModel.SAMPLE_FROM, 9.33f,
                TvUi.INK_4, TvUi.W_REGULAR);
        from.setSingleLine(true);
        meta.addView(from, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView to = TvUi.mono(activity, OptionsModel.SAMPLE_TO, 9.33f,
                TvUi.INK_4, TvUi.W_REGULAR);
        to.setSingleLine(true);
        meta.addView(to, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams metaParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        metaParams.topMargin = dp(7f);
        cardView.addView(meta, metaParams);

        TextView caption = TvUi.sans(activity, s(R.string.options_aside_sample_caption),
                9.33f, TvUi.INK_4, TvUi.W_REGULAR);
        caption.setLineSpacing(0f, 1.2f);
        LinearLayout.LayoutParams captionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        captionParams.topMargin = dp(6.7f);
        cardView.addView(caption, captionParams);
        return cardView;
    }

    private void buildServersAside() {
        String display = OptionsModel.serverDisplayName(serverName);
        boolean live = OptionsModel.hasServer(serverName);
        TextView name = TvUi.sans(activity, display, 24.67f, TvUi.INK, TvUi.W_EXTRABOLD);
        name.setLetterSpacing(-0.026f);
        name.setLineSpacing(0f, 1.05f);
        name.setMaxLines(2);
        name.setEllipsize(TextUtils.TruncateAt.END);

        LinearLayout liveRow = new LinearLayout(activity);
        liveRow.setOrientation(LinearLayout.HORIZONTAL);
        liveRow.setGravity(Gravity.CENTER_VERTICAL);
        View liveDot = new View(activity);
        liveDot.setBackground(TvUi.shape(activity, live ? TvUi.LINK : TvUi.INK_4,
                Color.TRANSPARENT, 0, 50f));
        liveRow.addView(liveDot, new LinearLayout.LayoutParams(dp(5f), dp(5f)));
        TextView liveText = TvUi.mono(activity,
                s(live ? R.string.options_aside_link_live : R.string.options_aside_link_offline)
                        .toUpperCase(new Locale("es")),
                9f, live ? TvUi.LINK : TvUi.INK_3, TvUi.W_MEDIUM);
        liveText.setLetterSpacing(0.08f);
        liveText.setSingleLine(true);
        LinearLayout.LayoutParams liveTextParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        liveTextParams.leftMargin = dp(5.3f);
        liveRow.addView(liveText, liveTextParams);

        String address = serverAddress == null ? "" : serverAddress.trim();
        View list = buildKeyValueList(new String[][]{
                {s(R.string.options_aside_address),
                        address.isEmpty() ? s(R.string.options_aside_address_unknown) : address},
                {s(R.string.options_aside_identity), s(R.string.options_aside_identity_value)}
        });
        addAsideBlocks(
                buildAsideHead(s(R.string.options_aside_link), R.drawable.option_ic_antenna),
                name,
                liveRow,
                buildSignalPath(),
                list,
                asideNote(s(R.string.options_aside_link_note), 12f, TvUi.INK_3)
        );
    }

    private View buildSignalPath() {
        LinearLayout path = new LinearLayout(activity);
        path.setOrientation(LinearLayout.HORIZONTAL);
        path.setGravity(Gravity.CENTER_VERTICAL);
        path.setContentDescription(s(R.string.options_aside_path_description));
        addPathNode(path, R.drawable.option_ic_pc, "PC", false);
        addPathLine(path);
        addPathNode(path, R.drawable.option_ic_antenna, "VibeDLNA", true);
        addPathLine(path);
        addPathNode(path, R.drawable.option_ic_tv, "TV", false);
        return path;
    }

    private void addPathNode(LinearLayout parent, int iconRes, String label, boolean current) {
        LinearLayout node = new LinearLayout(activity);
        node.setOrientation(LinearLayout.VERTICAL);
        node.setGravity(Gravity.CENTER_HORIZONTAL);
        node.setMinimumWidth(dp(50.7f));
        node.setPadding(dp(4f), dp(6f), dp(4f), dp(6f));
        node.setBackground(TvUi.shape(activity,
                current ? 0x14FF5C35 : 0x6B0D0F0E,
                current ? TvUi.SIGNAL : TvUi.LINE, 1, 2.7f));
        ImageView icon = new ImageView(activity);
        icon.setImageResource(iconRes);
        icon.setColorFilter(current ? TvUi.SIGNAL_HI : TvUi.INK_3);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        node.addView(icon, new LinearLayout.LayoutParams(dp(14.7f), dp(14.7f)));
        TextView text = TvUi.mono(activity, label.toUpperCase(new Locale("es")),
                8.67f, current ? TvUi.INK : TvUi.INK_3, TvUi.W_MEDIUM);
        text.setLetterSpacing(0.06f);
        text.setSingleLine(true);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        textParams.topMargin = dp(3.3f);
        node.addView(text, textParams);
        parent.addView(node, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private void addPathLine(LinearLayout parent) {
        View line = new View(activity);
        line.setBackgroundColor(TvUi.LINE_STRONG);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(1f), 1f);
        params.leftMargin = dp(5.3f);
        params.rightMargin = dp(5.3f);
        parent.addView(line, params);
    }

    private void buildAboutAside() {
        String cleanVersion = version.trim();
        String bigText = cleanVersion.isEmpty()
                ? "Player" : s(R.string.options_aside_about_big, cleanVersion);
        TextView big = TvUi.sans(activity, bigText, 32f, TvUi.INK, TvUi.W_EXTRABOLD);
        big.setLetterSpacing(-0.032f);
        big.setSingleLine(true);
        View chips = buildStackChips();
        View list = buildKeyValueList(new String[][]{
                {s(R.string.options_aside_brand), s(R.string.options_aside_brand_value)},
                {s(R.string.options_aside_target), s(R.string.options_aside_target_value)}
        });
        addAsideBlocks(
                buildAsideHead(s(R.string.options_aside_about), R.drawable.option_ic_info),
                big,
                asideNote(s(R.string.options_aside_about_note), 12f, TvUi.INK_3),
                chips,
                list
        );
    }

    private View buildStackChips() {
        LinearLayout wrap = new LinearLayout(activity);
        wrap.setOrientation(LinearLayout.VERTICAL);
        addChipRow(wrap, new String[]{"Android TV", "jUPnP", "Media3"});
        addChipRow(wrap, new String[]{"Jetty", "Chivo", "Java 17"});
        return wrap;
    }

    private void addChipRow(LinearLayout parent, String[] names) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (String name : names) {
            TextView chip = TvUi.mono(activity, name, 8.67f, TvUi.INK_2, TvUi.W_MEDIUM);
            chip.setSingleLine(true);
            chip.setLetterSpacing(0.02f);
            chip.setBackground(TvUi.shape(activity, 0x590D0F0E, TvUi.LINE_STRONG, 1, 2f));
            chip.setPadding(dp(5.3f), dp(3.3f), dp(5.3f), dp(3.3f));
            LinearLayout.LayoutParams chipParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            chipParams.rightMargin = dp(4f);
            row.addView(chip, chipParams);
        }
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.bottomMargin = dp(4f);
        parent.addView(row, rowParams);
    }

    // ------------------------------------------------------------------ diálogos escalados

    /**
     * Contexto con la densidad multiplicada por {@link TvUi#scale()}: los dp y sp del layout XML
     * (pensados para la base 1280×720) se dibujan a la escala de la sala sin duplicar factores.
     */
    private static Context dialogContext(Activity activity) {
        float scale = TvUi.scale();
        if (Math.abs(scale - 1f) < 0.005f) return activity;
        Configuration base = activity.getResources().getConfiguration();
        if (base.densityDpi <= 0) return activity;
        Configuration scaled = new Configuration(base);
        scaled.densityDpi = Math.max(1, Math.round(base.densityDpi * scale));
        try {
            return activity.createConfigurationContext(scaled);
        } catch (RuntimeException ignored) {
            return activity;
        }
    }

    /**
     * Infla un layout de diálogo con la escala de la sala y lo coloca como contenido del Dialog.
     * Devuelve la vista raíz inflada para encontrar sus IDs.
     */
    static View inflateDialogContent(Activity activity, Dialog dialog, int layoutResId) {
        Context context = dialogContext(activity);
        FrameLayout shell = new FrameLayout(context);
        LayoutInflater.from(context).inflate(layoutResId, shell, true);
        Window window = dialog.getWindow();
        if (window != null) {
            // Sin el fondo 9-patch por defecto del tema: el panel lo dibuja el propio layout.
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        dialog.setContentView(shell, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return shell.getChildAt(0);
    }

    /**
     * Deja la ventana del diálogo a ancho exacto de la sala (467 dp base × escala), sin fondo
     * propio y con el velo indicado. Llamar antes o después de show(); el ancho exacto evita que
     * el mínimo de ventana del tema desplace el contenido.
     */
    static void sizeDialogWindow(Activity activity, Dialog dialog, float dimAmount) {
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        WindowManager.LayoutParams attributes = window.getAttributes();
        attributes.width = TvUi.dp(activity, UpdatePresentation.DIALOG_WIDTH_DP);
        attributes.height = WindowManager.LayoutParams.WRAP_CONTENT;
        attributes.dimAmount = dimAmount;
        window.setAttributes(attributes);
    }

    /**
     * Prepara el diálogo de borrar miniaturas: contenido escalado, tipografías Chivo y mensaje
     * con recuento/tamaño reales si {@code count >= 0}. MainActivity conserva los listeners y el
     * foco inicial en Cancelar.
     */
    static View inflateClearThumbnailsDialog(Activity activity, Dialog dialog,
                                             long count, long bytes) {
        View content = inflateDialogContent(activity, dialog, R.layout.dialog_clear_thumbnails);
        TextView title = content.findViewById(R.id.clear_thumbnails_title);
        if (title != null) {
            title.setTypeface(TvUi.sans(activity, TvUi.W_EXTRABOLD));
        }
        TextView message = content.findViewById(R.id.clear_thumbnails_message);
        if (message != null) {
            message.setTypeface(TvUi.sans(activity, TvUi.W_REGULAR));
            if (count >= 0L) message.setText(OptionsModel.clearThumbnailsMessage(count, bytes));
        }
        Button cancel = content.findViewById(R.id.cancel_clear_thumbnails);
        if (cancel != null) {
            cancel.setTypeface(TvUi.sans(activity, TvUi.W_BOLD));
            cancel.setBackground(TvUi.buttonBackground(activity, TvUi.BUTTON_SECONDARY));
            cancel.setTextColor(TvUi.buttonTextColor(TvUi.BUTTON_SECONDARY));
        }
        Button confirm = content.findViewById(R.id.confirm_clear_thumbnails);
        if (confirm != null) {
            confirm.setTypeface(TvUi.sans(activity, TvUi.W_BOLD));
            confirm.setBackground(TvUi.buttonBackground(activity, TvUi.BUTTON_DANGER));
            confirm.setTextColor(TvUi.buttonTextColor(TvUi.BUTTON_DANGER));
        }
        return content;
    }

    static View inflateClearThumbnailsDialog(Activity activity, Dialog dialog) {
        return inflateClearThumbnailsDialog(activity, dialog, -1L, -1L);
    }

    // ------------------------------------------------------------------ utilidades

    static String sortLabel(int order) {
        return OptionsModel.sortLabel(order);
    }

    static String retentionLabel(int option) {
        return OptionsModel.retentionLabel(option);
    }

    private String s(int resId) {
        return activity.getString(resId);
    }

    private String s(int resId, Object... args) {
        return activity.getString(resId, args);
    }

    private int dp(float value) {
        return TvUi.dp(activity, value);
    }

    private static final class RowParts {
        ImageView icon;
        View iconFrame;
        TextView title;
        TextView hint;
        TextView value;
        ImageView chevron;
        View switchTrack;
        View switchThumb;
        boolean info;
        boolean switchChecked;
    }
}

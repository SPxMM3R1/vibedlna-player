package cl.streambox.tv;

import android.app.Activity;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Chasis compartido de «Sala de proyección»: TopBar (marca, contexto, enlace, reloj y Menú)
 * y HintBar (leyendas de mando). Todas las medidas son dp/sp de la base 1280×720 y pasan por
 * {@link TvUi#dp} / {@link TvUi#text}.
 */
final class TvChrome {
    static final int LINK_IDLE = 0;
    static final int LINK_EMPTY = 1;
    static final int LINK_SEARCHING = 2;
    static final int LINK_LIVE = 3;

    static final float TOPBAR_HEIGHT_DP = 56f;
    static final float HINTBAR_HEIGHT_DP = 33f;

    private TvChrome() {
    }

    /** Estado vivo de la barra superior. */
    static final class TopBar {
        final LinearLayout view;
        final LinearLayout header;
        final TextView context;
        final LinearLayout linkChip;
        final View linkDot;
        final TextView linkLabel;
        final TextView linkServer;
        final TextView clock;
        final LinearLayout menu;
        final ImageView menuIcon;
        final TextView menuLabel;
        final TextView menuKbd;

        private final Activity activity;
        private final Handler handler = new Handler(Looper.getMainLooper());
        private final SimpleDateFormat clockFormat = new SimpleDateFormat("HH:mm", new Locale("es"));
        private final Runnable clockTick = new Runnable() {
            @Override
            public void run() {
                clock.setText(clockFormat.format(new Date()));
                handler.postDelayed(this, 15_000L);
            }
        };
        private int linkState = LINK_IDLE;
        private String serverName = "";
        private int serverCount = 0;
        private View.OnKeyListener menuExtraKey;

        private TopBar(Activity activity, String contextText, int linkState,
                       String serverName, int serverCount, Runnable onMenu) {
            this.activity = activity;
            this.linkState = linkState;
            this.serverName = serverName == null ? "" : serverName;
            this.serverCount = serverCount;

            view = new LinearLayout(activity);
            view.setOrientation(LinearLayout.VERTICAL);
            view.setBackgroundColor(TvUi.ROOM);
            view.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    TvUi.dp(activity, TOPBAR_HEIGHT_DP)
            ));

            header = new LinearLayout(activity);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            header.setPadding(TvUi.dp(activity, 35), 0, TvUi.dp(activity, 35), 0);
            view.addView(header, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    TvUi.dp(activity, TOPBAR_HEIGHT_DP - 1f)
            ));

            ImageView mark = new ImageView(activity);
            mark.setImageResource(R.drawable.ic_vibedlna);
            mark.setColorFilter(TvUi.INK);
            header.addView(mark, new LinearLayout.LayoutParams(
                    TvUi.dp(activity, 23f), TvUi.dp(activity, 23f)
            ));

            TextView word = TvUi.text(activity, "VibeDLNA", 18.7f, TvUi.INK, TvUi.W_EXTRABOLD, true);
            word.setLetterSpacing(-0.028f);
            LinearLayout.LayoutParams wordParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            wordParams.leftMargin = TvUi.dp(activity, 7);
            header.addView(word, wordParams);

            View divider = new View(activity);
            divider.setBackgroundColor(TvUi.LINE_STRONG);
            LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                    TvUi.dp(activity, 1), TvUi.dp(activity, 14.5f));
            dividerParams.leftMargin = TvUi.dp(activity, 10);
            dividerParams.rightMargin = TvUi.dp(activity, 10);
            header.addView(divider, dividerParams);

            TextView receiver = TvUi.mono(activity, "Receptor", 9f, TvUi.INK_3, TvUi.W_MEDIUM);
            receiver.setLetterSpacing(0.15f);
            receiver.setSingleLine(true);
            receiver.setAllCaps(true);
            header.addView(receiver, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            this.context = TvUi.mono(activity, contextText == null ? "" : contextText, 10f, TvUi.INK_3, TvUi.W_MEDIUM);
            this.context.setLetterSpacing(0.09f);
            this.context.setSingleLine(true);
            this.context.setEllipsize(TextUtils.TruncateAt.END);
            this.context.setAllCaps(true);
            LinearLayout.LayoutParams contextParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            contextParams.leftMargin = TvUi.dp(activity, 14);
            header.addView(this.context, contextParams);

            linkChip = new LinearLayout(activity);
            linkChip.setOrientation(LinearLayout.HORIZONTAL);
            linkChip.setGravity(Gravity.CENTER_VERTICAL);
            linkChip.setPadding(TvUi.dp(activity, 8), 0, TvUi.dp(activity, 10), 0);
            header.addView(linkChip, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, TvUi.dp(activity, 28f)));

            linkDot = new View(activity);
            linkChip.addView(linkDot, new LinearLayout.LayoutParams(
                    TvUi.dp(activity, 5f), TvUi.dp(activity, 5f)));

            linkLabel = TvUi.mono(activity, "", 9f, TvUi.INK_3, TvUi.W_SEMIBOLD);
            linkLabel.setLetterSpacing(0.1f);
            linkLabel.setAllCaps(true);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            labelParams.leftMargin = TvUi.dp(activity, 6);
            linkChip.addView(linkLabel, labelParams);

            linkServer = TvUi.text(activity, "", 11.3f, TvUi.INK, TvUi.W_SEMIBOLD, true);
            linkServer.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams serverParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            serverParams.leftMargin = TvUi.dp(activity, 7);
            linkChip.addView(linkServer, serverParams);

            clock = TvUi.mono(activity, clockFormat.format(new Date()), 22.7f, TvUi.INK, TvUi.W_SEMIBOLD);
            clock.setLetterSpacing(-0.03f);
            clock.setSingleLine(true);
            clock.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams clockParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
            clockParams.leftMargin = TvUi.dp(activity, 16);
            header.addView(clock, clockParams);

            menu = new LinearLayout(activity);
            menu.setOrientation(LinearLayout.HORIZONTAL);
            menu.setGravity(Gravity.CENTER_VERTICAL);
            menu.setFocusable(true);
            menu.setFocusableInTouchMode(false);
            menu.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            menu.setBackground(TvUi.buttonBackground(activity, TvUi.BUTTON_SECONDARY));
            menu.setPadding(TvUi.dp(activity, 9), 0, TvUi.dp(activity, 9), 0);
            menu.setContentDescription("Abrir menú");
            menu.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, TvUi.dp(activity, 29f)));
            LinearLayout.LayoutParams menuParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, TvUi.dp(activity, 29f));
            menuParams.leftMargin = TvUi.dp(activity, 14);
            header.addView(menu, menuParams);

            menuIcon = new ImageView(activity);
            menuIcon.setImageResource(R.drawable.ic_menu_lines);
            menuIcon.setColorFilter(TvUi.INK);
            menu.addView(menuIcon, new LinearLayout.LayoutParams(
                    TvUi.dp(activity, 13f), TvUi.dp(activity, 13f)));

            menuLabel = TvUi.text(activity, "Menú", 10.7f, TvUi.INK, TvUi.W_BOLD, true);
            LinearLayout.LayoutParams menuLabelParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            menuLabelParams.leftMargin = TvUi.dp(activity, 6);
            menu.addView(menuLabel, menuLabelParams);

            menuKbd = TvUi.mono(activity, "M", 8f, TvUi.INK_2, TvUi.W_SEMIBOLD);
            menuKbd.setGravity(Gravity.CENTER);
            menuKbd.setSingleLine(true);
            LinearLayout.LayoutParams kbdParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            kbdParams.leftMargin = TvUi.dp(activity, 7);
            menu.addView(menuKbd, kbdParams);
            styleKbd(false);

            menu.setOnFocusChangeListener((v, hasFocus) -> {
                menuLabel.setTextColor(hasFocus ? TvUi.ROOM : TvUi.INK);
                menuIcon.setColorFilter(hasFocus ? TvUi.ROOM : TvUi.INK);
                styleKbd(hasFocus);
            });
            if (onMenu != null) {
                menu.setOnClickListener(ignored -> onMenu.run());
                menu.setOnKeyListener((v, keyCode, event) -> {
                    if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                            onMenu.run();
                        }
                        return true;
                    }
                    return menuExtraKey != null && menuExtraKey.onKey(v, keyCode, event);
                });
            }

            View hairline = new View(activity);
            hairline.setBackgroundColor(TvUi.LINE);
            view.addView(hairline, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, TvUi.dp(activity, 1f)));

            applyLink();
            view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    handler.removeCallbacks(clockTick);
                    clockTick.run();
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    handler.removeCallbacks(clockTick);
                }
            });
        }

        private void styleKbd(boolean focused) {
            menuKbd.setTextSize(TypedValue.COMPLEX_UNIT_SP, 8f * TvUi.scale());
            menuKbd.setTextColor(focused ? TvUi.ROOM : TvUi.INK_2);
            menuKbd.setBackground(TvUi.shape(activity,
                    focused ? Color.TRANSPARENT : TvUi.SURFACE_2,
                    focused ? 0xFF777B74 : TvUi.LINE_STRONG, 1, 2f));
            menuKbd.setPadding(TvUi.dp(activity, 3), 0, TvUi.dp(activity, 3), 0);
            menuKbd.setMinWidth(TvUi.dp(activity, 13));
        }

        View getView() {
            return view;
        }

        View getMenuView() {
            return menu;
        }

        /** Permite a la pantalla atender teclas extra (p. ej. ▼) cuando el foco está en Menú. */
        void setMenuKeyListener(View.OnKeyListener listener) {
            menuExtraKey = listener;
        }

        void setContext(String text) {
            context.setText(text == null ? "" : text);
        }

        void setMenuVisible(boolean visible) {
            menu.setVisibility(visible ? View.VISIBLE : View.GONE);
        }

        void setLink(int state, String name, int count) {
            linkState = state;
            serverName = name == null ? "" : name;
            serverCount = count;
            applyLink();
        }

        private void applyLink() {
            String label;
            String value;
            int fill;
            int stroke;
            int labelColor;
            int valueColor;
            int dotColor;

            if (linkState == LINK_LIVE) {
                label = "Enlace activo";
                value = serverName;
                fill = 0xFF101813;
                stroke = TvUi.LINE;
                labelColor = TvUi.LINK;
                valueColor = TvUi.INK;
                dotColor = TvUi.LINK;
            } else if (linkState == LINK_SEARCHING) {
                label = "Red local";
                value = "Buscando emisoras…";
                fill = TvUi.SURFACE;
                stroke = TvUi.LINE_STRONG;
                labelColor = TvUi.SIGNAL_HI;
                valueColor = TvUi.INK_2;
                dotColor = TvUi.SIGNAL;
            } else if (linkState == LINK_EMPTY || serverCount <= 0) {
                label = "Red local";
                value = "Sin emisoras al aire";
                fill = TvUi.SURFACE;
                stroke = TvUi.LINE;
                labelColor = TvUi.INK_3;
                valueColor = TvUi.INK_3;
                dotColor = TvUi.INK_4;
            } else {
                label = "Red local";
                value = serverCount == 1 ? "1 emisora al aire" : serverCount + " emisoras al aire";
                fill = TvUi.SURFACE;
                stroke = TvUi.LINE;
                labelColor = TvUi.INK_3;
                valueColor = TvUi.INK;
                dotColor = TvUi.LINK;
            }

            linkChip.setBackground(TvUi.shape(activity, fill, stroke, 1, 6f));
            linkDot.setBackground(TvUi.shape(activity, dotColor, Color.TRANSPARENT, 0, 50f));
            linkLabel.setText(label);
            linkLabel.setTextColor(labelColor);
            linkServer.setText(value);
            linkServer.setTextColor(valueColor);
        }
    }

    /** Barra superior: se construye ya con su estado; usar {@link TopBar#setLink} al cambiar. */
    static TopBar topBar(Activity activity, String context, int linkState,
                         String serverName, int serverCount, Runnable onMenu) {
        return new TopBar(activity, context, linkState, serverName, serverCount, onMenu);
    }

    /** Leyenda de mando: pares {tecla, etiqueta} y nota a la derecha. */
    static LinearLayout hintBar(Activity activity, String[][] hints, String note) {
        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(TvUi.ROOM);
        bar.setPadding(TvUi.dp(activity, 35), 0, TvUi.dp(activity, 35), 0);
        bar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                TvUi.dp(activity, HINTBAR_HEIGHT_DP)
        ));

        if (hints != null) {
            for (String[] hint : hints) {
                if (hint == null || hint.length < 2) continue;
                TextView key = TvUi.mono(activity, hint[0], 8.7f, TvUi.INK, TvUi.W_SEMIBOLD);
                key.setGravity(Gravity.CENTER);
                key.setSingleLine(true);
                key.setLetterSpacing(0.03f);
                key.setBackground(TvUi.shape(activity, TvUi.SURFACE_2, TvUi.LINE_STRONG, 1, 3f));
                key.setPadding(TvUi.dp(activity, 7), 0, TvUi.dp(activity, 7), 0);
                LinearLayout.LayoutParams keyParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, TvUi.dp(activity, 18f));
                bar.addView(key, keyParams);

                TextView label = TvUi.mono(activity, hint[1].toUpperCase(new Locale("es")),
                        9.3f, TvUi.INK_2, TvUi.W_REGULAR);
                label.setSingleLine(true);
                label.setLetterSpacing(0.04f);
                LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                labelParams.leftMargin = TvUi.dp(activity, 7);
                labelParams.rightMargin = TvUi.dp(activity, 17);
                bar.addView(label, labelParams);
            }
        }

        View spacer = new View(activity);
        bar.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        if (note != null && !note.isEmpty()) {
            TextView foot = TvUi.mono(activity, note.toUpperCase(new Locale("es")),
                    8.7f, TvUi.INK_4, TvUi.W_MEDIUM);
            foot.setSingleLine(true);
            foot.setEllipsize(TextUtils.TruncateAt.END);
            foot.setLetterSpacing(0.05f);
            bar.addView(foot, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return bar;
    }

    /** Fecha larga del OSD: «MIÉRCOLES 30 DE DICIEMBRE». */
    static String longDate() {
        return new SimpleDateFormat("EEEE d 'de' MMMM", new Locale("es"))
                .format(new Date()).toUpperCase(new Locale("es"));
    }
}

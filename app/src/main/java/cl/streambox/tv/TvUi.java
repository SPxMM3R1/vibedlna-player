package cl.streambox.tv;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.core.content.res.ResourcesCompat;

/**
 * Lenguaje visual «Sala de proyección»: paleta de la casa VibeDLNA, Chivo / Chivo Mono,
 * foco como señal y los helpers de foco y escala compartidos por las pantallas.
 *
 * <p>Las medidas de diseño se expresan en la base 1280×720 dp del Player; {@link #dp} y
 * {@link #text} aplican el factor de escala de {@link #configureScale}.
 */
final class TvUi {
    /** Tinta principal / foco crema. */
    static final int WHITE = 0xFFEDEEE7;
    static final int INK = WHITE;
    /** Texto secundario. */
    static final int INK_2 = 0xFFC8CDC4;
    /** Metadatos y etiquetas. */
    static final int INK_3 = 0xFF9DA59B;
    /** Texto terciario / notas. */
    static final int INK_4 = 0xFF7C857C;
    /** Fondo de la sala. */
    static final int ROOM = 0xFF0D0F0E;
    /** Paneles, tarjetas y filas. */
    static final int SURFACE = 0xFF151816;
    static final int SURFACE_2 = 0xFF1B1F1C;
    static final int SURFACE_3 = 0xFF242923;
    static final int LINE = 0xFF2B312C;
    static final int LINE_STRONG = 0xFF3B443D;
    /** Foco, acción primaria, progreso e hilo de señal. */
    static final int SIGNAL = 0xFFFF5C35;
    static final int SIGNAL_HI = 0xFFFF8564;
    static final int SIGNAL_INK = 0xFF180C07;
    /** Enlace activo / al aire (solo estado). */
    static final int LIVE = 0xFF86E0A8;
    static final int LINK = LIVE;
    static final int WARNING = 0xFFF2B84B;
    static final int DANGER = 0xFFFF6B5E;
    /** Alias históricos. */
    static final int NOW = SIGNAL;
    static final int CARD_BG = SURFACE;
    static final int PAGE_BG = ROOM;

    static final int W_REGULAR = 400;
    static final int W_MEDIUM = 500;
    static final int W_SEMIBOLD = 600;
    static final int W_BOLD = 700;
    static final int W_EXTRABOLD = 800;

    static final int BUTTON_PRIMARY = 0;
    static final int BUTTON_SECONDARY = 1;
    static final int BUTTON_DANGER = 2;
    static final int BUTTON_GHOST = 3;

    static final PathInterpolator SPRING = new PathInterpolator(0.34f, 1.42f, 0.64f, 1f);
    static final PathInterpolator SPRING_SOFT = new PathInterpolator(0.34f, 1.3f, 0.64f, 1f);
    static final long TRAVEL_MS = 420L;

    private static final int[] SANS_FONTS = {
            R.font.chivo_regular,
            R.font.chivo_medium,
            R.font.chivo_semibold,
            R.font.chivo_bold,
            R.font.chivo_extrabold,
    };
    private static final int[] MONO_FONTS = {
            R.font.chivo_mono_regular,
            R.font.chivo_mono_medium,
            R.font.chivo_mono_semibold,
    };
    private static final Typeface[] SANS_CACHE = new Typeface[SANS_FONTS.length];
    private static final Typeface[] MONO_CACHE = new Typeface[MONO_FONTS.length];

    private static final int[][] PALETTE = {
            {0xFF3A2418, 0xFF1C110B, 0xFF0D0F0E},
            {0xFF26332D, 0xFF13201A, 0xFF0B130F},
            {0xFF332A1F, 0xFF1D1710, 0xFF0D0F0E},
            {0xFF1F2B32, 0xFF101B22, 0xFF090F13},
            {0xFF3A2025, 0xFF211014, 0xFF0D0F0E},
    };

    private TvUi() {
    }

    /**
     * Factor de escala del diseño: las medidas están pensadas para 1280×720 dp. Una TV
     * de 1080p con densidad 2 tiene 960×540 dp y se reduce a 0,75; una de 720p, 1.
     */
    private static float scale = 1f;

    /** Calcula el factor de escala a partir de la pantalla actual. Llamar al crear la actividad. */
    static void configureScale(Context context) {
        android.util.DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        float widthDp = metrics.widthPixels / metrics.density;
        float heightDp = metrics.heightPixels / metrics.density;
        float factor = Math.min(widthDp / 1280f, heightDp / 720f);
        scale = Math.max(0.5f, Math.min(1.5f, factor));
    }

    static float scale() {
        return scale;
    }

    static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value * scale,
                context.getResources().getDisplayMetrics()
        ));
    }

    private static int sansIndex(int weight) {
        if (weight >= W_EXTRABOLD) return 4;
        if (weight >= W_BOLD) return 3;
        if (weight >= W_SEMIBOLD) return 2;
        if (weight >= W_MEDIUM) return 1;
        return 0;
    }

    private static int monoIndex(int weight) {
        if (weight >= W_SEMIBOLD) return 2;
        if (weight >= W_MEDIUM) return 1;
        return 0;
    }

    /** Chivo con el peso pedido; cae a sans-serif del sistema si el recurso no carga. */
    static Typeface sans(Context context, int weight) {
        int index = sansIndex(weight);
        Typeface cached = SANS_CACHE[index];
        if (cached != null) return cached;
        synchronized (TvUi.class) {
            cached = SANS_CACHE[index];
            if (cached == null) {
                Context app = context.getApplicationContext() != null
                        ? context.getApplicationContext() : context;
                try {
                    cached = ResourcesCompat.getFont(app, SANS_FONTS[index]);
                } catch (Exception ignored) {
                    cached = null;
                }
                if (cached == null) {
                    cached = Typeface.create("sans-serif", weight >= W_SEMIBOLD
                            ? Typeface.BOLD : Typeface.NORMAL);
                }
                SANS_CACHE[index] = cached;
            }
            return cached;
        }
    }

    /** Chivo Mono con el peso pedido; cae a monospace si el recurso no carga. */
    static Typeface mono(Context context, int weight) {
        int index = monoIndex(weight);
        Typeface cached = MONO_CACHE[index];
        if (cached != null) return cached;
        synchronized (TvUi.class) {
            cached = MONO_CACHE[index];
            if (cached == null) {
                Context app = context.getApplicationContext() != null
                        ? context.getApplicationContext() : context;
                try {
                    cached = ResourcesCompat.getFont(app, MONO_FONTS[index]);
                } catch (Exception ignored) {
                    cached = null;
                }
                if (cached == null) {
                    cached = Typeface.create("monospace", weight >= W_SEMIBOLD
                            ? Typeface.BOLD : Typeface.NORMAL);
                }
                MONO_CACHE[index] = cached;
            }
            return cached;
        }
    }

    /** Texto heredado: una línea, Chivo; {@code bold} equivale a peso 700. */
    static TextView text(Context context, String value, float sp, int color, boolean bold) {
        return text(context, value, sp, color, bold ? W_BOLD : W_REGULAR, true);
    }

    /** Texto nuevo: Chivo con peso explícito; multilínea salvo que se pida lo contrario. */
    static TextView text(Context context, String value, float sp, int color, int weight, boolean singleLine) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * scale);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setSingleLine(singleLine);
        view.setTypeface(sans(context, weight));
        return view;
    }

    /** Texto nuevo en Chivo, multilínea por defecto. */
    static TextView sans(Context context, String value, float sp, int color, int weight) {
        return text(context, value, sp, color, weight, false);
    }

    /** Texto en Chivo Mono con peso explícito; multilínea por defecto. */
    static TextView mono(Context context, String value, float sp, int color, int weight) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp * scale);
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        view.setSingleLine(false);
        view.setTypeface(mono(context, weight));
        return view;
    }

    /** Foco de texto heredado (blanco/negrita, 1,07). No usar en filas nuevas: usar relleno naranja. */
    static void setFocusedText(TextView view, boolean focused) {
        view.setTextColor(focused ? INK : INK_2);
        view.setTypeface(sans(view.getContext(), focused ? W_BOLD : W_REGULAR));
        view.setPivotX(0f);
        view.animate()
                .scaleX(focused ? 1.07f : 1f)
                .scaleY(focused ? 1.07f : 1f)
                .setDuration(350L)
                .setInterpolator(SPRING)
                .start();
    }

    /**
     * Mueve la línea de foco bajo {@code target} (ancho del objetivo, 2 dp de alto,
     * 6 dp por debajo). {@code mover} debe estar dentro de {@code host}, un FrameLayout.
     */
    static void underline(View mover, View target, View host, Context context) {
        underline(mover, target, host, context, 6, 1f);
    }

    static void underline(View mover, View target, View host, Context context,
                          int gapDp, float widthScale) {
        target.post(() -> {
            if (!target.isAttachedToWindow() || !hasFocusWithin(target)) {
                hide(mover);
                return;
            }
            int[] at = new int[2];
            int[] origin = new int[2];
            target.getLocationInWindow(at);
            host.getLocationInWindow(origin);
            float x = at[0] - origin[0];
            float y = at[1] - origin[1] + target.getHeight() + dp(context, gapDp);
            setSize(mover, Math.round(target.getWidth() * widthScale), dp(context, 2));
            travel(mover, x, y);
            mover.setAlpha(1f);
        });
    }

    /** Marco crema de 2 dp alrededor de {@code target} (4 dp fuera). */
    static void ring(View mover, View target, View host, Context context) {
        target.post(() -> {
            if (!target.isAttachedToWindow() || !hasFocusWithin(target)) {
                hide(mover);
                return;
            }
            int[] origin = new int[2];
            host.getLocationInWindow(origin);
            int pad = dp(context, 4);
            // El marco se calcula con la tarjeta ya crecida.
            float[] box = finalBox(target, context);
            float x = box[0] - origin[0] - pad;
            float y = box[1] - origin[1] - pad;
            setSize(mover, Math.round(box[2]) + pad * 2, Math.round(box[3]) + pad * 2);
            travel(mover, x, y);
            mover.setAlpha(1f);
        });
    }

    private static float[] finalBox(View target, Context context) {
        View card = target;
        while (card.getParent() instanceof View
                && !(card.getParent() instanceof androidx.recyclerview.widget.RecyclerView)) {
            card = (View) card.getParent();
        }
        if (!(card.getParent() instanceof androidx.recyclerview.widget.RecyclerView)) {
            int[] at = new int[2];
            target.getLocationInWindow(at);
            return new float[]{at[0], at[1], target.getWidth(), target.getHeight()};
        }
        float fx = 0f;
        float fy = 0f;
        for (View v = target; v != card; v = (View) v.getParent()) {
            fx += v.getLeft();
            fy += v.getTop();
        }
        int[] parentAt = new int[2];
        ((View) card.getParent()).getLocationInWindow(parentAt);
        float cardX = parentAt[0] + card.getLeft();
        float cardY = parentAt[1] + card.getTop();
        float s = VideoAdapter.FOCUS_SCALE;
        float px = card.getPivotX();
        float py = card.getPivotY();
        float lift = dp(context, VideoAdapter.FOCUS_LIFT_DP);
        float x = cardX + px + (fx - px) * s;
        float y = cardY + py + (fy - py) * s - lift;
        return new float[]{x, y, target.getWidth() * s, target.getHeight() * s};
    }

    /**
     * Acción de una fila o tarjeta: el clic y el OK del control (DPAD_CENTER) o ENTER la
     * disparan. El OK se atiende aquí y se consume, así que no se ejecuta dos veces.
     */
    static void clickable(View view, Runnable action) {
        view.setOnClickListener(ignored -> action.run());
        view.setOnKeyListener((ignored, keyCode, event) -> {
            if (keyCode != KeyEvent.KEYCODE_DPAD_CENTER && keyCode != KeyEvent.KEYCODE_ENTER) {
                return false;
            }
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                action.run();
            }
            return true;
        });
    }

    static void hide(View mover) {
        mover.setAlpha(0f);
    }

    /** True si {@code view} o uno de sus contenedores es la vista con foco. */
    static boolean hasFocusWithin(View view) {
        View current = view;
        while (current != null) {
            if (current.isFocused()) return true;
            current = current.getParent() instanceof View ? (View) current.getParent() : null;
        }
        return false;
    }

    private static void setSize(View mover, int width, int height) {
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) mover.getLayoutParams();
        if (params.width == width && params.height == height) return;
        params.width = width;
        params.height = height;
        mover.setLayoutParams(params);
    }

    private static void travel(View mover, float x, float y) {
        if (reduceMotion(mover.getContext())) {
            mover.setTranslationX(x);
            mover.setTranslationY(y);
            return;
        }
        mover.animate()
                .translationX(x)
                .translationY(y)
                .setDuration(TRAVEL_MS)
                .setInterpolator(SPRING_SOFT)
                .start();
    }

    /** Animaciones apagadas en el sistema (escala 0). */
    static boolean reduceMotion(Context context) {
        try {
            return Settings.Global.getFloat(
                    context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
            ) == 0f;
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Degradado oscuro estable para un texto (fondo sin miniatura). */
    static Drawable gradientFor(String seed) {
        int index = Math.floorMod(seed == null ? 0 : seed.hashCode(), PALETTE.length);
        int[] colors = PALETTE[index];
        GradientDrawable drawable = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{colors[0], colors[1], colors[2]}
        );
        return drawable;
    }

    /** Coloca un TextView en un FrameLayout en la posición indicada (dp). */
    static void place(View view, Context context, int leftDp, int topDp, int widthDp) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                widthDp < 0 ? FrameLayout.LayoutParams.WRAP_CONTENT : dp(context, widthDp),
                FrameLayout.LayoutParams.WRAP_CONTENT
        );
        params.leftMargin = dp(context, leftDp);
        params.topMargin = dp(context, topDp);
        view.setLayoutParams(params);
    }

    static ViewGroup.MarginLayoutParams margins(View view, int left, int top, int right, int bottom) {
        ViewGroup.MarginLayoutParams params = view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams
                ? (ViewGroup.MarginLayoutParams) view.getLayoutParams()
                : new ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.setMargins(left, top, right, bottom);
        view.setLayoutParams(params);
        return params;
    }

    // ------------------------------------------------------------------ formas y foco

    /** Rectángulo redondeado con relleno y borde opcional; medidas en dp de diseño. */
    static GradientDrawable shape(Context context, int fill, int stroke, int strokeWidthDp, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(fill);
        if (strokeWidthDp > 0 && stroke != Color.TRANSPARENT) {
            drawable.setStroke(dp(context, strokeWidthDp), stroke);
        }
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    /** Fondo de fila: reposo con borde opcional y foco con relleno naranja. */
    static StateListDrawable rowSelector(Context context, int restFill, int restStroke,
                                         int focusFill, int focusStroke, float radiusDp) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused},
                shape(context, focusFill, focusStroke, focusStroke == Color.TRANSPARENT ? 0 : 1, radiusDp));
        states.addState(new int[]{android.R.attr.state_pressed},
                shape(context, focusFill, focusStroke, focusStroke == Color.TRANSPARENT ? 0 : 1, radiusDp));
        states.addState(new int[]{},
                shape(context, restFill, restStroke, restStroke == Color.TRANSPARENT ? 0 : 1, radiusDp));
        return states;
    }

    /** Fondo de botón con foco crema (primario/secundario/peligro/fantasma). */
    static Drawable buttonBackground(Context context, int kind) {
        StateListDrawable states = new StateListDrawable();
        if (kind == BUTTON_PRIMARY) {
            states.addState(new int[]{android.R.attr.state_focused},
                    shape(context, SIGNAL, INK, 2, 4));
            states.addState(new int[]{android.R.attr.state_pressed},
                    shape(context, 0xFFFF6D49, SIGNAL, 1, 4));
            states.addState(new int[]{}, shape(context, SIGNAL, SIGNAL, 1, 4));
        } else if (kind == BUTTON_DANGER) {
            states.addState(new int[]{android.R.attr.state_focused},
                    shape(context, DANGER, DANGER, 1, 4));
            states.addState(new int[]{android.R.attr.state_pressed},
                    shape(context, DANGER, DANGER, 1, 4));
            states.addState(new int[]{}, shape(context, Color.TRANSPARENT, DANGER, 1, 4));
        } else if (kind == BUTTON_GHOST) {
            states.addState(new int[]{android.R.attr.state_focused},
                    shape(context, INK, INK, 1, 4));
            states.addState(new int[]{}, shape(context, Color.TRANSPARENT, Color.TRANSPARENT, 0, 4));
        } else {
            states.addState(new int[]{android.R.attr.state_focused},
                    shape(context, INK, INK, 1, 4));
            states.addState(new int[]{android.R.attr.state_pressed},
                    shape(context, INK, INK, 1, 4));
            states.addState(new int[]{}, shape(context, Color.TRANSPARENT, LINE_STRONG, 1, 4));
        }
        return states;
    }

    /** Color de texto asociado a {@link #buttonBackground}. */
    static ColorStateList buttonTextColor(int kind) {
        if (kind == BUTTON_PRIMARY) {
            return ColorStateList.valueOf(SIGNAL_INK);
        }
        if (kind == BUTTON_DANGER) {
            return stateColor(DANGER, 0xFF1A0907);
        }
        if (kind == BUTTON_GHOST) {
            return stateColor(INK_2, ROOM);
        }
        return stateColor(INK, ROOM);
    }

    /** Color de texto que invierte al enfocar la fila (o el propio control). */
    static ColorStateList stateColor(int rest, int focused) {
        return new ColorStateList(
                new int[][]{
                        {android.R.attr.state_focused},
                        {android.R.attr.state_pressed},
                        {}
                },
                new int[]{focused, focused, rest}
        );
    }

    /**
     * Aplica el cambio de color de una fila al ganar/perder foco. Llamar después de fijar
     * los colores de reposo; conserva esos colores como valor sin foco.
     */
    static void autoFocusColors(View row, int focusedColor, TextView... views) {
        final int[] rest = new int[views.length];
        for (int i = 0; i < views.length; i++) {
            rest[i] = views[i].getCurrentTextColor();
        }
        row.setOnFocusChangeListener((view, hasFocus) -> {
            for (int i = 0; i < views.length; i++) {
                views[i].setTextColor(hasFocus ? focusedColor : rest[i]);
            }
        });
    }
}

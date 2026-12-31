package cl.streambox.tv;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Tarjetas de la grilla 4 × 3 de la Biblioteca «Sala de proyección»: miniatura 16:9 con borde de
 * 1 dp, radio 6 dp, calidad y duración en píldoras oscuras, aviso «No compatible» si la TV no
 * declara el códec, raya de avance {@link TvUi#SIGNAL} y, debajo, título (blanco al enfocar) y
 * meta año · tamaño en Chivo Mono. El foco es marco crema (lo dibuja {@code MainActivity} con
 * {@link TvUi#ring}), crecimiento 3,5 % y subida 2 dp.
 */
final class VideoAdapter extends RecyclerView.Adapter<VideoAdapter.VideoHolder> {
    interface Listener {
        /** La tarjeta recibió el foco; {@code thumbFrame} es el marco para el marco crema. */
        void onTileFocused(VideoItem entry, View thumbFrame);

        /** OK sobre la tarjeta. */
        void onTileSelected(VideoItem entry);
    }

    /** Compatibilidad declarada por la TV: un video con códecs no soportados lleva «No compatible». */
    interface Compatibility {
        boolean isCompatible(VideoItem entry);
    }

    static final int CARD_WIDTH_DP = CardLayoutMath.CARD_WIDTH_DP;
    static final int THUMB_HEIGHT_DP = CardLayoutMath.THUMB_HEIGHT_DP;
    /** Crecimiento y subida de la tarjeta con foco; el marco de foco usa los mismos valores. */
    static final float FOCUS_SCALE = 1.035f;
    static final int FOCUS_LIFT_DP = 2;

    private final List<VideoItem> entries = new ArrayList<>();
    private final ThumbnailRepository thumbnails;
    private PlaybackResumeStore resume;
    private final Listener listener;
    private Compatibility compatibility;

    VideoAdapter(ThumbnailRepository thumbnails, PlaybackResumeStore resume, Listener listener) {
        this.thumbnails = thumbnails;
        this.resume = resume;
        this.listener = listener;
        setHasStableIds(true);
    }

    /** Cambia el almacén de avance (p. ej. al cambiar la retención en Opciones). */
    void setResume(PlaybackResumeStore store) {
        resume = store;
        notifyDataSetChanged();
    }

    /** Fija la comprobación de códecs que decide el aviso «No compatible». */
    void setCompatibility(Compatibility checker) {
        compatibility = checker;
        notifyDataSetChanged();
    }

    void submit(List<VideoItem> newEntries) {
        entries.clear();
        entries.addAll(newEntries);
        notifyDataSetChanged();
    }

    List<VideoItem> entries() {
        return entries;
    }

    void refresh() {
        notifyDataSetChanged();
    }

    @Override
    public long getItemId(int position) {
        return entries.get(position).stableKey().hashCode();
    }

    @NonNull
    @Override
    public VideoHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        Context context = parent.getContext();
        LinearLayout tile = new LinearLayout(context);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setFocusable(true);
        tile.setFocusableInTouchMode(false);
        tile.setClipChildren(false);
        tile.setLayoutParams(new RecyclerView.LayoutParams(
                dp(context, CARD_WIDTH_DP),
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        // Marco de la miniatura: borde de 1 dp LINE y radio 6 dp; el padding deja ver el borde
        // porque la imagen ocupa todo el interior y se recorta con el contorno redondeado.
        FrameLayout frame = new FrameLayout(context);
        frame.setBackground(TvUi.shape(context, TvUi.SURFACE, TvUi.LINE, 1, 6f));
        frame.setPadding(dp(context, 1), dp(context, 1), dp(context, 1), dp(context, 1));
        frame.setClipToOutline(true);
        frame.setLayoutParams(new LinearLayout.LayoutParams(
                dp(context, CARD_WIDTH_DP),
                dp(context, THUMB_HEIGHT_DP)
        ));

        ImageView thumb = new ImageView(context);
        thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(thumb, match());

        TextView none = TvUi.mono(context, "SIN MINIATURA", 8.3f, TvUi.INK_4, TvUi.W_MEDIUM);
        none.setLetterSpacing(0.18f);
        none.setGravity(Gravity.CENTER);
        none.setSingleLine(true);
        FrameLayout.LayoutParams noneParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
        );
        frame.addView(none, noneParams);

        TextView quality = TvUi.mono(context, "", 8.7f, TvUi.INK, TvUi.W_SEMIBOLD);
        quality.setAllCaps(true);
        quality.setSingleLine(true);
        quality.setLetterSpacing(0.04f);
        quality.setBackground(pill(context, 0xCC0D0F0E, Color.TRANSPARENT, 0));
        quality.setPadding(dp(context, 5), dp(context, 2), dp(context, 5), dp(context, 2));
        FrameLayout.LayoutParams qualityParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START
        );
        qualityParams.leftMargin = dp(context, 7);
        qualityParams.topMargin = dp(context, 7);
        frame.addView(quality, qualityParams);

        // «No compatible»: solo cuando la opción deja ver archivos que la TV no decodifica.
        TextView incompatible = TvUi.mono(context, "No compatible", 8.3f, TvUi.WARNING, TvUi.W_SEMIBOLD);
        incompatible.setSingleLine(true);
        incompatible.setBackground(pill(context, 0xE6151816, TvUi.WARNING, 1));
        incompatible.setPadding(dp(context, 5), dp(context, 2), dp(context, 5), dp(context, 2));
        FrameLayout.LayoutParams incompatibleParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END
        );
        incompatibleParams.rightMargin = dp(context, 7);
        incompatibleParams.topMargin = dp(context, 7);
        frame.addView(incompatible, incompatibleParams);

        TextView duration = TvUi.mono(context, "", 8.7f, TvUi.INK, TvUi.W_SEMIBOLD);
        duration.setSingleLine(true);
        duration.setBackground(pill(context, 0xCC0D0F0E, Color.TRANSPARENT, 0));
        duration.setPadding(dp(context, 5), dp(context, 2), dp(context, 5), dp(context, 2));
        FrameLayout.LayoutParams durationParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END
        );
        durationParams.rightMargin = dp(context, 7);
        durationParams.bottomMargin = dp(context, 7);
        frame.addView(duration, durationParams);

        View progressTrack = new View(context);
        progressTrack.setBackground(TvUi.shape(context, 0x59000000, Color.TRANSPARENT, 0, 1.5f));
        frame.addView(progressTrack, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                dp(context, 3),
                Gravity.BOTTOM
        ));
        View progress = new View(context);
        progress.setBackground(TvUi.shape(context, TvUi.SIGNAL, Color.TRANSPARENT, 0, 1.5f));
        frame.addView(progress, new FrameLayout.LayoutParams(0, dp(context, 3), Gravity.BOTTOM | Gravity.START));

        tile.addView(frame);

        // Título en una línea (16,7 sp) y meta año · tamaño (10,3 sp mono). Alto fijo de línea:
        // así las tres filas de la grilla miden lo que calcula CardLayoutMath y ninguna se corta.
        TextView name = TvUi.text(context, "", 16.7f, TvUi.INK_2, TvUi.W_BOLD, true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                dp(context, CARD_WIDTH_DP),
                dp(context, CardLayoutMath.NAME_LINE_DP)
        );
        nameParams.topMargin = dp(context, CardLayoutMath.NAME_TOP_DP);
        tile.addView(name, nameParams);

        TextView sub = TvUi.mono(context, "", 10.3f, TvUi.INK_3, TvUi.W_REGULAR);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                dp(context, CARD_WIDTH_DP),
                dp(context, CardLayoutMath.SIZE_LINE_DP)
        );
        subParams.topMargin = dp(context, CardLayoutMath.SIZE_TOP_DP);
        tile.addView(sub, subParams);

        return new VideoHolder(tile, frame, thumb, none, quality, incompatible, duration,
                progressTrack, progress, name, sub);
    }

    @Override
    public void onBindViewHolder(@NonNull VideoHolder holder, int position) {
        VideoItem entry = entries.get(position);
        Context context = holder.itemView.getContext();
        MediaInfo media = entry.getMedia();

        holder.name.setText(entry.getName());
        holder.name.setTextColor(TvUi.INK_2);
        holder.name.setTypeface(TvUi.sans(context, TvUi.W_BOLD));

        String quality = DlnaMediaFormat.qualityLabel(media.height());
        holder.quality.setText(quality);
        holder.quality.setVisibility(quality.isEmpty() ? View.GONE : View.VISIBLE);

        long durationMs = entry.getDurationMs();
        String duration = durationMs > 0L ? DlnaMediaFormat.duration(durationMs) : "";
        holder.duration.setText(duration);
        holder.duration.setVisibility(duration.isEmpty() ? View.GONE : View.VISIBLE);

        boolean compatible = compatibility == null || compatibility.isCompatible(entry);
        holder.incompatible.setVisibility(compatible ? View.GONE : View.VISIBLE);

        // Año extraído de dc:date y tamaño anunciado; si el modelo no los trae, no se inventan.
        String year = DlnaMediaFormat.year(media.date);
        String size = DlnaMediaFormat.size(media.sizeBytes);
        holder.sub.setText(DlnaMediaFormat.join(Arrays.asList(year, size), " · "));

        PlaybackResumeStore.ResumePoint point = resume == null
                ? null
                : resume.get(entry.stableKey(), System.currentTimeMillis());
        boolean hasProgress = point != null && point.durationMs > 0L;
        if (hasProgress) {
            int percent = DlnaMediaFormat.percent(point.positionMs, point.durationMs);
            int innerWidth = dp(context, CARD_WIDTH_DP) - 2 * dp(context, 1);
            FrameLayout.LayoutParams params =
                    (FrameLayout.LayoutParams) holder.progress.getLayoutParams();
            params.width = Math.round(innerWidth * percent / 100f);
            holder.progress.setLayoutParams(params);
        }
        holder.progress.setVisibility(hasProgress ? View.VISIBLE : View.GONE);
        holder.progressTrack.setVisibility(hasProgress ? View.VISIBLE : View.GONE);

        String token = entry.stableKey() + ":" + thumbnails.requestKey(entry);
        holder.thumb.setTag(token);
        holder.thumb.setImageDrawable(null);
        holder.thumb.setBackground(entry.getArtworkUri() == null ? TvUi.gradientFor(entry.getName()) : null);
        holder.none.setVisibility(View.VISIBLE);
        thumbnails.load(entry, (bitmap, ignoredSource) -> {
            if (!token.equals(holder.thumb.getTag())) return;
            holder.thumb.setImageBitmap(bitmap);
            holder.none.setVisibility(bitmap == null ? View.VISIBLE : View.GONE);
        });

        TvUi.clickable(holder.itemView, () -> listener.onTileSelected(entry));
        holder.itemView.setOnFocusChangeListener((view, focused) -> {
            holder.name.setTextColor(focused ? TvUi.INK : TvUi.INK_2);
            holder.name.setTypeface(TvUi.sans(context, focused ? TvUi.W_EXTRABOLD : TvUi.W_BOLD));
            view.setElevation(focused ? TvUi.dp(context, 3) : 0f);
            view.setPivotX(view.getWidth() / 2f);
            view.setPivotY(dp(context, THUMB_HEIGHT_DP));
            long travel = TvUi.reduceMotion(view.getContext()) ? 0L : 200L;
            view.animate()
                    .scaleX(focused ? FOCUS_SCALE : 1f)
                    .scaleY(focused ? FOCUS_SCALE : 1f)
                    .translationY(focused ? -dp(context, FOCUS_LIFT_DP) : 0f)
                    .setDuration(travel)
                    .setInterpolator(TvUi.SPRING)
                    .start();
            if (focused) listener.onTileFocused(entry, holder.thumbFrame);
        });
        // Una tarjeta con foco que se vuelve a enlazar sigue con su color, peso y tamaño de foco.
        boolean focused = holder.itemView.hasFocus();
        holder.name.setTextColor(focused ? TvUi.INK : TvUi.INK_2);
        holder.name.setTypeface(TvUi.sans(context, focused ? TvUi.W_EXTRABOLD : TvUi.W_BOLD));
    }

    /**
     * Repite el camino de foco de una tarjeta (título, escala, marco y video de fondo). Sirve al
     * restaurar el foco: si el marco se calculó antes del layout, así se vuelve a calcular.
     */
    static void replayFocus(View itemView) {
        if (itemView == null || !itemView.hasFocus()) return;
        View.OnFocusChangeListener listener = itemView.getOnFocusChangeListener();
        if (listener != null) listener.onFocusChange(itemView, true);
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    private static int dp(Context context, int value) {
        return TvUi.dp(context, value);
    }

    private static FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        );
    }

    /** Píldora oscura con borde opcional, esquinas de 3 dp y texto legible sobre imagen. */
    private static GradientDrawable pill(Context context, int fill, int stroke, int strokeWidthDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        if (strokeWidthDp > 0 && stroke != Color.TRANSPARENT) {
            drawable.setStroke(dp(context, strokeWidthDp), stroke);
        }
        drawable.setCornerRadius(dp(context, 3));
        return drawable;
    }

    static final class VideoHolder extends RecyclerView.ViewHolder {
        final FrameLayout thumbFrame;
        final ImageView thumb;
        final TextView none;
        final TextView quality;
        final TextView incompatible;
        final TextView duration;
        final View progressTrack;
        final View progress;
        final TextView name;
        final TextView sub;

        VideoHolder(
                @NonNull View itemView,
                FrameLayout thumbFrame,
                ImageView thumb,
                TextView none,
                TextView quality,
                TextView incompatible,
                TextView duration,
                View progressTrack,
                View progress,
                TextView name,
                TextView sub
        ) {
            super(itemView);
            this.thumbFrame = thumbFrame;
            this.thumb = thumb;
            this.none = none;
            this.quality = quality;
            this.incompatible = incompatible;
            this.duration = duration;
            this.progressTrack = progressTrack;
            this.progress = progress;
            this.name = name;
            this.sub = sub;
        }
    }
}

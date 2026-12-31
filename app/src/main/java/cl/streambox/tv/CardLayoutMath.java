package cl.streambox.tv;

/**
 * Geometría de la grilla de videos de la Biblioteca «Sala de proyección» (4 × 3, base 1280 × 720 dp):
 * 4 columnas de tarjetas de 231 dp, 12 dp entre columnas y 3 filas completas entre el héroe y la
 * HintBar. Todas las medidas son dp del diseño; {@link TvUi#dp} las escala.
 *
 * <p>La grilla arranca en x = 280 dp (margen 35 + rail 217 + gap 28) y su vista en x = 271 dp, con un
 * margen de {@link #GRID_SIDE_PAD_DP} a cada lado para que la tarjeta con foco crezca sin cortarse.
 * La vista mide 978 dp de ancho y 538 dp de alto: empieza en y = 147 dp y termina en y = 685 dp,
 * justo encima de la HintBar (33 dp), con la tercera fila completa y la cuarta fuera.
 *
 * <p>RecyclerView reparte el ancho en celdas iguales; los márgenes de cada celda llevan la
 * tarjeta a su posición exacta, con paso de columna (tarjeta más separación).
 */
final class CardLayoutMath {
    static final int GRID_COLUMNS = 4;
    static final int CARD_WIDTH_DP = 231;
    static final int COLUMN_GAP_DP = 12;
    /** Ancho de las tarjetas más su separación: 4 × 231 + 3 × 12 = 960 dp. */
    static final int GRID_WIDTH_DP = GRID_COLUMNS * CARD_WIDTH_DP + (GRID_COLUMNS - 1) * COLUMN_GAP_DP;

    /** Miniatura 16:9 de la tarjeta: 231 × 9 / 16, redondeado (130 dp). */
    static final int THUMB_HEIGHT_DP = thumbnailHeight(CARD_WIDTH_DP);
    /** Nombre bajo la miniatura: 5 dp de separación y una línea de 20 dp (16,7 sp). */
    static final int NAME_TOP_DP = 5;
    static final int NAME_LINE_DP = 20;
    /** Año y tamaño bajo el nombre: 1 dp de separación y una línea de 14 dp (10,3 sp mono). */
    static final int SIZE_TOP_DP = 1;
    static final int SIZE_LINE_DP = 14;
    /** Tarjeta completa: miniatura, nombre y meta. */
    static final int CARD_HEIGHT_DP = THUMB_HEIGHT_DP + NAME_TOP_DP + NAME_LINE_DP + SIZE_TOP_DP + SIZE_LINE_DP;
    /** Separación entre filas (de la tarjeta de arriba a la de abajo). */
    static final int ROW_GAP_DP = 7;
    /** Paso de una fila a la siguiente. */
    static final int ROW_STRIDE_DP = CARD_HEIGHT_DP + ROW_GAP_DP;

    /** La grilla empieza en x = 280 dp (rail 217 + gap 28 + margen 35) e y = 147 dp. */
    static final int GRID_LEFT_DP = 280;
    static final int GRID_TOP_DP = 147;
    static final int SCREEN_HEIGHT_DP = 720;
    /** Alturas del chasis ({@link TvChrome#TOPBAR_HEIGHT_DP} y {@link TvChrome#HINTBAR_HEIGHT_DP}). */
    static final int TOPBAR_HEIGHT_DP = 56;
    static final int HINTBAR_HEIGHT_DP = 33;
    /** Margen lateral y superior de la grilla para la tarjeta con foco (crece 3,5 %, sube 2 dp). */
    static final int GRID_SIDE_PAD_DP = 9;
    static final int GRID_TOP_PAD_DP = 7;
    /** Filas completas que caben: se ven las tres. */
    static final int VISIBLE_ROWS = 3;

    /** Ancho de la vista de la grilla: el de las tarjetas más el margen a cada lado. */
    static final int GRID_VIEW_WIDTH_DP = GRID_WIDTH_DP + 2 * GRID_SIDE_PAD_DP;
    /** Borde izquierdo de la vista de la grilla. */
    static final int GRID_VIEW_LEFT_DP = GRID_LEFT_DP - GRID_SIDE_PAD_DP;
    /** Alto de la vista: el padding superior y las tres filas, con la separación de cada una. */
    static final int GRID_VIEW_HEIGHT_DP = GRID_TOP_PAD_DP + VISIBLE_ROWS * ROW_STRIDE_DP;

    private CardLayoutMath() {
    }

    /** Alto de una miniatura 16:9 de {@code width} px (o dp): nunca menos de 1. */
    static int thumbnailHeight(int width) {
        return Math.max(1, Math.round(width * 9f / 16f));
    }

    /** Paso entre el inicio de una columna y el de la siguiente: tarjeta más separación. */
    static int columnPitchDp() {
        return CARD_WIDTH_DP + COLUMN_GAP_DP;
    }

    /** Ancho de la celda que RecyclerView asigna a cada columna. */
    static int cellWidthDp() {
        return GRID_WIDTH_DP / GRID_COLUMNS;
    }

    /** Margen izquierdo de la celda de {@code column}: lleva su tarjeta al paso de columna. */
    static int insetLeftDp(int column) {
        return column * (columnPitchDp() - cellWidthDp());
    }

    /** Margen derecho de la celda de {@code column}: lo que queda tras la tarjeta. */
    static int insetRightDp(int column) {
        return cellWidthDp() - CARD_WIDTH_DP - insetLeftDp(column);
    }

    /** Columna (0 a 3) de la posición {@code index} de la grilla, que llena fila a fila. */
    static int columnOf(int index) {
        return index % GRID_COLUMNS;
    }

    /** True si {@code index} (0, 4, 8…) ocupa la primera columna de la grilla. */
    static boolean isFirstColumn(int index) {
        return index >= 0 && columnOf(index) == 0;
    }
}

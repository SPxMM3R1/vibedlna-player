package cl.streambox.tv;

import java.util.ArrayList;
import java.util.List;

/**
 * Modelo puro de la pantalla Opciones: pestañas, filas (con su acción o su carácter meramente
 * informativo), etiquetas de los valores cíclicos y destinos de foco del D-pad. Sin Android,
 * para que la paridad con el diseño se pruebe en la JVM.
 */
final class OptionsModel {
    static final String[] TABS = {"Biblioteca", "Reproducción", "Servidores", "Acerca de"};

    static final int SAMPLE_PERCENT = 62;
    static final String SAMPLE_TITLE = "La marea baja";
    static final String SAMPLE_FROM = "1:12:08";
    static final String SAMPLE_TO = "1:56:04";

    static final String FALLBACK_SERVER = "Sin emisora";
    static final int RESUME_LIMIT = PlaybackResumeStore.MAX_ENTRIES;

    enum Kind { ACTION, SWITCH, INFO }

    enum Action {
        NONE,
        SORT,
        SHOW_UNPLAYABLE,
        CLEAR_THUMBNAILS,
        RETENTION,
        OPEN_AT_LAST,
        OPEN_SERVERS,
        CHECK_UPDATES
    }

    enum Icon { SORT, EYE_OFF, IMAGES, TRASH, HISTORY, SAVE, INFO, ANTENNA, REFRESH, SERVER }

    static final class Row {
        final Kind kind;
        final Action action;
        final Icon icon;
        final String label;
        final String hint;
        final String value;
        final boolean chevron;

        private Row(Kind kind, Action action, Icon icon, String label, String hint,
                    String value, boolean chevron) {
            this.kind = kind;
            this.action = action;
            this.icon = icon;
            this.label = label;
            this.hint = hint;
            this.value = value == null ? "" : value;
            this.chevron = chevron;
        }

        boolean focusable() {
            return kind != Kind.INFO;
        }
    }

    private OptionsModel() {
    }

    static int tabCount() {
        return TABS.length;
    }

    static int clampTab(int index) {
        return Math.max(0, Math.min(TABS.length - 1, index));
    }

    /** Siguiente pestaña con vuelta circular; -1 va a la izquierda y +1 a la derecha. */
    static int nextTab(int current, int delta) {
        int count = TABS.length;
        return ((current + delta) % count + count) % count;
    }

    static int nextSortOrder(int sortOrder) {
        int current = sortOrder >= 0 && sortOrder <= PlayerSettings.SORT_SIZE ? sortOrder : 0;
        return (current + 1) % 3;
    }

    static int nextRetention(int retention) {
        int current = retention >= 0 && retention <= PlayerSettings.RETENTION_FOREVER
                ? retention : 0;
        return (current + 1) % 3;
    }

    static String sortLabel(int order) {
        switch (order) {
            case PlayerSettings.SORT_RECENT:
                return "Más recientes";
            case PlayerSettings.SORT_SIZE:
                return "Tamaño";
            default:
                return "Por nombre";
        }
    }

    static String retentionLabel(int option) {
        switch (option) {
            case PlayerSettings.RETENTION_DAY:
                return "1 día";
            case PlayerSettings.RETENTION_FOREVER:
                return "Siempre";
            default:
                return "1 hora";
        }
    }

    /** «por 1 hora», «por 1 día» o «siempre», para la frase del panel lateral. */
    static String retentionPhrase(int option) {
        switch (option) {
            case PlayerSettings.RETENTION_DAY:
                return "por 1 día";
            case PlayerSettings.RETENTION_FOREVER:
                return "siempre";
            default:
                return "por 1 hora";
        }
    }

    static String openAtLabel(boolean openAtLast) {
        return openAtLast ? "El último servidor" : "Elegir cada vez";
    }

    static String serverDisplayName(String serverName) {
        String clean = serverName == null ? "" : serverName.trim();
        return clean.isEmpty() ? FALLBACK_SERVER : clean;
    }

    /** True si hay un nombre real de emisora; el marcador «Sin emisora» no cuenta como enlace. */
    static boolean hasServer(String serverName) {
        String clean = serverName == null ? "" : serverName.trim();
        return !clean.isEmpty() && !FALLBACK_SERVER.equalsIgnoreCase(clean);
    }

    /** Mismo formato que usaba la pantalla: KB enteros o el tamaño de {@link DlnaMediaFormat}. */
    static String sizeLabel(long bytes) {
        if (bytes <= 0L) return "0 KB";
        if (bytes < 1024L * 1024L) return Math.max(1L, bytes / 1024L) + " KB";
        return DlnaMediaFormat.size(bytes);
    }

    static String thumbnailsValue(long count, long bytes) {
        long safeCount = Math.max(0L, count);
        return safeCount + (safeCount == 1L ? " imagen" : " imágenes")
                + " · " + sizeLabel(bytes);
    }

    /** Texto del diálogo de borrado con recuento y tamaño reales; sin datos, omite el recuento. */
    static String clearThumbnailsMessage(long count, long bytes) {
        if (count <= 0L) {
            return "No hay miniaturas guardadas. El servidor las volverá a enviar cuando abras "
                    + "las carpetas; no se toca ninguna miniatura del PC.";
        }
        String images = count == 1L ? "1 imagen" : count + " imágenes";
        String size = bytes > 0L ? " (" + sizeLabel(bytes) + ")" : "";
        String verb = count == 1L ? "Se borrará" : "Se borrarán";
        return verb + " " + images + size + ". El servidor las volverá a enviar cuando abras "
                + "las carpetas; no se toca ninguna miniatura del PC.";
    }

    /** Las 13 filas de la pestaña: las 9 heredadas (2 informativas) más 4 informativas nuevas. */
    static List<Row> rows(int tab, int sortOrder, boolean showUnplayable, int retention,
                          boolean openAtLast, long thumbnailCount, long thumbnailBytes,
                          String version, String serverName) {
        List<Row> list = new ArrayList<>();
        switch (clampTab(tab)) {
            case 0:
                list.add(new Row(Kind.ACTION, Action.SORT, Icon.SORT,
                        "Orden de los videos",
                        "Por nombre · Más recientes · Tamaño; las carpetas van por nombre.",
                        sortLabel(sortOrder), true));
                list.add(new Row(Kind.SWITCH, Action.SHOW_UNPLAYABLE, Icon.EYE_OFF,
                        "Mostrar archivos que la TV no puede abrir",
                        "Oculta los códecs que esta TV no decodifica, como DTS o MPEG-2.",
                        "", false));
                list.add(new Row(Kind.INFO, Action.NONE, Icon.IMAGES,
                        "Miniaturas",
                        "Solo se ven las que el servidor anuncia; esta app no las genera.",
                        "Las del servidor", false));
                list.add(new Row(Kind.ACTION, Action.CLEAR_THUMBNAILS, Icon.TRASH,
                        "Borrar miniaturas guardadas",
                        "Se vuelven a recibir del servidor al abrir las carpetas.",
                        thumbnailsValue(thumbnailCount, thumbnailBytes), true));
                break;
            case 1:
                list.add(new Row(Kind.ACTION, Action.RETENTION, Icon.HISTORY,
                        "Recordar dónde quedaste",
                        "1 hora · 1 día · Siempre. El punto se guarda cada 10 segundos y al pausar.",
                        retentionLabel(retention), true));
                list.add(new Row(Kind.INFO, Action.NONE, Icon.SAVE,
                        "Máximo guardado",
                        "En «Siempre» se conservan los " + RESUME_LIMIT
                                + " videos más recientes. Al terminar uno se borra su avance.",
                        RESUME_LIMIT + " videos", false));
                list.add(new Row(Kind.INFO, Action.NONE, Icon.INFO,
                        "Al terminar un video",
                        "El avance se borra y se pasa al siguiente video de la carpeta si lo hay.",
                        "Siguiente", false));
                break;
            case 2:
                list.add(new Row(Kind.ACTION, Action.OPEN_AT_LAST, Icon.ANTENNA,
                        "Abrir en",
                        "Si el último servidor es el único en línea, entra directo a su biblioteca.",
                        openAtLabel(openAtLast), true));
                list.add(new Row(Kind.ACTION, Action.OPEN_SERVERS, Icon.REFRESH,
                        "Cambiar de servidor",
                        "Vuelve a buscar las emisoras disponibles en la red local.",
                        "", true));
                list.add(new Row(Kind.INFO, Action.NONE, Icon.ANTENNA,
                        "Emisora actual",
                        "Se reconoce por su UDN; el nombre puede cambiar sin perder el avance.",
                        serverDisplayName(serverName), false));
                break;
            default: {
                String cleanVersion = version == null ? "" : version.trim();
                String versionLabel = cleanVersion.isEmpty()
                        ? "VibeDLNA Player" : "VibeDLNA Player " + cleanVersion;
                list.add(new Row(Kind.INFO, Action.NONE, Icon.INFO,
                        versionLabel,
                        "Versión instalada en esta TV; se busca actualización al abrir.",
                        "Receptor", false));
                list.add(new Row(Kind.ACTION, Action.CHECK_UPDATES, Icon.REFRESH,
                        "Buscar actualización",
                        "Consulta la última versión publicada en GitHub.",
                        "", true));
                list.add(new Row(Kind.INFO, Action.NONE, Icon.SERVER,
                        "Base del Player",
                        "Identidad del reproductor en el User-Agent; la TV reconoce el enlace "
                                + "por su UDN.",
                        "jUPnP · Media3", false));
                break;
            }
        }
        return list;
    }

    /** Índice de la primera fila enfocable, o -1 si no hay ninguna. */
    static int firstFocusableRow(List<Row> rows) {
        if (rows == null) return -1;
        for (int index = 0; index < rows.size(); index++) {
            if (rows.get(index).focusable()) return index;
        }
        return -1;
    }

    /**
     * Fila enfocable anterior ({@code direction < 0}) o siguiente ({@code direction > 0})
     * saltando las informativas. Devuelve -1 si no hay destino: el llamador decide si -1 al
     * subir significa «pestaña activa» o si al bajar significa «quedarse en la última fila».
     */
    static int rowFocus(List<Row> rows, int from, int direction) {
        if (rows == null || direction == 0) return -1;
        int step = direction < 0 ? -1 : 1;
        for (int index = from + step; index >= 0 && index < rows.size(); index += step) {
            if (rows.get(index).focusable()) return index;
        }
        return -1;
    }
}

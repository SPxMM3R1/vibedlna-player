package cl.streambox.tv;

import java.util.Locale;

/**
 * Estado y copia de la Biblioteca (puro, sin Android, para probarlo en la JVM).
 *
 * <p>Decide qué estado muestra la Biblioteca (carga, selector de raíz, contenido, vacío, todos
 * ocultos o error), los textos de cada estado y la ruta de la TopBar. La decisión del selector de
 * raíz es deliberada: con una o varias carpetas raíz se muestran fichas grandes y se entra con OK
 * (así «‹ Inicio» siempre tiene destino y la jerarquía es predecible); con cero carpetas raíz se
 * abre directamente el contenedor raíz para ver sus videos, sin ficha intermedia.</p>
 */
final class LibraryUiState {
    enum Mode { LOADING, ROOT_PICKER, CONTENT, EMPTY, ALL_HIDDEN, ERROR }

    static final String ACTION_REREAD = "Volver a leer";
    static final String INCOMPLETE_NOTICE = "Lectura incompleta · Faltan algunos elementos";

    private LibraryUiState() {
    }

    /** Con 1 o N carpetas raíz se muestra el selector de fichas; con 0 se abre el contenedor raíz. */
    static boolean usesRootPicker(int rootFolderCount) {
        return usesRootPicker(rootFolderCount, 0);
    }

    /**
     * Si la raíz tiene videos directos además de carpetas, se abre el contenedor raíz con las
     * carpetas en el rail: así esos videos siguen siendo alcanzables y no solo se cuentan.
     */
    static boolean usesRootPicker(int rootFolderCount, int rootDirectVideoCount) {
        return rootFolderCount > 0 && rootDirectVideoCount <= 0;
    }

    /** Videos que la opción «Mostrar archivos que la TV no puede abrir» mantiene ocultos. */
    static int hiddenCount(int rawVideoEntries, int visibleVideos) {
        return Math.max(0, rawVideoEntries - Math.max(0, visibleVideos));
    }

    /** Estado visible de la Biblioteca según sus banderas y conteos. */
    static Mode mode(boolean loading, boolean rootPicker, boolean failed,
                     int visibleVideos, int hiddenVideos) {
        if (loading) return Mode.LOADING;
        if (rootPicker) return Mode.ROOT_PICKER;
        if (failed) return Mode.ERROR;
        if (visibleVideos <= 0) return hiddenVideos > 0 ? Mode.ALL_HIDDEN : Mode.EMPTY;
        return Mode.CONTENT;
    }

    /** «1 ARCHIVO OCULTO» / «N ARCHIVOS OCULTOS»; vacío si no hay ocultos. */
    static String hiddenLabel(int hidden) {
        if (hidden <= 0) return "";
        return hidden == 1 ? "1 ARCHIVO OCULTO" : hidden + " ARCHIVOS OCULTOS";
    }

    /** Titular del panel de vacío/error; vacío para los estados con grilla. */
    static String emptyTitle(Mode mode) {
        switch (mode) {
            case ERROR:
                return "No se pudo leer la carpeta.";
            case ALL_HIDDEN:
                return "Todos los archivos están ocultos.";
            case EMPTY:
                return "Esta carpeta no tiene videos.";
            default:
                return "";
        }
    }

    /** Explicación del panel de vacío/error. */
    static String emptyDescription(Mode mode) {
        switch (mode) {
            case ERROR:
                return "El servidor no respondió. Comprueba que el PC siga encendido y vuelve a intentarlo.";
            case ALL_HIDDEN:
                return "Activa «Mostrar archivos que la TV no puede abrir» en Opciones para verlos.";
            case EMPTY:
                return "Prueba con otra carpeta o vuelve a leerla desde el menú.";
            default:
                return "";
        }
    }

    /** Orden de los videos como lo nombra la interfaz (mismo criterio que Opciones). */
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

    static String sortLabelUpper(int order) {
        return sortLabel(order).toUpperCase(new Locale("es"));
    }

    /** Ruta de la TopBar en el selector de raíz. */
    static String rootContext() {
        return "Biblioteca / inicio";
    }

    /** Ruta de la TopBar en una carpeta; la raíz (id «0») se muestra como «inicio». */
    static String folderContext(String folderId, String folderName) {
        if (folderId == null || folderId.isBlank()
                || BrowseStack.ROOT_ID.equals(folderId)
                || folderName == null || folderName.isBlank()) {
            return rootContext();
        }
        return "Biblioteca / " + folderName;
    }

    /** Ruta de la TopBar en Detalle. */
    static String detailContext(String folderId, String folderName) {
        if (folderId == null || folderId.isBlank()
                || BrowseStack.ROOT_ID.equals(folderId)
                || folderName == null || folderName.isBlank()) {
            return "Biblioteca / inicio / Detalle";
        }
        return "Biblioteca / " + folderName + " / Detalle";
    }

    /** Sobrecreja del selector de raíz: «INICIO · 2 CARPETAS». */
    static String rootEyebrow(int rootFolders) {
        return "INICIO · " + rootFolders + (rootFolders == 1 ? " CARPETA" : " CARPETAS");
    }

    /** Leyenda del número del selector de raíz. */
    static String rootStats(int rootFolders) {
        return rootFolders == 1 ? "carpeta raíz" : "carpetas raíz";
    }

    /** Explicación del selector de raíz. */
    static String rootDescription(int rootFolders) {
        return rootFolders == 1
                ? "La biblioteca del servidor tiene una carpeta."
                : "La biblioteca del servidor está organizada en carpetas.";
    }

    /** Contador de ocultos junto a «CARTELERA»; vacío si no hay. */
    static String libraryCountLabel(int visibleVideos) {
        return visibleVideos == 1 ? "1 VIDEO" : visibleVideos + " VIDEOS";
    }
}

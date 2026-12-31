package cl.streambox.tv;

/**
 * Reglas puras del OSD del reproductor: cuándo se autooculta, qué hace Atrás en cada nivel y
 * qué controles tienen sentido según el estado. Sin dependencias de Android para probarlas
 * en JVM.
 */
final class OsdPolicy {
    /** Acción de Atrás según el nivel activo. */
    enum BackAction {
        CLOSE_TRACKS,
        HIDE_OSD,
        EXIT
    }

    private OsdPolicy() {
    }

    /**
     * El OSD se autooculta solo mientras el video avanza, sin panel de pistas y sin error.
     * En pausa el reproductor deja de estar «playing», así que el OSD se queda.
     */
    static boolean shouldAutoHide(boolean playing, boolean trackPanelOpen, boolean errorActive) {
        return playing && !trackPanelOpen && !errorActive;
    }

    /**
     * Atrás respeta la jerarquía pistas → OSD → salir. En error el OSD es el bloque de error
     * (siempre visible) y Atrás sale directamente, como anuncia la ayuda «Volver a la
     * biblioteca».
     */
    static BackAction backAction(boolean trackPanelOpen, boolean osdVisible, boolean errorActive) {
        if (errorActive) return BackAction.EXIT;
        if (trackPanelOpen) return BackAction.CLOSE_TRACKS;
        if (osdVisible) return BackAction.HIDE_OSD;
        return BackAction.EXIT;
    }

    /** El panel de pistas no se abre mientras hay un error de reproducción. */
    static boolean canOpenTracks(boolean errorActive) {
        return !errorActive;
    }

    /** La insignia «EN PAUSA» solo tiene sentido fuera del error (que sustituye la línea de tiempo). */
    static boolean showsPausedBadge(boolean playing, boolean errorActive) {
        return !playing && !errorActive;
    }
}

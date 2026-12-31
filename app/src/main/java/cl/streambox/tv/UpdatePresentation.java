package cl.streambox.tv;

import java.util.Locale;

/**
 * Presentación pura del diálogo de actualización: qué dice cada fase, qué acciones se pueden
 * pulsar y dónde debe caer el foco inicial. No conoce Android ni recursos; {@link AppUpdater} la
 * traduce a vistas y conserva toda la lógica de descarga y verificación.
 */
final class UpdatePresentation {
    enum Phase { AVAILABLE, DOWNLOADING, VERIFYING, ERROR }

    /** Origen de un fallo, para explicar el error con honestidad. */
    enum Failure { DOWNLOAD, VERIFY, INSTALL }

    /** Única acción que recibe foco inicial: el botón principal (instalar o reintentar). */
    enum FocusTarget { NONE, INSTALL }

    static final float DIALOG_WIDTH_DP = 467f;

    private static final String[] AVAILABLE_NOTES = {
            "El Player comprobará el paquete, la versión y la firma antes de instalar.",
            "La descarga se hace desde GitHub y el instalador de Android pide confirmación.",
            "Si algo falla, la versión instalada no se modifica."
    };

    private UpdatePresentation() {
    }

    static boolean isProgress(Phase phase) {
        return phase == Phase.DOWNLOADING || phase == Phase.VERIFYING;
    }

    /** Las notas solo se muestran cuando ya hay una actualización que ofrecer. */
    static boolean notesVisible(Phase phase) {
        return phase == Phase.AVAILABLE;
    }

    /** La barra pulsa (indeterminada) al comprobar; en descarga muestra porcentaje si se conoce. */
    static boolean pulseProgress(Phase phase) {
        return phase == Phase.VERIFYING;
    }

    static boolean actionsEnabled(Phase phase) {
        return phase != null && !isProgress(phase);
    }

    /**
     * Foco inicial: «Instalar actualización» cuando hay oferta (como hasta ahora) y «Reintentar»
     * en error. Mientras descarga o comprueba, las acciones están deshabilitadas y no hay foco.
     */
    static FocusTarget initialFocus(Phase phase) {
        return phase == Phase.AVAILABLE || phase == Phase.ERROR
                ? FocusTarget.INSTALL
                : FocusTarget.NONE;
    }

    static String overline(Phase phase) {
        if (phase == null) return "";
        switch (phase) {
            case AVAILABLE:
                return "Actualización disponible";
            case DOWNLOADING:
                return "Descargando actualización";
            case VERIFYING:
                return "Comprobando actualización";
            default:
                return "Actualización no completada";
        }
    }

    /**
     * Descripción de las fases normales. {@code currentVersion} solo se usa en «disponible»;
     * en error se usa {@link #errorDescription(Failure, String)} o el mensaje de permiso.
     */
    static String description(Phase phase, String currentVersion) {
        if (phase == null) return "";
        switch (phase) {
            case AVAILABLE: {
                String current = currentVersion == null ? "" : currentVersion.trim();
                return "Hay una versión nueva publicada en GitHub."
                        + (current.isEmpty() ? "" : " Tienes la " + current + ";")
                        + " Tus ajustes y tu avance se conservan.";
            }
            case DOWNLOADING:
                return "El APK se descarga desde GitHub. Al terminar se comprobarán el paquete, "
                        + "la versión y la firma antes de instalar. No cierres la app mientras tanto.";
            case VERIFYING:
                return "La descarga terminó. El Player comprueba que el APK es de VibeDLNA Player, "
                        + "que la versión es mayor y que la firma coincide con la instalada.";
            default:
                return "";
        }
    }

    /**
     * Explicación de un fallo real, con el detalle técnico de {@code shortMessage}. No se
     * muestra en el prototipo: aquí los errores dicen qué pudo pasar y qué no se ha tocado.
     */
    static String errorDescription(Failure failure, String detail) {
        String base;
        if (failure == Failure.VERIFY) {
            base = "No se pudo verificar la actualización descargada. Comprueba que procede de "
                    + "la versión publicada en GitHub y vuelve a intentarlo. No se ha modificado "
                    + "la versión instalada.";
        } else if (failure == Failure.INSTALL) {
            base = "No se pudo iniciar el instalador de Android. Comprueba que el sistema permite "
                    + "instalar aplicaciones y vuelve a intentarlo. No se ha modificado la versión "
                    + "instalada.";
        } else {
            base = "No se pudo descargar la actualización. Comprueba que la TV tenga conexión a "
                    + "Internet y vuelve a intentarlo. No se ha modificado la versión instalada.";
        }
        String clean = detail == null ? "" : detail.trim();
        return clean.isEmpty() ? base : base + "\n\nDetalle: " + clean;
    }

    static String installLabel(Phase phase) {
        return phase == Phase.ERROR ? "Reintentar" : "Instalar actualización";
    }

    static String laterLabel() {
        return "Más tarde";
    }

    static String foot(Phase phase) {
        if (phase == null) return "";
        switch (phase) {
            case AVAILABLE:
                return "La instalación la confirma el instalador de Android.";
            case DOWNLOADING:
                return "El instalador de Android pedirá confirmación al terminar.";
            case VERIFYING:
                return "Dura unos segundos; después se abre el instalador de Android.";
            default:
                return "No se ha modificado la versión instalada.";
        }
    }

    static String[] availableNotes() {
        return AVAILABLE_NOTES.clone();
    }

    static String verifyingLeft() {
        return "Verificando paquete y firma…";
    }

    static String verifyingRight() {
        return "Por favor, espera";
    }

    static String downloadingUnknownSize() {
        return "Tamaño desconocido";
    }

    static int clampPercent(int percent) {
        return Math.max(0, Math.min(100, percent));
    }

    static String percentLabel(int percent) {
        return clampPercent(percent) + " %";
    }

    /**
     * «14,2 MB de 22,1 MB». Vacío si el tamaño total es desconocido; la UI usa entonces
     * {@link #downloadingUnknownSize()} y el porcentaje cuando llegue.
     */
    static String downloadMeta(long downloadedBytes, long totalBytes) {
        if (totalBytes <= 0L) return "";
        long shown = Math.max(0L, Math.min(downloadedBytes, totalBytes));
        return sizeLabel(shown) + " de " + sizeLabel(totalBytes);
    }

    /** Tamaño de un APK con coma decimal: «512 KB», «14,2 MB», «1,1 GB». */
    static String sizeLabel(long bytes) {
        if (bytes <= 0L) return "0 KB";
        if (bytes < 1024L * 1024L) {
            return Math.max(1L, Math.round(bytes / 1024d)) + " KB";
        }
        double megabytes = bytes / (1024d * 1024d);
        if (megabytes >= 1024d) return oneDecimal(megabytes / 1024d) + " GB";
        return oneDecimal(megabytes) + " MB";
    }

    private static String oneDecimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value).replace('.', ',');
    }
}

package cl.streambox.tv;

/**
 * Texto del estado de error de reproducción: causa legible y explicación con la acción
 * recomendada. La lógica es pura para probarla en JVM; el código técnico queda en el log.
 */
final class PlaybackErrorPresentation {
    /** Explicación común: qué comprobar y qué puede hacer quien mira la TV. */
    static final String HINT = "Comprueba que el PC siga encendido y que el archivo esté en la "
            + "carpeta. Puedes reintentar o volver a la biblioteca.";

    final String title;
    final String detail;

    PlaybackErrorPresentation(String title, String detail) {
        this.title = title == null ? "" : title;
        this.detail = detail == null ? "" : detail;
    }

    /** Arma el bloque de error a partir del código de Media3 y del estado HTTP (o -1). */
    static PlaybackErrorPresentation of(String errorCodeName, int httpStatus) {
        return new PlaybackErrorPresentation(
                PlaybackUiFormatter.playbackErrorMessage(errorCodeName, httpStatus),
                HINT
        );
    }
}

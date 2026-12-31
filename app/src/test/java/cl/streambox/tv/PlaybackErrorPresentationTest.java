package cl.streambox.tv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class PlaybackErrorPresentationTest {
    @Test
    public void missingFilePairsFriendlyTitleWithActionableHint() {
        PlaybackErrorPresentation error = PlaybackErrorPresentation.of(
                "ERROR_CODE_IO_FILE_NOT_FOUND", -1);
        assertEquals("El archivo ya no está en el PC.", error.title);
        assertEquals(PlaybackErrorPresentation.HINT, error.detail);
        assertTrue(error.detail.contains("Comprueba que el PC siga encendido"));
        assertTrue(error.detail.contains("el archivo esté en la carpeta"));
        assertTrue(error.detail.contains("reintentar"));
        assertTrue(error.detail.contains("volver a la biblioteca"));
    }

    @Test
    public void httpStatusesChooseTheCause() {
        assertEquals("El archivo ya no está en el PC.",
                PlaybackErrorPresentation.of("ERROR_CODE_IO_BAD_HTTP_STATUS", 404).title);
        assertEquals("El PC no permite abrir este archivo.",
                PlaybackErrorPresentation.of("ERROR_CODE_IO_BAD_HTTP_STATUS", 403).title);
        assertEquals("No se pudo conectar con el PC.",
                PlaybackErrorPresentation.of("ERROR_CODE_IO_BAD_HTTP_STATUS", 500).title);
    }

    @Test
    public void networkParsingDecoderAndGenericKeepTheirCause() {
        assertEquals("No se pudo conectar con el PC.",
                PlaybackErrorPresentation.of("ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT", -1).title);
        assertEquals("Este archivo está dañado o incompleto.",
                PlaybackErrorPresentation.of("ERROR_CODE_PARSING_CONTAINER_MALFORMED", -1).title);
        assertEquals("La TV no puede reproducir este formato.",
                PlaybackErrorPresentation.of("ERROR_CODE_DECODER_INIT_FAILED", -1).title);
        assertEquals("No se pudo reproducir este video.",
                PlaybackErrorPresentation.of("ERROR_CODE_UNSPECIFIED", -1).title);
    }

    @Test
    public void everyErrorCarriesTheSameActionableHint() {
        for (String code : new String[]{
                "ERROR_CODE_IO_FILE_NOT_FOUND",
                "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED",
                "ERROR_CODE_PARSING_CONTAINER_MALFORMED",
                "ERROR_CODE_DECODER_INIT_FAILED",
                null
        }) {
            PlaybackErrorPresentation error = PlaybackErrorPresentation.of(code, -1);
            assertEquals(PlaybackErrorPresentation.HINT, error.detail);
        }
    }
}

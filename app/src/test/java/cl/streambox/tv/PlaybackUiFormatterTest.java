package cl.streambox.tv;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Locale;
import java.util.TimeZone;

public final class PlaybackUiFormatterTest {
    @Test
    public void keepsAccumulatedMinutesForLongVideos() {
        assertEquals("75:20", PlaybackUiFormatter.elapsed(4_520_000L));
        assertEquals(
                "75:20 / 102:10",
                PlaybackUiFormatter.positionAndDuration(4_520_000L, 6_130_000L)
        );
    }

    @Test
    public void calculatesWallClockEndingTime() {
        Locale locale = Locale.forLanguageTag("es-CL");
        TimeZone previous = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            assertEquals(
                    "Terminar\u00e1 a las 22:30",
                    PlaybackUiFormatter.endingAt(
                            21L * 3_600_000L,
                            0L,
                            90L * 60_000L,
                            locale
                    )
            );
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    @Test
    public void usesFriendlyCodecNames() {
        assertEquals("H.264", PlaybackUiFormatter.friendlyCodec("video/avc", "avc1.640028"));
        assertEquals("H.265", PlaybackUiFormatter.friendlyCodec("video/hevc", "hvc1"));
        assertEquals("AAC", PlaybackUiFormatter.friendlyCodec("audio/mp4a-latm", "mp4a.40.2"));
        assertEquals("E-AC-3", PlaybackUiFormatter.friendlyCodec("audio/eac3", null));
    }

    @Test
    public void undeterminedOrEmptyAudioLanguageIsOriginal() {
        assertEquals("Original", PlaybackUiFormatter.audioLanguage("und"));
        assertEquals("Original", PlaybackUiFormatter.audioLanguage("UND"));
        assertEquals("Original", PlaybackUiFormatter.audioLanguage(""));
        assertEquals("Original", PlaybackUiFormatter.audioLanguage("   "));
        assertEquals("Original", PlaybackUiFormatter.audioLanguage(null));
        assertEquals("Español", PlaybackUiFormatter.audioLanguage("spa"));
        assertEquals("Español", PlaybackUiFormatter.audioLanguage("es-419"));
        assertEquals("XYZ", PlaybackUiFormatter.audioLanguage("xyz"));
    }

    @Test
    public void audioChannelsUseWordsForMonoAndStereo() {
        assertEquals("Mono", PlaybackUiFormatter.audioChannels(1));
        assertEquals("Estéreo", PlaybackUiFormatter.audioChannels(2));
        assertEquals("5.1", PlaybackUiFormatter.audioChannels(6));
        assertEquals("7.1", PlaybackUiFormatter.audioChannels(8));
        assertEquals("3 ch", PlaybackUiFormatter.audioChannels(3));
        assertEquals("", PlaybackUiFormatter.audioChannels(0));
    }

    @Test
    public void networkAndHttpErrorsSayTheConnectionFailed() {
        String connection = "No se pudo conectar con el PC.";
        assertEquals(connection, PlaybackUiFormatter.playbackErrorMessage(
                "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED", -1));
        assertEquals(connection, PlaybackUiFormatter.playbackErrorMessage(
                "ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT", -1));
        assertEquals(connection, PlaybackUiFormatter.playbackErrorMessage(
                "ERROR_CODE_IO_BAD_HTTP_STATUS", 500));
    }

    @Test
    public void missingFileSaysTheFileIsGone() {
        String gone = "El archivo ya no está en el PC.";
        assertEquals(gone, PlaybackUiFormatter.playbackErrorMessage(
                "ERROR_CODE_IO_FILE_NOT_FOUND", -1));
        assertEquals(gone, PlaybackUiFormatter.playbackErrorMessage(
                "ERROR_CODE_IO_BAD_HTTP_STATUS", 404));
    }

    @Test
    public void forbiddenResponsesSayThePcDeniesAccess() {
        String denied = "El PC no permite abrir este archivo.";
        assertEquals(denied, PlaybackUiFormatter.playbackErrorMessage(
                "ERROR_CODE_IO_BAD_HTTP_STATUS", 401));
        assertEquals(denied, PlaybackUiFormatter.playbackErrorMessage(
                "ERROR_CODE_IO_BAD_HTTP_STATUS", 403));
    }

    @Test
    public void parsingErrorsSayTheFileIsDamaged() {
        assertEquals("Este archivo está dañado o incompleto.",
                PlaybackUiFormatter.playbackErrorMessage(
                        "ERROR_CODE_PARSING_CONTAINER_MALFORMED", -1));
    }

    @Test
    public void decoderErrorsSayTheFormatIsNotSupported() {
        String format = "La TV no puede reproducir este formato.";
        assertEquals(format, PlaybackUiFormatter.playbackErrorMessage(
                "ERROR_CODE_DECODER_INIT_FAILED", -1));
        assertEquals(format, PlaybackUiFormatter.playbackErrorMessage(
                "ERROR_CODE_DECODING_FORMAT_UNSUPPORTED", -1));
    }

    @Test
    public void anyOtherErrorGetsTheGenericMessage() {
        String generic = "No se pudo reproducir este video.";
        assertEquals(generic, PlaybackUiFormatter.playbackErrorMessage(
                "ERROR_CODE_UNSPECIFIED", -1));
        assertEquals(generic, PlaybackUiFormatter.playbackErrorMessage(null, -1));
    }

    @Test
    public void audioTrackLabelJoinsLanguageCodecAndChannels() {
        assertEquals("Original · AAC · Estéreo",
                PlaybackUiFormatter.audioTrackLabel("und", "AAC", 2));
        assertEquals("Español · E-AC-3 · 5.1",
                PlaybackUiFormatter.audioTrackLabel("spa", "E-AC-3", 6));
        assertEquals("Original · Mono",
                PlaybackUiFormatter.audioTrackLabel(null, "—", 1));
    }

    @Test
    public void timeLineShowsPositionDurationRemainingAndPause() {
        assertEquals("0:42 / 1:30 · Quedan 48 s · En pausa",
                PlaybackUiFormatter.timeLine(42_000L, 90_000L, false));
        assertEquals("0:00 / 48:00 · Quedan 48 min",
                PlaybackUiFormatter.timeLine(0L, 2_880_000L, true));
    }

    @Test
    public void timeLineWithoutDurationShowsOnlyPosition() {
        assertEquals("0:42", PlaybackUiFormatter.timeLine(42_000L, 0L, true));
        assertEquals("0:42 · En pausa", PlaybackUiFormatter.timeLine(42_000L, 0L, false));
    }

    @Test
    public void timeLineClampsPositionPastTheEnd() {
        assertEquals("1:30 / 1:30 · Quedan 0 s",
                PlaybackUiFormatter.timeLine(120_000L, 90_000L, true));
    }

    @Test
    public void helpLineSaysPauseOrPlayWithOkCapitalized() {
        assertEquals("◀ ▶ 10 s · ▲ Audio y subtítulos · OK Pausa",
                PlaybackUiFormatter.helpLine(true));
        assertEquals("◀ ▶ 10 s · ▲ Audio y subtítulos · OK Reproducir",
                PlaybackUiFormatter.helpLine(false));
    }

    @Test
    public void fromLineJoinsServerAndHost() {
        assertEquals("Desde VibeDLNA Prueba · 192.168.3.4",
                PlaybackUiFormatter.fromLine("VibeDLNA Prueba", "192.168.3.4"));
        assertEquals("Desde VibeDLNA Prueba", PlaybackUiFormatter.fromLine("VibeDLNA Prueba", ""));
        assertEquals("", PlaybackUiFormatter.fromLine("", ""));
    }

    @Test
    public void languageNamesAreSpanishWhenKnownAndCodeOtherwise() {
        assertEquals("Inglés", PlaybackUiFormatter.languageName("eng"));
        assertEquals("Francés", PlaybackUiFormatter.languageName("fre"));
        assertEquals("Alemán", PlaybackUiFormatter.languageName("de"));
        assertEquals("Español", PlaybackUiFormatter.languageName("ES"));
        assertEquals("Francés", PlaybackUiFormatter.languageName("fra-CA"));
        assertEquals("QAA", PlaybackUiFormatter.languageName("qaa"));
        assertEquals("", PlaybackUiFormatter.languageName(""));
        assertEquals("", PlaybackUiFormatter.languageName(null));
    }

    @Test
    public void audioChannelWordsMatchTheTrackLabel() {
        assertEquals("Mono", PlaybackUiFormatter.audioChannels(1));
        assertEquals("Estéreo", PlaybackUiFormatter.audioChannels(2));
        assertEquals("Original · AAC · Estéreo",
                PlaybackUiFormatter.audioTrackLabel("und", "AAC", 2));
    }

    @Test
    public void playPauseLabelFollowsThePlaybackState() {
        assertEquals("Pausa", PlaybackUiFormatter.playPauseLabel(true));
        assertEquals("Reproducir", PlaybackUiFormatter.playPauseLabel(false));
    }

    @Test
    public void contextLineJoinsServerAndFolderWithSlash() {
        assertEquals("VibeDLNA Prueba / Películas",
                PlaybackUiFormatter.contextLine("VibeDLNA Prueba", "Películas"));
        assertEquals("Películas", PlaybackUiFormatter.contextLine("", "Películas"));
        assertEquals("VibeDLNA Prueba", PlaybackUiFormatter.contextLine(" VibeDLNA Prueba ", null));
        assertEquals("", PlaybackUiFormatter.contextLine("  ", ""));
    }

    @Test
    public void remainingLineShowsWhatIsLeftAndIsEmptyWithoutDuration() {
        assertEquals("Quedan 48 s", PlaybackUiFormatter.remainingLine(42_000L, 90_000L));
        assertEquals("Quedan 48 min", PlaybackUiFormatter.remainingLine(0L, 2_880_000L));
        assertEquals("Quedan 0 s", PlaybackUiFormatter.remainingLine(120_000L, 90_000L));
        assertEquals("", PlaybackUiFormatter.remainingLine(42_000L, 0L));
        assertEquals("", PlaybackUiFormatter.remainingLine(42_000L, -1L));
    }

    @Test
    public void trackCountLabelUsesSingularAndPlural() {
        assertEquals("0 pistas", PlaybackUiFormatter.trackCountLabel(0));
        assertEquals("1 pista", PlaybackUiFormatter.trackCountLabel(1));
        assertEquals("3 pistas", PlaybackUiFormatter.trackCountLabel(3));
    }

    @Test
    public void audioTrackSplitsNameAndDetailForColumns() {
        assertEquals("Español", PlaybackUiFormatter.audioTrackName("spa"));
        assertEquals("Original", PlaybackUiFormatter.audioTrackName("und"));
        assertEquals("E-AC-3 · 5.1", PlaybackUiFormatter.audioTrackDetail("E-AC-3", 6));
        assertEquals("AAC · Estéreo", PlaybackUiFormatter.audioTrackDetail("AAC", 2));
        assertEquals("Mono", PlaybackUiFormatter.audioTrackDetail("—", 1));
        assertEquals("", PlaybackUiFormatter.audioTrackDetail("—", 0));
    }

    @Test
    public void subtitleTrackSplitsNameAndDetailForColumns() {
        assertEquals("Español", PlaybackUiFormatter.subtitleTrackName("spa", 0));
        assertEquals("Pista 3", PlaybackUiFormatter.subtitleTrackName("", 2));
        assertEquals("Pista 2", PlaybackUiFormatter.subtitleTrackName(null, 1));
        assertEquals("Pista 1", PlaybackUiFormatter.subtitleTrackName("und", 0));
        assertEquals("XYZ", PlaybackUiFormatter.subtitleTrackName("xyz", 0));
        assertEquals("PGS", PlaybackUiFormatter.subtitleTrackDetail("PGS"));
        assertEquals("Subtítulo", PlaybackUiFormatter.subtitleTrackDetail("—"));
        assertEquals("Subtítulo", PlaybackUiFormatter.subtitleTrackDetail(null));
    }
}

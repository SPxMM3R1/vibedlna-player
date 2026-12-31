package cl.streambox.tv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Contraste de la paleta «Sala de proyección» (WCAG 2.x) y alias de tokens.
 * Solo usa los enteros constantes de {@link TvUi}; no llama a APIs de Android.
 */
public final class RoomTokensTest {
    private static double channel(int value) {
        double c = value / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }

    private static double luminance(int argb) {
        int r = (argb >> 16) & 0xFF;
        int g = (argb >> 8) & 0xFF;
        int b = argb & 0xFF;
        return 0.2126 * channel(r) + 0.7152 * channel(g) + 0.0722 * channel(b);
    }

    private static double contrast(int foreground, int background) {
        double a = luminance(foreground);
        double b = luminance(background);
        return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05);
    }

    private static int blend(int foreground, int background, double alpha) {
        int r = (int) Math.round(((foreground >> 16) & 0xFF) * alpha + ((background >> 16) & 0xFF) * (1 - alpha));
        int g = (int) Math.round(((foreground >> 8) & 0xFF) * alpha + ((background >> 8) & 0xFF) * (1 - alpha));
        int b = (int) Math.round((foreground & 0xFF) * alpha + (background & 0xFF) * (1 - alpha));
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    @Test
    public void roomPaletteMatchesTheHouseTokens() {
        assertEquals(0xFF0D0F0E, TvUi.ROOM);
        assertEquals(0xFF151816, TvUi.SURFACE);
        assertEquals(0xFFEDEEE7, TvUi.INK);
        assertEquals(0xFFFF5C35, TvUi.SIGNAL);
        assertEquals(0xFF86E0A8, TvUi.LINK);
        assertEquals(TvUi.LIVE, TvUi.LINK);
        assertEquals(TvUi.SIGNAL, TvUi.NOW);
        assertEquals(TvUi.ROOM, TvUi.PAGE_BG);
        assertEquals(TvUi.SURFACE, TvUi.CARD_BG);
    }

    @Test
    public void textTokensMeetAaContrastOnRoomAndSurface() {
        assertTrue("ink on room", contrast(TvUi.INK, TvUi.ROOM) > 12.0);
        assertTrue("ink2 on room", contrast(TvUi.INK_2, TvUi.ROOM) > 7.0);
        assertTrue("ink3 on surface", contrast(TvUi.INK_3, TvUi.SURFACE) > 4.5);
        assertTrue("ink4 on surface", contrast(TvUi.INK_4, TvUi.SURFACE) >= 4.5);
        assertTrue("ink3 on room", contrast(TvUi.INK_3, TvUi.ROOM) > 4.5);
    }

    @Test
    public void statusAndActionColorsMeetAaContrast() {
        assertTrue("signal ink on signal", contrast(TvUi.SIGNAL_INK, TvUi.SIGNAL) > 4.5);
        int focusedSecondary = blend(TvUi.SIGNAL_INK, TvUi.SIGNAL, 0.88);
        assertTrue("88% ink on signal", contrast(focusedSecondary, TvUi.SIGNAL) > 4.5);
        assertTrue("link on surface", contrast(TvUi.LINK, TvUi.SURFACE) > 4.5);
        assertTrue("warning on surface", contrast(TvUi.WARNING, TvUi.SURFACE) > 4.5);
        assertTrue("danger on surface", contrast(TvUi.DANGER, TvUi.SURFACE) > 4.5);
    }
}

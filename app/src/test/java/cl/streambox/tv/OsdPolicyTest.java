package cl.streambox.tv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class OsdPolicyTest {
    @Test
    public void autoHideOnlyWhilePlayingWithoutTracksOrError() {
        assertTrue(OsdPolicy.shouldAutoHide(true, false, false));
        assertFalse("en pausa el OSD se queda", OsdPolicy.shouldAutoHide(false, false, false));
        assertFalse("con pistas abiertas no se oculta", OsdPolicy.shouldAutoHide(true, true, false));
        assertFalse("en error el bloque queda visible", OsdPolicy.shouldAutoHide(true, false, true));
        assertFalse(OsdPolicy.shouldAutoHide(false, true, false));
    }

    @Test
    public void backRespectsTracksThenOsdThenExit() {
        assertEquals(OsdPolicy.BackAction.CLOSE_TRACKS,
                OsdPolicy.backAction(true, true, false));
        assertEquals(OsdPolicy.BackAction.HIDE_OSD,
                OsdPolicy.backAction(false, true, false));
        assertEquals(OsdPolicy.BackAction.EXIT,
                OsdPolicy.backAction(false, false, false));
        assertEquals("con pistas abiertas, Atrás las cierra antes de salir",
                OsdPolicy.BackAction.CLOSE_TRACKS, OsdPolicy.backAction(true, false, false));
    }

    @Test
    public void backInErrorExitsEvenThoughTheErrorBlockIsVisible() {
        assertEquals(OsdPolicy.BackAction.EXIT, OsdPolicy.backAction(false, true, true));
        assertEquals(OsdPolicy.BackAction.EXIT, OsdPolicy.backAction(true, true, true));
        assertEquals(OsdPolicy.BackAction.EXIT, OsdPolicy.backAction(false, false, true));
    }

    @Test
    public void tracksCannotOpenWhileAnErrorIsShown() {
        assertTrue(OsdPolicy.canOpenTracks(false));
        assertFalse(OsdPolicy.canOpenTracks(true));
    }

    @Test
    public void pausedBadgeIsHiddenInErrorAndWhilePlaying() {
        assertTrue(OsdPolicy.showsPausedBadge(false, false));
        assertFalse(OsdPolicy.showsPausedBadge(true, false));
        assertFalse(OsdPolicy.showsPausedBadge(false, true));
    }
}

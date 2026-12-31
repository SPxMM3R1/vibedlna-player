package cl.streambox.tv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class TrackPanelStateTest {
    @Test
    public void openFocusesSelectedAudioRowAndPreservesSelectedSubtitleCursor() {
        TrackPanelState state = new TrackPanelState();
        state.open(3, 3, 1, 2);
        assertEquals(TrackPanelState.AUDIO, state.group());
        assertEquals(1, state.cursor());
        assertEquals(1, state.cursor(TrackPanelState.AUDIO));
        assertEquals(2, state.cursor(TrackPanelState.SUBTITLES));
        assertEquals(1, state.selected(TrackPanelState.AUDIO));
        assertEquals(2, state.selected(TrackPanelState.SUBTITLES));
    }

    @Test
    public void openFallsBackToSubtitlesWhenThereIsNoAudio() {
        TrackPanelState state = new TrackPanelState();
        state.open(0, 3, 0, 1);
        assertEquals(TrackPanelState.SUBTITLES, state.group());
        assertEquals(1, state.cursor());

        TrackPanelState empty = new TrackPanelState();
        empty.open(0, 0, 0, 0);
        assertEquals(TrackPanelState.AUDIO, empty.group());
        assertEquals(0, empty.cursor());
        assertFalse(empty.moveHorizontal(1));
        assertFalse(empty.moveVertical(1));
        assertFalse(empty.select());
    }

    @Test
    public void horizontalMovesColumnAndLandsOnThatColumnsRow() {
        TrackPanelState state = new TrackPanelState();
        state.open(3, 3, 1, 2);
        assertTrue(state.moveHorizontal(1));
        assertEquals(TrackPanelState.SUBTITLES, state.group());
        assertEquals(2, state.cursor());
        assertTrue(state.moveHorizontal(-1));
        assertEquals(TrackPanelState.AUDIO, state.group());
        assertEquals(1, state.cursor());
        assertFalse(state.moveHorizontal(0));
    }

    @Test
    public void horizontalMoveDoesNotEnterAnEmptyColumn() {
        TrackPanelState state = new TrackPanelState();
        state.open(2, 0, 1, 0);
        assertEquals(TrackPanelState.AUDIO, state.group());
        assertFalse(state.moveHorizontal(1));
        assertEquals(TrackPanelState.AUDIO, state.group());
        assertEquals(1, state.cursor());

        TrackPanelState noAudio = new TrackPanelState();
        noAudio.open(0, 2, 0, 1);
        assertFalse(noAudio.moveHorizontal(-1));
        assertEquals(TrackPanelState.SUBTITLES, noAudio.group());
    }

    @Test
    public void verticalMoveStopsAtFirstAndLastRow() {
        TrackPanelState state = new TrackPanelState();
        state.open(3, 3, 0, 0);
        assertFalse(state.moveVertical(-1));
        assertTrue(state.moveVertical(1));
        assertEquals(1, state.cursor());
        assertTrue(state.moveVertical(5));
        assertEquals(2, state.cursor());
        assertFalse(state.moveVertical(1));
        assertFalse(state.moveVertical(0));
    }

    @Test
    public void selectKeepsPanelStateAndMarksTheFocusedRow() {
        TrackPanelState state = new TrackPanelState();
        state.open(3, 3, 0, 0);
        assertTrue(state.moveHorizontal(1));
        assertTrue(state.moveVertical(1));
        assertTrue(state.select());
        assertEquals(TrackPanelState.SUBTITLES, state.group());
        assertEquals(1, state.cursor());
        assertEquals(1, state.selected(TrackPanelState.SUBTITLES));
        assertEquals("la selección de audio no cambia", 0, state.selected(TrackPanelState.AUDIO));
    }

    @Test
    public void syncClampsCursorAndSelectionWhenListsShrink() {
        TrackPanelState state = new TrackPanelState();
        state.open(3, 3, 1, 1);
        assertTrue(state.moveVertical(1));
        assertEquals(2, state.cursor());

        state.sync(2, 3, 1, 2);
        assertEquals(TrackPanelState.AUDIO, state.group());
        assertEquals(1, state.cursor());
        assertEquals(1, state.selected(TrackPanelState.AUDIO));
        assertEquals(2, state.selected(TrackPanelState.SUBTITLES));
    }

    @Test
    public void syncLeavesAColumnThatBecameEmpty() {
        TrackPanelState state = new TrackPanelState();
        state.open(1, 3, 0, 0);
        assertTrue(state.moveHorizontal(1));
        assertEquals(TrackPanelState.SUBTITLES, state.group());

        state.sync(1, 0, 0, 0);
        assertEquals(TrackPanelState.AUDIO, state.group());
        assertEquals(0, state.cursor());
        assertEquals(0, state.selected(TrackPanelState.AUDIO));
        assertEquals(0, state.selected(TrackPanelState.SUBTITLES));
    }

    @Test
    public void focusFromARealRowUpdatesColumnAndCursorWithClamping() {
        TrackPanelState state = new TrackPanelState();
        state.open(3, 3, 0, 0);
        assertTrue(state.focus(TrackPanelState.SUBTITLES, 2));
        assertEquals(TrackPanelState.SUBTITLES, state.group());
        assertEquals(2, state.cursor());

        assertTrue(state.focus(TrackPanelState.AUDIO, 99));
        assertEquals(TrackPanelState.AUDIO, state.group());
        assertEquals(2, state.cursor());
        assertTrue(state.focus(TrackPanelState.AUDIO, -5));
        assertEquals(0, state.cursor());

        assertFalse(state.focus(7, 0));
        assertTrue(state.moveHorizontal(1));
        assertEquals(TrackPanelState.SUBTITLES, state.group());
        assertTrue(state.focus(TrackPanelState.SUBTITLES, 0));

        TrackPanelState withoutSubtitles = new TrackPanelState();
        withoutSubtitles.open(2, 0, 1, 0);
        assertTrue(withoutSubtitles.focus(TrackPanelState.AUDIO, 0));
        assertFalse("no se enfoca una columna vacía",
                withoutSubtitles.focus(TrackPanelState.SUBTITLES, 0));
        assertEquals(TrackPanelState.AUDIO, withoutSubtitles.group());
    }
}

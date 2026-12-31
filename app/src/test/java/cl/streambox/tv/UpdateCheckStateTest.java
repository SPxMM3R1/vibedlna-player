package cl.streambox.tv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class UpdateCheckStateTest {
    @Test
    public void automaticCheckRunsOnlyOnceAndStaysSilent() {
        UpdateCheckState state = new UpdateCheckState();

        assertTrue(state.begin(false));
        assertFalse(state.begin(false));
        assertFalse(state.finish());
        assertFalse(state.begin(false));
    }

    @Test
    public void manualCheckRunsAgainAfterTheAutomaticOne() {
        UpdateCheckState state = new UpdateCheckState();

        assertTrue(state.begin(false));
        assertFalse(state.finish());
        assertTrue(state.begin(true));
        assertTrue(state.finish());
    }

    @Test
    public void manualCheckDuringAnotherRequestDoesNotStartASecondOne() {
        UpdateCheckState state = new UpdateCheckState();

        assertTrue(state.begin(false));
        assertFalse(state.begin(true));
        assertTrue(state.finish());
        assertFalse(state.finish());
    }

    @Test
    public void manualRequestDuringAnAutomaticCheckStillGetsFeedback() {
        UpdateCheckState state = new UpdateCheckState();

        assertTrue(state.begin(false));
        assertFalse(state.begin(true));
        assertTrue(state.finish());

        assertTrue(state.begin(true));
        assertFalse(state.begin(true));
        assertTrue(state.finish());
    }

    @Test
    public void deferredOfferIsShownOnceAndCanBeDiscardedWhenTheUserPostpones() {
        UpdateCheckState state = new UpdateCheckState();

        state.deferOffer();
        assertTrue(state.takeDeferredOffer());
        assertFalse(state.takeDeferredOffer());

        state.deferOffer();
        state.clearDeferredOffer();
        assertFalse(state.takeDeferredOffer());
    }

    @Test
    public void finishWithoutRequestDoesNotAnnounceAnything() {
        assertFalse(new UpdateCheckState().finish());
    }
}

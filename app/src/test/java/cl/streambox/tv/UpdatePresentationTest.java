package cl.streambox.tv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class UpdatePresentationTest {
    private static final long MB = 1024L * 1024L;

    @Test
    public void availableOffersInstallAndLaterWithFocusOnInstall() {
        UpdatePresentation.Phase phase = UpdatePresentation.Phase.AVAILABLE;

        assertTrue(UpdatePresentation.notesVisible(phase));
        assertFalse(UpdatePresentation.isProgress(phase));
        assertTrue(UpdatePresentation.actionsEnabled(phase));
        assertEquals(UpdatePresentation.FocusTarget.INSTALL,
                UpdatePresentation.initialFocus(phase));
        assertEquals("Instalar actualización", UpdatePresentation.installLabel(phase));
        assertEquals("Actualización disponible", UpdatePresentation.overline(phase));

        String description = UpdatePresentation.description(phase, "0.4.5");
        assertTrue(description.contains("GitHub"));
        assertTrue(description.contains("0.4.5"));
        assertTrue(description.contains("avance"));
        assertFalse(description.contains("Tienes la ;"));
        assertTrue(UpdatePresentation.description(phase, " ").contains("Tus ajustes"));
        assertFalse(UpdatePresentation.description(phase, " ").contains("Tienes la"));
    }

    @Test
    public void downloadingShowsProgressAndDisablesActions() {
        UpdatePresentation.Phase phase = UpdatePresentation.Phase.DOWNLOADING;

        assertTrue(UpdatePresentation.isProgress(phase));
        assertFalse(UpdatePresentation.actionsEnabled(phase));
        assertFalse(UpdatePresentation.notesVisible(phase));
        assertFalse(UpdatePresentation.pulseProgress(phase));
        assertEquals(UpdatePresentation.FocusTarget.NONE,
                UpdatePresentation.initialFocus(phase));
        assertEquals("Descargando actualización", UpdatePresentation.overline(phase));
        assertTrue(UpdatePresentation.description(phase, "0.4.5").contains("No cierres"));
        assertTrue(UpdatePresentation.foot(phase).contains("instalador"));
    }

    @Test
    public void verifyingPulsesAndKeepsActionsDisabledUntilDone() {
        UpdatePresentation.Phase phase = UpdatePresentation.Phase.VERIFYING;

        assertTrue(UpdatePresentation.isProgress(phase));
        assertTrue(UpdatePresentation.pulseProgress(phase));
        assertFalse(UpdatePresentation.actionsEnabled(phase));
        assertFalse(UpdatePresentation.notesVisible(phase));
        assertEquals(UpdatePresentation.FocusTarget.NONE,
                UpdatePresentation.initialFocus(phase));
        assertEquals("Comprobando actualización", UpdatePresentation.overline(phase));
        assertTrue(UpdatePresentation.description(phase, "0.4.5").contains("firma"));
        assertEquals("Verificando paquete y firma…", UpdatePresentation.verifyingLeft());
        assertEquals("Por favor, espera", UpdatePresentation.verifyingRight());
    }

    @Test
    public void errorEnablesRetryAndFocusesIt() {
        UpdatePresentation.Phase phase = UpdatePresentation.Phase.ERROR;

        assertFalse(UpdatePresentation.isProgress(phase));
        assertTrue(UpdatePresentation.actionsEnabled(phase));
        assertFalse(UpdatePresentation.notesVisible(phase));
        assertEquals(UpdatePresentation.FocusTarget.INSTALL,
                UpdatePresentation.initialFocus(phase));
        assertEquals("Reintentar", UpdatePresentation.installLabel(phase));
        assertEquals("Actualización no completada", UpdatePresentation.overline(phase));
        assertTrue(UpdatePresentation.foot(phase).contains("No se ha modificado"));
    }

    @Test
    public void failuresExplainWhatFailedAndKeepTheDetail() {
        String download = UpdatePresentation.errorDescription(
                UpdatePresentation.Failure.DOWNLOAD, "GitHub respondió 503.");
        assertTrue(download.contains("descargar"));
        assertTrue(download.contains("Detalle: GitHub respondió 503."));

        String verify = UpdatePresentation.errorDescription(
                UpdatePresentation.Failure.VERIFY, "La firma del APK no coincide.");
        assertTrue(verify.contains("verificar"));
        assertTrue(verify.contains("Detalle: La firma del APK no coincide."));

        String install = UpdatePresentation.errorDescription(
                UpdatePresentation.Failure.INSTALL, "No hay instalador.");
        assertTrue(install.contains("instalador"));
        assertTrue(install.contains("Detalle: No hay instalador."));

        assertFalse(UpdatePresentation.errorDescription(
                UpdatePresentation.Failure.DOWNLOAD, "  ").contains("Detalle:"));
    }

    @Test
    public void everyPhaseHasUsableCopy() {
        for (UpdatePresentation.Phase phase : UpdatePresentation.Phase.values()) {
            assertFalse(UpdatePresentation.overline(phase).isEmpty());
            assertFalse(UpdatePresentation.installLabel(phase).isEmpty());
            assertFalse(UpdatePresentation.foot(phase).isEmpty());
            if (phase != UpdatePresentation.Phase.ERROR) {
                assertFalse(UpdatePresentation.description(phase, "0.4.5").isEmpty());
                assertTrue(UpdatePresentation.actionsEnabled(phase)
                        || UpdatePresentation.isProgress(phase));
            }
        }
    }

    @Test
    public void notesAreOnlyOfferedForTheAvailableState() {
        String[] notes = UpdatePresentation.availableNotes();
        assertEquals(3, notes.length);
        for (String note : notes) {
            assertFalse(note.trim().isEmpty());
        }
        notes[0] = "mutado";
        assertFalse("mutado".equals(UpdatePresentation.availableNotes()[0]));
    }

    @Test
    public void percentagesAndSizesAreClampedAndFormatted() {
        assertEquals(0, UpdatePresentation.clampPercent(-20));
        assertEquals(100, UpdatePresentation.clampPercent(150));
        assertEquals(64, UpdatePresentation.clampPercent(64));
        assertEquals("0 %", UpdatePresentation.percentLabel(-1));
        assertEquals("100 %", UpdatePresentation.percentLabel(101));
        assertEquals("64 %", UpdatePresentation.percentLabel(64));
        assertEquals("512 KB", UpdatePresentation.sizeLabel(512L * 1024L));
        assertEquals("0 KB", UpdatePresentation.sizeLabel(0L));
        assertEquals("1,5 MB", UpdatePresentation.sizeLabel(1536L * 1024L));
        assertEquals("1,0 GB", UpdatePresentation.sizeLabel(1024L * MB));
    }

    @Test
    public void downloadMetaNeedsAKnownTotalAndStaysWithinIt() {
        long total = 23_173_530L;
        assertEquals("14,2 MB de 22,1 MB",
                UpdatePresentation.downloadMeta(14_889_779L, total));
        assertEquals("0 KB de 22,1 MB", UpdatePresentation.downloadMeta(-5L, total));
        assertEquals("22,1 MB de 22,1 MB",
                UpdatePresentation.downloadMeta(total * 2L, total));
        assertEquals("", UpdatePresentation.downloadMeta(1024L, 0L));
        assertEquals("Tamaño desconocido", UpdatePresentation.downloadingUnknownSize());
    }
}

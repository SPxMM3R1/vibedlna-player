package cl.streambox.tv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public final class OptionsModelTest {
    private static final long MB = 1024L * 1024L;

    private static List<OptionsModel.Row> rows(int tab) {
        return OptionsModel.rows(tab, PlayerSettings.SORT_NAME, false,
                PlayerSettings.RETENTION_HOUR, true, 24L, 2L * MB,
                "0.4.5", "VibeDLNA · Sala");
    }

    private static List<String> labels(List<OptionsModel.Row> rows) {
        List<String> result = new ArrayList<>();
        for (OptionsModel.Row row : rows) result.add(row.label);
        return result;
    }

    private static String value(List<OptionsModel.Row> rows, String label) {
        for (OptionsModel.Row row : rows) {
            if (label.equals(row.label)) return row.value;
        }
        throw new AssertionError("Falta la fila " + label);
    }

    private static OptionsModel.Row row(List<OptionsModel.Row> rows, String label) {
        for (OptionsModel.Row row : rows) {
            if (label.equals(row.label)) return row;
        }
        throw new AssertionError("Falta la fila " + label);
    }

    @Test
    public void tabsFollowTheApprovedOrder() {
        assertEquals(Arrays.asList("Biblioteca", "Reproducción", "Servidores", "Acerca de"),
                Arrays.asList(OptionsModel.TABS));
        assertEquals(4, OptionsModel.tabCount());
    }

    @Test
    public void libraryTabKeepsItsActionsAndItsInformativeRow() {
        List<OptionsModel.Row> rows = rows(0);

        assertEquals(Arrays.asList(
                "Orden de los videos",
                "Mostrar archivos que la TV no puede abrir",
                "Miniaturas",
                "Borrar miniaturas guardadas"), labels(rows));
        assertEquals(Arrays.asList(
                OptionsModel.Kind.ACTION,
                OptionsModel.Kind.SWITCH,
                OptionsModel.Kind.INFO,
                OptionsModel.Kind.ACTION),
                Arrays.asList(rows.get(0).kind, rows.get(1).kind,
                        rows.get(2).kind, rows.get(3).kind));
        assertEquals(OptionsModel.Action.SORT, rows.get(0).action);
        assertEquals(OptionsModel.Action.SHOW_UNPLAYABLE, rows.get(1).action);
        assertEquals(OptionsModel.Action.NONE, rows.get(2).action);
        assertEquals(OptionsModel.Action.CLEAR_THUMBNAILS, rows.get(3).action);
        assertFalse(rows.get(2).focusable());
        assertTrue("Las tres acciones siguen siendo enfocables",
                rows.get(0).focusable() && rows.get(1).focusable() && rows.get(3).focusable());
    }

    @Test
    public void playbackServersAndAboutKeepTheirRowsAndAddInformativeOnes() {
        assertEquals(Arrays.asList(
                "Recordar dónde quedaste", "Máximo guardado", "Al terminar un video"),
                labels(rows(1)));
        assertEquals(Arrays.asList(
                "Abrir en", "Cambiar de servidor", "Emisora actual"),
                labels(rows(2)));
        assertEquals(Arrays.asList(
                "VibeDLNA Player 0.4.5", "Buscar actualización", "Base del Player"),
                labels(rows(3)));
    }

    @Test
    public void allTabsKeepTheNineCurrentRowsAndAddTheFourInformativeOnes() {
        List<String> all = new ArrayList<>();
        int focusable = 0;
        int informative = 0;
        for (int tab = 0; tab < OptionsModel.tabCount(); tab++) {
            for (OptionsModel.Row row : rows(tab)) {
                all.add(row.label);
                if (row.focusable()) focusable++;
                else informative++;
            }
        }

        assertEquals(13, all.size());
        assertEquals(7, focusable);
        assertEquals(6, informative);
        for (String kept : Arrays.asList(
                "Orden de los videos",
                "Mostrar archivos que la TV no puede abrir",
                "Miniaturas",
                "Borrar miniaturas guardadas",
                "Recordar dónde quedaste",
                "Abrir en",
                "Cambiar de servidor",
                "VibeDLNA Player 0.4.5",
                "Buscar actualización")) {
            assertTrue("Se conserva " + kept, all.contains(kept));
        }
        for (String added : Arrays.asList(
                "Máximo guardado", "Al terminar un video",
                "Emisora actual", "Base del Player")) {
            assertTrue("Se añade " + added, all.contains(added));
        }
    }

    @Test
    public void sortAndRetentionCyclesWrapInTheSameOrderAsBefore() {
        assertEquals(PlayerSettings.SORT_RECENT,
                OptionsModel.nextSortOrder(PlayerSettings.SORT_NAME));
        assertEquals(PlayerSettings.SORT_SIZE,
                OptionsModel.nextSortOrder(PlayerSettings.SORT_RECENT));
        assertEquals(PlayerSettings.SORT_NAME,
                OptionsModel.nextSortOrder(PlayerSettings.SORT_SIZE));
        assertEquals("Por nombre", OptionsModel.sortLabel(PlayerSettings.SORT_NAME));
        assertEquals("Más recientes", OptionsModel.sortLabel(PlayerSettings.SORT_RECENT));
        assertEquals("Tamaño", OptionsModel.sortLabel(PlayerSettings.SORT_SIZE));

        assertEquals(PlayerSettings.RETENTION_DAY,
                OptionsModel.nextRetention(PlayerSettings.RETENTION_HOUR));
        assertEquals(PlayerSettings.RETENTION_FOREVER,
                OptionsModel.nextRetention(PlayerSettings.RETENTION_DAY));
        assertEquals(PlayerSettings.RETENTION_HOUR,
                OptionsModel.nextRetention(PlayerSettings.RETENTION_FOREVER));
        assertEquals("1 hora", OptionsModel.retentionLabel(PlayerSettings.RETENTION_HOUR));
        assertEquals("1 día", OptionsModel.retentionLabel(PlayerSettings.RETENTION_DAY));
        assertEquals("Siempre", OptionsModel.retentionLabel(PlayerSettings.RETENTION_FOREVER));
        assertEquals("por 1 hora", OptionsModel.retentionPhrase(PlayerSettings.RETENTION_HOUR));
        assertEquals("por 1 día", OptionsModel.retentionPhrase(PlayerSettings.RETENTION_DAY));
        assertEquals("siempre", OptionsModel.retentionPhrase(PlayerSettings.RETENTION_FOREVER));
    }

    @Test
    public void rowsReflectTheCurrentSettings() {
        List<OptionsModel.Row> defaults = OptionsModel.rows(0, PlayerSettings.SORT_NAME, false,
                PlayerSettings.RETENTION_HOUR, true, 24L, 2L * MB, "0.4.5", "VibeDLNA · Sala");
        assertEquals("Por nombre", value(defaults, "Orden de los videos"));
        assertEquals("1 hora", value(rows(1), "Recordar dónde quedaste"));
        assertEquals("El último servidor", value(rows(2), "Abrir en"));
        assertEquals("VibeDLNA · Sala", value(rows(2), "Emisora actual"));
        assertEquals("24 imágenes · 2,0 MB", value(defaults, "Borrar miniaturas guardadas"));

        List<OptionsModel.Row> changed = OptionsModel.rows(0, PlayerSettings.SORT_RECENT, true,
                PlayerSettings.RETENTION_DAY, false, 24L, 2L * MB, "0.4.5", "Sala");
        assertEquals("Más recientes", value(changed, "Orden de los videos"));
        assertEquals("1 día", value(OptionsModel.rows(1, PlayerSettings.SORT_NAME, false,
                PlayerSettings.RETENTION_DAY, true, 0L, 0L, "0.4.5", "Sala"),
                "Recordar dónde quedaste"));
        assertEquals("Elegir cada vez", value(OptionsModel.rows(2, PlayerSettings.SORT_NAME,
                false, PlayerSettings.RETENTION_HOUR, false, 0L, 0L, "0.4.5", "Sala"),
                "Abrir en"));
        assertEquals("Sí/No es un interruptor, no un texto",
                OptionsModel.Kind.SWITCH, row(changed, "Mostrar archivos que la TV no puede abrir").kind);
    }

    @Test
    public void thumbnailsValueHandlesSingularEmptyAndSizes() {
        assertEquals("1 imagen · 512 KB", OptionsModel.thumbnailsValue(1L, 512L * 1024L));
        assertEquals("0 imágenes · 0 KB", OptionsModel.thumbnailsValue(0L, 0L));
        assertEquals("24 imágenes · 24 MB", OptionsModel.thumbnailsValue(24L, 24L * MB));
        assertEquals("0 KB", OptionsModel.sizeLabel(-1L));
        assertEquals("1 KB", OptionsModel.sizeLabel(10L));
    }

    @Test
    public void clearDialogMessageCarriesCountAndSizeWhenKnown() {
        assertEquals(
                "Se borrarán 24 imágenes (2,0 MB). El servidor las volverá a enviar cuando abras "
                        + "las carpetas; no se toca ninguna miniatura del PC.",
                OptionsModel.clearThumbnailsMessage(24L, 2L * MB));
        assertTrue(OptionsModel.clearThumbnailsMessage(1L, 512L * 1024L)
                .startsWith("Se borrará 1 imagen (512 KB)."));
        assertFalse(OptionsModel.clearThumbnailsMessage(1L, 0L).contains("("));
        assertTrue(OptionsModel.clearThumbnailsMessage(0L, 0L)
                .startsWith("No hay miniaturas guardadas."));
    }

    @Test
    public void missingServerFallsBackToAnHonestLabel() {
        assertEquals("Sin emisora", OptionsModel.serverDisplayName(null));
        assertEquals("Sin emisora", OptionsModel.serverDisplayName("   "));
        assertEquals("Sala", OptionsModel.serverDisplayName(" Sala "));
        assertFalse(OptionsModel.hasServer(null));
        assertFalse(OptionsModel.hasServer(""));
        assertFalse(OptionsModel.hasServer("Sin emisora"));
        assertTrue(OptionsModel.hasServer("VibeDLNA · Sala"));
        assertEquals("Sin emisora", value(OptionsModel.rows(2, PlayerSettings.SORT_NAME, false,
                PlayerSettings.RETENTION_HOUR, true, 0L, 0L, "0.4.5", ""), "Emisora actual"));
    }

    @Test
    public void versionLabelFallsBackWhenUnknown() {
        assertEquals("VibeDLNA Player", labels(OptionsModel.rows(3, PlayerSettings.SORT_NAME,
                false, PlayerSettings.RETENTION_HOUR, true, 0L, 0L, " ", "Sala")).get(0));
    }

    @Test
    public void rowsReflectTheRealResumeLimit() {
        assertEquals(200, OptionsModel.RESUME_LIMIT);
        assertEquals(PlaybackResumeStore.MAX_ENTRIES, OptionsModel.RESUME_LIMIT);
        OptionsModel.Row row = row(rows(1), "Máximo guardado");
        assertEquals("200 videos", row.value);
        assertTrue(row.hint.contains("200"));
        assertTrue(row.hint.contains("Siempre"));
    }

    @Test
    public void focusSkipsInformativeRowsAndStopsAtTheEdges() {
        List<OptionsModel.Row> library = rows(0);
        assertEquals(0, OptionsModel.firstFocusableRow(library));
        assertEquals(1, OptionsModel.rowFocus(library, 0, 1));
        assertEquals(3, OptionsModel.rowFocus(library, 1, 1));
        assertEquals(-1, OptionsModel.rowFocus(library, 3, 1));
        assertEquals(1, OptionsModel.rowFocus(library, 3, -1));
        assertEquals(0, OptionsModel.rowFocus(library, 1, -1));
        assertEquals(-1, OptionsModel.rowFocus(library, 0, -1));

        List<OptionsModel.Row> playback = rows(1);
        assertEquals(0, OptionsModel.firstFocusableRow(playback));
        assertEquals(-1, OptionsModel.rowFocus(playback, 0, 1));
        assertEquals(-1, OptionsModel.rowFocus(playback, 0, -1));

        List<OptionsModel.Row> servers = rows(2);
        assertEquals(0, OptionsModel.rowFocus(servers, 1, -1));
        assertEquals(-1, OptionsModel.rowFocus(servers, 1, 1));
        assertEquals(1, OptionsModel.rowFocus(servers, 2, -1));
    }

    @Test
    public void tabNavigationWrapsAndClamps() {
        assertEquals(3, OptionsModel.nextTab(0, -1));
        assertEquals(0, OptionsModel.nextTab(3, 1));
        assertEquals(2, OptionsModel.nextTab(1, 1));
        assertEquals(1, OptionsModel.nextTab(0, 1));
        assertEquals(0, OptionsModel.clampTab(-5));
        assertEquals(3, OptionsModel.clampTab(99));
        assertEquals(2, OptionsModel.clampTab(2));
    }

    @Test
    public void sampleProgressIsExplicitlyAnExample() {
        assertEquals(62, OptionsModel.SAMPLE_PERCENT);
        assertEquals("La marea baja", OptionsModel.SAMPLE_TITLE);
        assertTrue(OptionsModel.SAMPLE_PERCENT >= 0 && OptionsModel.SAMPLE_PERCENT <= 100);
        assertFalse(OptionsModel.SAMPLE_FROM.isEmpty());
        assertFalse(OptionsModel.SAMPLE_TO.isEmpty());
    }
}

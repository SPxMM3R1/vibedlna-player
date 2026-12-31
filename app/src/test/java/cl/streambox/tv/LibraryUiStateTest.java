package cl.streambox.tv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class LibraryUiStateTest {
    @Test
    public void hiddenVideosAreWhatTheRawFolderHadMinusTheVisibleOnes() {
        assertEquals(3, LibraryUiState.hiddenCount(12, 9));
        assertEquals(0, LibraryUiState.hiddenCount(0, 0));
        assertEquals(0, LibraryUiState.hiddenCount(2, 5));
        assertEquals("1 ARCHIVO OCULTO", LibraryUiState.hiddenLabel(1));
        assertEquals("3 ARCHIVOS OCULTOS", LibraryUiState.hiddenLabel(3));
        assertEquals("", LibraryUiState.hiddenLabel(0));
    }

    @Test
    public void rootPickerIsShownWhenThereIsAtLeastOneRootFolder() {
        assertFalse(LibraryUiState.usesRootPicker(0));
        assertTrue(LibraryUiState.usesRootPicker(1));
        assertTrue(LibraryUiState.usesRootPicker(3));
    }

    @Test
    public void directVideosInRootOpenTheRootContentsInsteadOfHidingThemBehindThePicker() {
        assertFalse(LibraryUiState.usesRootPicker(2, 1));
        assertFalse(LibraryUiState.usesRootPicker(1, 4));
        assertTrue(LibraryUiState.usesRootPicker(2, 0));
        assertFalse(LibraryUiState.usesRootPicker(0, 3));
    }

    @Test
    public void rootPickerCopyAdaptsToZeroOneOrManyRoots() {
        assertEquals("INICIO · 1 CARPETA", LibraryUiState.rootEyebrow(1));
        assertEquals("INICIO · 2 CARPETAS", LibraryUiState.rootEyebrow(2));
        assertEquals("carpeta raíz", LibraryUiState.rootStats(1));
        assertEquals("carpetas raíz", LibraryUiState.rootStats(2));
        assertTrue(LibraryUiState.rootDescription(1).contains("una carpeta"));
        assertTrue(LibraryUiState.rootDescription(4).contains("organizada en carpetas"));
    }

    @Test
    public void modeCoversLoadingRootContentEmptyAllHiddenAndError() {
        assertEquals(LibraryUiState.Mode.LOADING,
                LibraryUiState.mode(true, false, false, 0, 0));
        assertEquals(LibraryUiState.Mode.ROOT_PICKER,
                LibraryUiState.mode(false, true, false, 0, 0));
        assertEquals(LibraryUiState.Mode.CONTENT,
                LibraryUiState.mode(false, false, false, 4, 2));
        assertEquals(LibraryUiState.Mode.EMPTY,
                LibraryUiState.mode(false, false, false, 0, 0));
        assertEquals(LibraryUiState.Mode.ALL_HIDDEN,
                LibraryUiState.mode(false, false, false, 0, 3));
        assertEquals(LibraryUiState.Mode.ERROR,
                LibraryUiState.mode(false, false, true, 0, 0));
    }

    @Test
    public void emptyAndAllHiddenCopyTellTheUserWhatToDo() {
        assertEquals("Esta carpeta no tiene videos.",
                LibraryUiState.emptyTitle(LibraryUiState.Mode.EMPTY));
        assertEquals("Todos los archivos están ocultos.",
                LibraryUiState.emptyTitle(LibraryUiState.Mode.ALL_HIDDEN));
        assertEquals("No se pudo leer la carpeta.",
                LibraryUiState.emptyTitle(LibraryUiState.Mode.ERROR));
        assertTrue(LibraryUiState.emptyDescription(LibraryUiState.Mode.ALL_HIDDEN)
                .contains("Mostrar archivos que la TV no puede abrir"));
        assertTrue(LibraryUiState.emptyDescription(LibraryUiState.Mode.ERROR)
                .contains("servidor no respondió"));
        assertEquals("Volver a leer", LibraryUiState.ACTION_REREAD);
        assertEquals("", LibraryUiState.emptyTitle(LibraryUiState.Mode.CONTENT));
    }

    @Test
    public void topBarContextShowsRootOrTheOpenFolder() {
        assertEquals("Biblioteca / inicio",
                LibraryUiState.folderContext(BrowseStack.ROOT_ID, "Inicio"));
        assertEquals("Biblioteca / inicio", LibraryUiState.folderContext(null, null));
        assertEquals("Biblioteca / Películas",
                LibraryUiState.folderContext("f1", "Películas"));
        assertEquals("Biblioteca / Películas / Detalle",
                LibraryUiState.detailContext("f1", "Películas"));
        assertEquals("Biblioteca / inicio / Detalle",
                LibraryUiState.detailContext(BrowseStack.ROOT_ID, "Inicio"));
        assertEquals("Biblioteca / inicio", LibraryUiState.rootContext());
    }

    @Test
    public void countLabelAndSortLabelsMatchTheCabecera() {
        assertEquals("1 VIDEO", LibraryUiState.libraryCountLabel(1));
        assertEquals("12 VIDEOS", LibraryUiState.libraryCountLabel(12));
        assertEquals("Por nombre", LibraryUiState.sortLabel(PlayerSettings.SORT_NAME));
        assertEquals("Más recientes", LibraryUiState.sortLabel(PlayerSettings.SORT_RECENT));
        assertEquals("Tamaño", LibraryUiState.sortLabel(PlayerSettings.SORT_SIZE));
        assertEquals("POR NOMBRE", LibraryUiState.sortLabelUpper(PlayerSettings.SORT_NAME));
    }
}

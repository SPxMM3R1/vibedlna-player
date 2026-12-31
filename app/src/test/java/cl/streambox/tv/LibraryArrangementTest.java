package cl.streambox.tv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.Test;

public final class LibraryArrangementTest {
    private static final Set<String> DECODERS = new HashSet<>(Arrays.asList(
            "video/avc", "video/hevc", "audio/mp4a-latm", "audio/eac3"));

    private static VideoItem folder(String name) {
        return VideoItem.container("uuid:server", "folder:" + name, "0", name);
    }

    private static VideoItem video(String name, long size, String date, String codecs) {
        return VideoItem.video(
                "uuid:server",
                "video:" + name,
                "folder:root",
                name,
                null,
                null,
                "video/mp4",
                0L,
                new MediaInfo("1920x1080", 0L, 2L, size, date, codecs)
        );
    }

    private static List<String> names(List<VideoItem> items) {
        List<String> names = new ArrayList<>();
        for (VideoItem item : items) names.add(item.getName());
        return names;
    }

    @Test
    public void skipsFoldersAndOrdersVideosByNameIgnoringCase() {
        List<VideoItem> entries = Arrays.asList(
                folder("A"),
                video("zeta", 0L, "", ""),
                video("Alfa", 0L, "", "H.264"),
                video("beta", 0L, "", "")
        );

        List<VideoItem> arranged = LibraryArrangement.arrange(
                entries, PlayerSettings.SORT_NAME, true, null);

        assertEquals(Arrays.asList("Alfa", "beta", "zeta"), names(arranged));
    }

    @Test
    public void ordersMostRecentFirstUsingNameAsTieBreaker() {
        List<VideoItem> entries = Arrays.asList(
                video("antiguo", 0L, "2024-01-10", ""),
                video("nuevo-b", 0L, "2024-05-02", ""),
                video("nuevo-a", 0L, "2024-05-02", ""),
                video("medio", 0L, "2024-03-15", "")
        );

        List<VideoItem> arranged = LibraryArrangement.arrange(
                entries, PlayerSettings.SORT_RECENT, true, null);

        assertEquals(Arrays.asList("nuevo-a", "nuevo-b", "medio", "antiguo"), names(arranged));
    }

    @Test
    public void ordersLargestVideosFirst() {
        List<VideoItem> entries = Arrays.asList(
                video("pequeno", 1_000L, "", ""),
                video("grande", 9_000L, "", ""),
                video("mediano", 5_000L, "", "")
        );

        List<VideoItem> arranged = LibraryArrangement.arrange(
                entries, PlayerSettings.SORT_SIZE, true, null);

        assertEquals(Arrays.asList("grande", "mediano", "pequeno"), names(arranged));
    }

    @Test
    public void hidesUnplayableCodecsUnlessTheOptionAsksForThem() {
        List<VideoItem> entries = Arrays.asList(
                video("dts", 0L, "", "H.264 · DTS 5.1"),
                video("hevc", 0L, "", "HEVC · E-AC3 5.1"),
                video("sin-datos", 0L, "", "")
        );

        List<VideoItem> filtered = LibraryArrangement.arrange(
                entries, PlayerSettings.SORT_NAME, false, DECODERS);
        assertEquals(Arrays.asList("hevc", "sin-datos"), names(filtered));

        List<VideoItem> all = LibraryArrangement.arrange(
                entries, PlayerSettings.SORT_NAME, true, DECODERS);
        assertEquals(Arrays.asList("dts", "hevc", "sin-datos"), names(all));
    }

    @Test
    public void doesNotModifyTheRawFolderEntries() {
        VideoItem beta = video("beta", 0L, "", "");
        VideoItem alpha = video("alpha", 0L, "", "");
        List<VideoItem> entries = new ArrayList<>(Arrays.asList(beta, folder("C"), alpha));

        List<VideoItem> arranged = LibraryArrangement.arrange(
                entries, PlayerSettings.SORT_NAME, true, null);

        assertEquals(Arrays.asList("alpha", "beta"), names(arranged));
        assertEquals(Arrays.asList(beta.getName(), "C", alpha.getName()), names(entries));
        assertSame(beta, arranged.get(1));
    }
}

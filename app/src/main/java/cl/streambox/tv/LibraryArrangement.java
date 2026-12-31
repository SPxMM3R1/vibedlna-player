package cl.streambox.tv;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Orden y filtro de los videos de la carpeta abierta. Puro (sin Android) para probarlo en la JVM;
 * las carpetas nunca entran aquí: su orden alfabético lo fija la columna de carpetas.
 */
final class LibraryArrangement {
    private LibraryArrangement() {
    }

    /**
     * Videos de {@code entries} que la TV puede abrir (si {@code showUnplayable} es false) y en el
     * orden de {@code sortOrder}. Las carpetas se omiten y la lista de entrada no se modifica.
     */
    static List<VideoItem> arrange(
            List<VideoItem> entries,
            int sortOrder,
            boolean showUnplayable,
            Set<String> supportedDecoders
    ) {
        List<VideoItem> list = new ArrayList<>();
        Set<String> decoders = showUnplayable ? null : supportedDecoders;
        for (VideoItem entry : entries) {
            if (entry.isContainer()) continue;
            if (decoders != null && !DlnaMediaFormat.unsupportedCodecs(
                    entry.getMedia().codecs, decoders).isEmpty()) {
                continue;
            }
            list.add(entry);
        }
        Collections.sort(list, (left, right) -> {
            switch (sortOrder) {
                case PlayerSettings.SORT_RECENT: {
                    int compare = right.getMedia().date.compareTo(left.getMedia().date);
                    return compare != 0 ? compare : left.getName().compareToIgnoreCase(right.getName());
                }
                case PlayerSettings.SORT_SIZE:
                    return Long.compare(right.getMedia().sizeBytes, left.getMedia().sizeBytes);
                default:
                    return left.getName().compareToIgnoreCase(right.getName());
            }
        });
        return list;
    }
}

package cl.streambox.tv;

/**
 * Estado de foco y selección del panel «Audio y subtítulos»: qué columna manda, qué fila
 * tiene el foco real y qué pista está elegida en cada columna. Es lógica pura para poder
 * probar el recorrido D-pad (◀▶ columnas, ▲▼ filas, OK elige y el foco se queda) sin Android.
 */
final class TrackPanelState {
    static final int AUDIO = 0;
    static final int SUBTITLES = 1;

    private final int[] sizes = new int[2];
    private final int[] cursor = new int[2];
    private final int[] selected = new int[2];
    private int group = AUDIO;

    /** Abre el panel: foco en la pista de audio seleccionada (o la primera) y cursor por columna. */
    void open(int audioCount, int subtitleCount, int selectedAudio, int selectedSubtitle) {
        sizes[AUDIO] = Math.max(0, audioCount);
        sizes[SUBTITLES] = Math.max(0, subtitleCount);
        selected[AUDIO] = clamp(selectedAudio, sizes[AUDIO]);
        selected[SUBTITLES] = clamp(selectedSubtitle, sizes[SUBTITLES]);
        cursor[AUDIO] = selected[AUDIO];
        cursor[SUBTITLES] = selected[SUBTITLES];
        group = sizes[AUDIO] > 0 ? AUDIO : (sizes[SUBTITLES] > 0 ? SUBTITLES : AUDIO);
    }

    /**
     * Sincroniza con las pistas reales cuando Media3 avisa de un cambio: conserva columna y
     * cursor si siguen siendo válidos, actualiza la selección y sale de una columna vacía.
     */
    void sync(int audioCount, int subtitleCount, int selectedAudio, int selectedSubtitle) {
        sizes[AUDIO] = Math.max(0, audioCount);
        sizes[SUBTITLES] = Math.max(0, subtitleCount);
        selected[AUDIO] = clamp(selectedAudio, sizes[AUDIO]);
        selected[SUBTITLES] = clamp(selectedSubtitle, sizes[SUBTITLES]);
        cursor[AUDIO] = clamp(cursor[AUDIO], sizes[AUDIO]);
        cursor[SUBTITLES] = clamp(cursor[SUBTITLES], sizes[SUBTITLES]);
        if (sizes[group] <= 0) {
            int other = group == AUDIO ? SUBTITLES : AUDIO;
            if (sizes[other] > 0) {
                group = other;
                cursor[group] = selected[group];
            }
        }
    }

    /** ◀▶ cambian de columna; si la columna destino está vacía, el foco se queda donde está. */
    boolean moveHorizontal(int dx) {
        if (dx == 0) return false;
        int target = dx > 0 ? SUBTITLES : AUDIO;
        if (sizes[target] <= 0) return false;
        group = target;
        cursor[group] = clamp(cursor[group], sizes[group]);
        return true;
    }

    /** ▲▼ mueven el foco dentro de la columna activa, con tope en la primera y la última fila. */
    boolean moveVertical(int dy) {
        if (dy == 0 || sizes[group] <= 0) return false;
        int next = clamp(cursor[group] + dy, sizes[group]);
        if (next == cursor[group]) return false;
        cursor[group] = next;
        return true;
    }

    /** OK elige la fila enfocada en la columna activa; el panel sigue abierto. */
    boolean select() {
        if (sizes[group] <= 0) return false;
        selected[group] = cursor[group];
        return true;
    }

    /** Fija columna y fila (p. ej. al recibir el foco real una fila); acota índices. */
    boolean focus(int targetGroup, int index) {
        if (targetGroup != AUDIO && targetGroup != SUBTITLES) return false;
        if (sizes[targetGroup] <= 0) return false;
        group = targetGroup;
        cursor[group] = clamp(index, sizes[group]);
        return true;
    }

    int group() {
        return group;
    }

    int cursor() {
        return cursor[group];
    }

    int cursor(int targetGroup) {
        return cursor[targetGroup];
    }

    int selected(int targetGroup) {
        return selected[targetGroup];
    }

    int count(int targetGroup) {
        return sizes[targetGroup];
    }

    private static int clamp(int index, int size) {
        if (size <= 0) return 0;
        return Math.max(0, Math.min(index, size - 1));
    }
}

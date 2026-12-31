package cl.streambox.tv;

/**
 * Estado puro de la búsqueda de actualizaciones, sin Android: un único chequeo automático, una
 * sola consulta en curso, aviso al usuario solo cuando la pidió y oferta diferida que se consume
 * una vez. Se usa desde el hilo principal, igual que la UI que lo controla.
 */
final class UpdateCheckState {
    private boolean autoStarted;
    private boolean inFlight;
    private boolean manualFeedback;
    private boolean offerDeferred;

    /**
     * Registra una solicitud. Devuelve true si debe lanzarse la consulta al repositorio. Una
     * solicitud manual durante otra consulta no lanza una segunda: marca que su resultado debe
     * anunciarse. El chequeo automático solo se admite una vez.
     */
    boolean begin(boolean manual) {
        if (manual) {
            manualFeedback = true;
            if (inFlight) return false;
            inFlight = true;
            return true;
        }
        if (autoStarted) return false;
        autoStarted = true;
        if (inFlight) return false;
        inFlight = true;
        return true;
    }

    /**
     * Termina la consulta en curso. Devuelve true si hay que anunciar al usuario que no hay
     * actualización o que la consulta falló, porque la pidió manualmente (aunque otra consulta
     * estuviera ya en curso).
     */
    boolean finish() {
        if (!inFlight) return false;
        inFlight = false;
        boolean feedback = manualFeedback;
        manualFeedback = false;
        return feedback;
    }

    /** Deja la oferta de actualización para el primer {@code onResume}. */
    void deferOffer() {
        offerDeferred = true;
    }

    /** Consume la oferta diferida: devuelve true una sola vez si seguía pendiente. */
    boolean takeDeferredOffer() {
        boolean deferred = offerDeferred;
        offerDeferred = false;
        return deferred;
    }

    void clearDeferredOffer() {
        offerDeferred = false;
    }
}

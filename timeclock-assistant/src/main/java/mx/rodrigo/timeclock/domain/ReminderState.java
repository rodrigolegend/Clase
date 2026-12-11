package mx.rodrigo.timeclock.domain;

/**
 * Estados de un aviso. La especificacion exige distinguir explicitamente
 * "aviso enviado" de "asistencia confirmada por la persona" y de
 * "marcaje verificado en el portal corporativo".
 */
public enum ReminderState {

    /** El aviso se registro pero todavia no se envio. */
    PENDING("pendiente"),

    /** El aviso se envio al canal configurado. No implica nada mas. */
    NOTIFIED("avisado"),

    /** La persona confirmo la accion. NO equivale a un marcaje corporativo. */
    CONFIRMED("confirmado por ti"),

    /**
     * Se comprobo el marcaje en el portal corporativo. Reservado para una
     * futura integracion autorizada: hoy ningun codigo produce este estado.
     */
    VERIFIED("verificado en el portal"),

    /** La persona indico que hoy no aplica (vacaciones, permiso, etc.). */
    SKIPPED("omitido"),

    /**
     * La hora paso fuera del margen de tolerancia sin que el servicio
     * estuviera activo. No se envia aviso ni se registra retroactivamente.
     */
    MISSED("no avisado (fuera de margen)");

    private final String etiqueta;

    ReminderState(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String etiqueta() {
        return etiqueta;
    }

    public boolean esperaRespuesta() {
        return this == PENDING || this == NOTIFIED;
    }
}

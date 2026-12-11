package mx.rodrigo.timeclock.domain;

/**
 * Los cuatro eventos de la jornada. La etiqueta del portal corresponde a los
 * botones observados en la captura de Time Clock (Dynamics 365) y se usa solo
 * como texto informativo en los avisos: este servicio no automatiza marcajes.
 */
public enum EventType {

    CLOCK_IN("Entrada", "Clock in"),
    LUNCH_START("Inicio de comida", "Pause start - Lunch"),
    LUNCH_END("Fin de comida", "Pause end"),
    CLOCK_OUT("Salida", "Clock out");

    private final String etiqueta;
    private final String botonPortal;

    EventType(String etiqueta, String botonPortal) {
        this.etiqueta = etiqueta;
        this.botonPortal = botonPortal;
    }

    public String etiqueta() {
        return etiqueta;
    }

    public String botonPortal() {
        return botonPortal;
    }
}

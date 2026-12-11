package mx.rodrigo.timeclock.notify;

import mx.rodrigo.timeclock.domain.Reminder;

/**
 * Canal de avisos. La abstraccion existe para poder probar el planificador
 * con un notificador falso, sin enviar nada a ningun servicio real.
 */
public interface Notifier {

    /**
     * Envia el aviso de un evento.
     *
     * @param reminder aviso a enviar
     * @param repeat   true si es un recordatorio adicional del mismo evento
     */
    void remind(Reminder reminder, boolean repeat);

    /** Envia un mensaje informativo suelto. */
    void info(String text);
}

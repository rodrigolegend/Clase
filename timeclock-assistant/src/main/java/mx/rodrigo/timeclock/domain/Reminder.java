package mx.rodrigo.timeclock.domain;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Un aviso de la jornada. La clave unica es (fecha local, tipo de evento),
 * lo que impide duplicados aunque el servicio se reinicie varias veces.
 *
 * @param localDate   fecha local en la zona configurada
 * @param type        evento de la jornada
 * @param state       estado actual del aviso
 * @param scheduledAt instante en que correspondia avisar
 * @param notifiedAt  instante del ultimo envio, o null
 * @param confirmedAt instante en que la persona confirmo, o null
 * @param verifiedAt  instante de verificacion en el portal, o null
 * @param notifyCount numero de envios realizados
 */
public record Reminder(
        LocalDate localDate,
        EventType type,
        ReminderState state,
        Instant scheduledAt,
        Instant notifiedAt,
        Instant confirmedAt,
        Instant verifiedAt,
        int notifyCount) {
}

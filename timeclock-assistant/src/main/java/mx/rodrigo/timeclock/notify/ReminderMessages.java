package mx.rodrigo.timeclock.notify;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import mx.rodrigo.timeclock.config.TimeclockProperties;
import mx.rodrigo.timeclock.domain.Reminder;
import org.springframework.stereotype.Component;

/**
 * Textos de los avisos. Se mantiene aparte del canal para que el mismo
 * mensaje valga para Telegram, para el log o para cualquier canal futuro.
 */
@Component
public class ReminderMessages {

    static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final TimeclockProperties properties;

    public ReminderMessages(TimeclockProperties properties) {
        this.properties = properties;
    }

    /** Formatea un instante como hora local de la zona configurada. */
    public String hora(java.time.Instant instant) {
        return instant.atZone(properties.zone()).format(HORA);
    }

    public String reminder(Reminder reminder, boolean repeat) {
        ZoneId zone = properties.zone();
        String prevista = reminder.scheduledAt().atZone(zone).format(HORA);
        StringBuilder sb = new StringBuilder();
        sb.append(repeat ? "Segundo aviso: " : "Recordatorio: ")
                .append(reminder.type().etiqueta())
                .append(" (")
                .append(prevista)
                .append(")\n")
                .append(reminder.localDate().format(FECHA))
                .append("\n\nEn el portal corresponde al boton \"")
                .append(reminder.type().botonPortal())
                .append("\".");
        if (!properties.getPortalUrl().isBlank()) {
            sb.append("\n").append(properties.getPortalUrl());
        }
        return sb.toString();
    }

    public String confirmed(Reminder reminder, java.time.Instant at) {
        String hora = at.atZone(properties.zone()).format(HORA);
        return reminder.type().etiqueta() + " confirmada a las " + hora + ".\n"
                + "Queda registrada tu confirmacion, no un marcaje verificado "
                + "en el portal corporativo. Recuerda pulsar \""
                + reminder.type().botonPortal() + "\" en Time Clock.";
    }

    public String skipped(Reminder reminder) {
        return "Listo, no vuelvo a avisar de " + reminder.type().etiqueta().toLowerCase()
                + " hoy.";
    }

    public String snoozed(Reminder reminder) {
        long minutos = properties.getRepeatAfter().toMinutes();
        return "De acuerdo, te aviso otra vez en " + minutos + " minutos.";
    }
}

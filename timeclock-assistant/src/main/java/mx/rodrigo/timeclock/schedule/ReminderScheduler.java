package mx.rodrigo.timeclock.schedule;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

import mx.rodrigo.timeclock.config.TimeclockProperties;
import mx.rodrigo.timeclock.domain.EventType;
import mx.rodrigo.timeclock.domain.Reminder;
import mx.rodrigo.timeclock.domain.ReminderState;
import mx.rodrigo.timeclock.notify.Notifier;
import mx.rodrigo.timeclock.storage.ReminderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Nucleo del servicio. En lugar de programar cuatro tareas al arrancar, revisa
 * el estado cada pocos segundos y decide que falta. Asi un reinicio no pierde
 * ni duplica avisos: la base de datos es la unica fuente de verdad.
 *
 * <p>Nunca registra marcajes ni actividad en el portal corporativo.
 */
@Component
public class ReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReminderScheduler.class);

    private final TimeclockProperties properties;
    private final ReminderRepository reminders;
    private final WorkCalendar calendar;
    private final Notifier notifier;
    private final Clock clock;

    public ReminderScheduler(TimeclockProperties properties,
                             ReminderRepository reminders,
                             WorkCalendar calendar,
                             Notifier notifier,
                             Clock clock) {
        this.properties = properties;
        this.reminders = reminders;
        this.calendar = calendar;
        this.notifier = notifier;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${timeclock.tick:PT30S}")
    public void tick() {
        try {
            runAt(clock.instant());
        } catch (RuntimeException e) {
            log.error("Fallo al revisar los avisos: {}", e.getMessage());
        }
    }

    /**
     * Revision idempotente del dia en curso. Expuesta para poder probarla con
     * un reloj simulado.
     */
    public void runAt(Instant now) {
        ZoneId zone = properties.zone();
        LocalDate today = now.atZone(zone).toLocalDate();

        String skip = calendar.reasonToSkip(today);
        if (skip != null) {
            log.debug("{}: sin avisos ({})", today, skip);
            return;
        }

        for (EventType type : EventType.values()) {
            LocalTime at = properties.getSchedule().get(type);
            if (at == null) {
                continue;
            }
            Instant scheduled = today.atTime(at).atZone(zone).toInstant();
            if (now.isBefore(scheduled)) {
                continue;
            }
            reminders.find(today, type).ifPresentOrElse(
                    existing -> maybeRepeat(existing, now),
                    () -> firstNotice(today, type, scheduled, now));
        }
    }

    /**
     * Primer aviso del evento. Si la hora ya quedo fuera del margen de
     * tolerancia, se registra como MISSED sin enviar nada: la especificacion
     * prohibe recuperar marcajes vencidos y registrar retroactivamente.
     */
    private void firstNotice(LocalDate date, EventType type, Instant scheduled, Instant now) {
        Duration lateness = Duration.between(scheduled, now);
        boolean late = lateness.compareTo(properties.getLateGrace()) > 0;

        if (late) {
            reminders.claim(new Reminder(date, type, ReminderState.MISSED,
                    scheduled, null, null, null, 0));
            log.info("{} {}: fuera de margen por {} min, no se avisa",
                    date, type, lateness.toMinutes());
            return;
        }

        Reminder reminder = new Reminder(date, type, ReminderState.NOTIFIED,
                scheduled, now, null, null, 1);
        if (!reminders.claim(reminder)) {
            // Otra ejecucion gano la carrera; no se envia nada.
            return;
        }
        send(reminder, false);
    }

    /**
     * Reenvio de un aviso que sigue sin respuesta.
     *
     * <p>Las repeticiones se limitan a una ventana corta tras el ultimo envio.
     * Sin ese limite, un aviso de la entrada que quedara sin confirmar se
     * repetiria horas despues, ya sin sentido. La ventana se mide desde el
     * ultimo envio, de modo que postergar un aviso siempre lo reactiva.
     */
    private void maybeRepeat(Reminder existing, Instant now) {
        if (existing.state() != ReminderState.NOTIFIED) {
            return;
        }
        if (existing.notifyCount() >= properties.getMaxReminders()) {
            return;
        }
        Instant last = existing.notifiedAt() == null ? existing.scheduledAt() : existing.notifiedAt();
        Duration sinceLast = Duration.between(last, now);
        if (sinceLast.compareTo(properties.getRepeatAfter()) < 0) {
            return;
        }
        if (sinceLast.compareTo(properties.repeatWindow()) > 0) {
            log.debug("{} {}: aviso antiguo ({} min sin respuesta), no se repite",
                    existing.localDate(), existing.type(), sinceLast.toMinutes());
            return;
        }
        int count = existing.notifyCount() + 1;
        reminders.markNotified(existing.localDate(), existing.type(), now, count);
        send(existing, true);
    }

    /**
     * El envio va despues de reservar la fila para que un fallo del canal no
     * produzca avisos repetidos. Si el envio falla, el reintento llega por la
     * via normal de repeticion.
     */
    private void send(Reminder reminder, boolean repeat) {
        try {
            notifier.remind(reminder, repeat);
        } catch (RuntimeException e) {
            log.error("No se pudo enviar el aviso de {} {}: {}",
                    reminder.localDate(), reminder.type(), e.getMessage());
        }
    }
}

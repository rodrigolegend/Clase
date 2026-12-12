package mx.rodrigo.timeclock.schedule;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import mx.rodrigo.timeclock.config.TimeclockProperties;
import mx.rodrigo.timeclock.domain.EventType;
import mx.rodrigo.timeclock.domain.Reminder;
import mx.rodrigo.timeclock.notify.ReminderMessages;
import mx.rodrigo.timeclock.storage.PauseRepository;
import mx.rodrigo.timeclock.storage.ReminderRepository;
import mx.rodrigo.timeclock.storage.SessionLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Acciones que la persona dispara desde el canal de avisos: confirmar, omitir,
 * postergar, consultar el dia y suspender avisos.
 *
 * <p>Confirmar registra la hora real de la accion confirmada. No declara en
 * ningun caso un marcaje corporativo exitoso.
 */
@Service
public class AssistantService {

    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);

    private final TimeclockProperties properties;
    private final ReminderRepository reminders;
    private final PauseRepository pauses;
    private final ReminderMessages messages;
    private final WorkCalendar calendar;
    private final ReminderSchedule schedule;
    private final SessionLogRepository sessionLog;
    private final SessionReport sessionReport;
    private final Clock clock;

    public AssistantService(TimeclockProperties properties,
                            ReminderRepository reminders,
                            PauseRepository pauses,
                            ReminderMessages messages,
                            WorkCalendar calendar,
                            ReminderSchedule schedule,
                            SessionLogRepository sessionLog,
                            Clock clock) {
        this.properties = properties;
        this.reminders = reminders;
        this.pauses = pauses;
        this.messages = messages;
        this.calendar = calendar;
        this.schedule = schedule;
        this.sessionLog = sessionLog;
        this.sessionReport = new SessionReport(properties);
        this.clock = clock;
    }

    public LocalDate today() {
        return clock.instant().atZone(properties.zone()).toLocalDate();
    }

    public String confirm(LocalDate date, EventType type) {
        Instant now = clock.instant();
        Optional<Reminder> found = reminders.find(date, type);
        if (found.isEmpty()) {
            return "No tengo un aviso de " + type.etiqueta().toLowerCase() + " para esa fecha.";
        }
        Reminder reminder = found.get();
        if (!reminders.markConfirmed(date, type, now)) {
            return type.etiqueta() + " ya estaba registrada como "
                    + reminder.state().etiqueta() + ".";
        }
        log.info("{} {}: confirmado por la persona", date, type);
        return messages.confirmed(reminder, now);
    }

    public String skip(LocalDate date, EventType type) {
        Optional<Reminder> found = reminders.find(date, type);
        if (found.isEmpty() || !reminders.markSkipped(date, type)) {
            return "Ese aviso ya no esta pendiente.";
        }
        return messages.skipped(found.get());
    }

    public String snooze(LocalDate date, EventType type) {
        Optional<Reminder> found = reminders.find(date, type);
        if (found.isEmpty() || !reminders.snooze(date, type, clock.instant())) {
            return "Ese aviso ya no esta pendiente.";
        }
        return messages.snoozed(found.get());
    }

    /** Resumen del dia: horario previsto y estado de cada evento. */
    public String status() {
        LocalDate date = today();
        StringBuilder sb = new StringBuilder("Estado de ")
                .append(date).append("\n");
        String skip = calendar.reasonToSkip(date);
        if (skip != null) {
            sb.append("Hoy no hay avisos: ").append(skip).append("\n");
        }
        List<Reminder> hoy = reminders.findByDate(date);
        for (EventType type : EventType.values()) {
            LocalTime at = schedule.localTime(date, type).orElse(null);
            if (at == null) {
                continue;
            }
            sb.append("\n").append(at).append("  ").append(type.etiqueta()).append(": ");
            Optional<Reminder> r = hoy.stream().filter(x -> x.type() == type).findFirst();
            if (r.isEmpty()) {
                sb.append("sin avisar todavia");
            } else {
                sb.append(r.get().state().etiqueta());
                Instant confirmed = r.get().confirmedAt();
                if (confirmed != null) {
                    sb.append(" a las ").append(messages.hora(confirmed));
                }
            }
        }
        sb.append("\n\nNingun estado de esta lista equivale a un marcaje "
                + "verificado en el portal corporativo.");
        return sb.toString();
    }

    public String pause(LocalDate start, LocalDate end, String reason) {
        if (end.isBefore(start)) {
            return "La fecha final es anterior a la inicial.";
        }
        pauses.add(start, end, reason, clock.instant());
        return "Avisos suspendidos del " + start + " al " + end + ".";
    }

    public String resume(LocalDate date) {
        int removed = pauses.removeCovering(date);
        return removed == 0
                ? "No habia ninguna suspension que cubriera el " + date + "."
                : "Avisos reactivados para el " + date + ".";
    }

    /**
     * Anota que el portal volvio a pedir inicio de sesion y MFA. Es la forma
     * de medir con datos propios cuanto aguanta la sesion.
     */
    public String recordRelogin(String note) {
        Instant now = clock.instant();
        List<SessionLogRepository.Entry> previas = sessionLog.all();
        sessionLog.add(now, note);
        if (previas.isEmpty()) {
            return "Primera reautenticacion anotada (" + messages.hora(now) + ")."
                    + " A partir de la siguiente ya puedo medir cuanto aguanto la sesion.";
        }
        Instant anterior = previas.getLast().at();
        String transcurrido = SessionReport.formato(java.time.Duration.between(anterior, now));
        return "Reautenticacion anotada (" + messages.hora(now) + ")."
                + " La sesion anterior aguanto " + transcurrido + ".";
    }

    /** Informe de duracion de sesion a partir de lo registrado. */
    public String sessionSummary() {
        return sessionReport.render(sessionLog.all());
    }

    public String pauseList() {
        List<PauseRepository.Pause> list = pauses.listFrom(today());
        if (list.isEmpty()) {
            return "No hay suspensiones activas ni futuras.";
        }
        StringBuilder sb = new StringBuilder("Suspensiones:");
        for (PauseRepository.Pause p : list) {
            sb.append("\n").append(p.start()).append(" a ").append(p.end());
            if (p.reason() != null && !p.reason().isBlank()) {
                sb.append(" (").append(p.reason()).append(")");
            }
        }
        return sb.toString();
    }
}

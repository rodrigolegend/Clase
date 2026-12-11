package mx.rodrigo.timeclock.storage;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import mx.rodrigo.timeclock.domain.EventType;
import mx.rodrigo.timeclock.domain.Reminder;
import mx.rodrigo.timeclock.domain.ReminderState;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * Persistencia de avisos. La clave primaria (local_date, event_type) es lo que
 * garantiza que un reinicio no duplique avisos: {@link #claim} usa
 * INSERT OR IGNORE, de modo que solo el primer intento gana.
 */
@Repository
public class ReminderRepository {

    private static final RowMapper<Reminder> MAPPER = ReminderRepository::map;

    private final JdbcTemplate jdbc;

    public ReminderRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static Reminder map(ResultSet rs, int rowNum) throws SQLException {
        return new Reminder(
                LocalDate.parse(rs.getString("local_date")),
                EventType.valueOf(rs.getString("event_type")),
                ReminderState.valueOf(rs.getString("state")),
                instant(rs.getString("scheduled_at")),
                instant(rs.getString("notified_at")),
                instant(rs.getString("confirmed_at")),
                instant(rs.getString("verified_at")),
                rs.getInt("notify_count"));
    }

    private static Instant instant(String value) {
        return value == null ? null : Instant.parse(value);
    }

    private static String text(Instant value) {
        return value == null ? null : value.toString();
    }

    public Optional<Reminder> find(LocalDate date, EventType type) {
        List<Reminder> rows = jdbc.query(
                "SELECT * FROM reminders WHERE local_date = ? AND event_type = ?",
                MAPPER, date.toString(), type.name());
        return rows.stream().findFirst();
    }

    public List<Reminder> findByDate(LocalDate date) {
        return jdbc.query("SELECT * FROM reminders WHERE local_date = ? ORDER BY scheduled_at",
                MAPPER, date.toString());
    }

    /**
     * Reserva el aviso de forma atomica.
     *
     * @return true si esta llamada creo la fila; false si ya existia, en cuyo
     *         caso no se debe enviar nada.
     */
    public boolean claim(Reminder reminder) {
        int rows = jdbc.update("""
                        INSERT OR IGNORE INTO reminders
                            (local_date, event_type, state, scheduled_at, notified_at,
                             confirmed_at, verified_at, notify_count)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                reminder.localDate().toString(),
                reminder.type().name(),
                reminder.state().name(),
                text(reminder.scheduledAt()),
                text(reminder.notifiedAt()),
                text(reminder.confirmedAt()),
                text(reminder.verifiedAt()),
                reminder.notifyCount());
        return rows == 1;
    }

    public void markNotified(LocalDate date, EventType type, Instant at, int notifyCount) {
        jdbc.update("""
                        UPDATE reminders
                           SET state = ?, notified_at = ?, notify_count = ?
                         WHERE local_date = ? AND event_type = ?
                        """,
                ReminderState.NOTIFIED.name(), text(at), notifyCount,
                date.toString(), type.name());
    }

    /**
     * Registra la confirmacion de la persona con la hora real de la accion.
     * Solo aplica si el aviso sigue esperando respuesta, de modo que una
     * doble pulsacion del boton no sobrescribe la hora original.
     */
    public boolean markConfirmed(LocalDate date, EventType type, Instant at) {
        int rows = jdbc.update("""
                        UPDATE reminders
                           SET state = ?, confirmed_at = ?
                         WHERE local_date = ? AND event_type = ? AND state IN (?, ?)
                        """,
                ReminderState.CONFIRMED.name(), text(at),
                date.toString(), type.name(),
                ReminderState.PENDING.name(), ReminderState.NOTIFIED.name());
        return rows == 1;
    }

    public boolean markSkipped(LocalDate date, EventType type) {
        int rows = jdbc.update("""
                        UPDATE reminders
                           SET state = ?
                         WHERE local_date = ? AND event_type = ? AND state IN (?, ?)
                        """,
                ReminderState.SKIPPED.name(),
                date.toString(), type.name(),
                ReminderState.PENDING.name(), ReminderState.NOTIFIED.name());
        return rows == 1;
    }

    /**
     * Posterga el aviso: reinicia el contador de envios para que el
     * planificador vuelva a insistir tras el intervalo de repeticion.
     */
    public boolean snooze(LocalDate date, EventType type, Instant at) {
        int rows = jdbc.update("""
                        UPDATE reminders
                           SET notified_at = ?, notify_count = 0
                         WHERE local_date = ? AND event_type = ? AND state = ?
                        """,
                text(at), date.toString(), type.name(), ReminderState.NOTIFIED.name());
        return rows == 1;
    }
}

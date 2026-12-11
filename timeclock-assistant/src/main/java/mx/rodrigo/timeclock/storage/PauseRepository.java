package mx.rodrigo.timeclock.storage;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Suspension de avisos por vacaciones, festivos puntuales, enfermedad o
 * cambios de jornada. Se guarda como rangos de fechas inclusivos.
 */
@Repository
public class PauseRepository {

    private final JdbcTemplate jdbc;

    public PauseRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean isPaused(LocalDate date) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pauses WHERE start_date <= ? AND end_date >= ?",
                Integer.class, date.toString(), date.toString());
        return count != null && count > 0;
    }

    public void add(LocalDate start, LocalDate end, String reason, Instant now) {
        jdbc.update("INSERT INTO pauses (start_date, end_date, reason, created_at) VALUES (?, ?, ?, ?)",
                start.toString(), end.toString(), reason, now.toString());
    }

    /** Elimina cualquier pausa que cubra la fecha indicada. */
    public int removeCovering(LocalDate date) {
        return jdbc.update("DELETE FROM pauses WHERE start_date <= ? AND end_date >= ?",
                date.toString(), date.toString());
    }

    public List<Pause> listFrom(LocalDate date) {
        return jdbc.query("SELECT start_date, end_date, reason FROM pauses WHERE end_date >= ? ORDER BY start_date",
                (rs, n) -> new Pause(
                        LocalDate.parse(rs.getString("start_date")),
                        LocalDate.parse(rs.getString("end_date")),
                        rs.getString("reason")),
                date.toString());
    }

    public record Pause(LocalDate start, LocalDate end, String reason) {
    }
}

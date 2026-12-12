package mx.rodrigo.timeclock.storage;

import java.time.Instant;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Bitacora de reautenticaciones. Cada vez que el portal corporativo vuelve a
 * pedir inicio de sesion y MFA, se anota el momento. Con unos dias de datos se
 * puede responder con hechos cuanto aguanta la sesion, en lugar de suponerlo.
 *
 * <p>Solo se guarda la hora y una nota escrita por la persona. Nunca
 * credenciales, cookies, tokens ni identificadores corporativos.
 */
@Repository
public class SessionLogRepository {

    private final JdbcTemplate jdbc;

    public SessionLogRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void add(Instant at, String note) {
        jdbc.update("INSERT INTO session_events (happened_at, note) VALUES (?, ?)",
                at.toString(), note == null || note.isBlank() ? null : note.trim());
    }

    /** Reautenticaciones de la mas antigua a la mas reciente. */
    public List<Entry> all() {
        return jdbc.query("SELECT happened_at, note FROM session_events ORDER BY happened_at",
                (rs, n) -> new Entry(Instant.parse(rs.getString("happened_at")),
                        rs.getString("note")));
    }

    public record Entry(Instant at, String note) {
    }
}

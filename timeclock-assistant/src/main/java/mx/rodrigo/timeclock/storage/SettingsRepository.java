package mx.rodrigo.timeclock.storage;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Valores pequenos de estado interno, como el desplazamiento de updates de
 * Telegram, para no reprocesar mensajes tras un reinicio.
 */
@Repository
public class SettingsRepository {

    private final JdbcTemplate jdbc;

    public SettingsRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<String> get(String key) {
        List<String> rows = jdbc.queryForList(
                "SELECT value FROM settings WHERE key = ?", String.class, key);
        return rows.stream().findFirst();
    }

    public void put(String key, String value) {
        jdbc.update("""
                INSERT INTO settings (key, value) VALUES (?, ?)
                ON CONFLICT(key) DO UPDATE SET value = excluded.value
                """, key, value);
    }

    public long getLong(String key, long fallback) {
        return get(key).map(Long::parseLong).orElse(fallback);
    }
}

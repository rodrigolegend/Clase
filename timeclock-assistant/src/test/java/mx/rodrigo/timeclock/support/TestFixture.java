package mx.rodrigo.timeclock.support;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.ZoneId;

import mx.rodrigo.timeclock.config.TimeclockProperties;
import mx.rodrigo.timeclock.notify.ReminderMessages;
import mx.rodrigo.timeclock.schedule.AssistantService;
import mx.rodrigo.timeclock.schedule.ReminderSchedule;
import mx.rodrigo.timeclock.schedule.ReminderScheduler;
import mx.rodrigo.timeclock.schedule.WorkCalendar;
import mx.rodrigo.timeclock.storage.PauseRepository;
import mx.rodrigo.timeclock.storage.ReminderRepository;
import mx.rodrigo.timeclock.storage.SessionLogRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * Monta el servicio completo contra una base de datos SQLite temporal, sin
 * levantar el contexto de Spring y sin ningun canal real de avisos.
 */
public class TestFixture {

    public final TimeclockProperties properties = new TimeclockProperties();
    public final JdbcTemplate jdbc;
    public final ReminderRepository reminders;
    public final PauseRepository pauses;
    public final WorkCalendar calendar;
    public final ReminderSchedule schedule;
    public final SessionLogRepository sessionLog;
    public final RecordingNotifier notifier = new RecordingNotifier();
    public final MutableClock clock;
    public final ReminderScheduler scheduler;
    public final AssistantService assistant;

    public TestFixture(Path dbFile, String isoLocalDateTime) {
        // Variacion de minutos desactivada: las pruebas de horario necesitan
        // horas exactas. La variacion tiene su propia prueba.
        properties.setJitter(java.time.Duration.ZERO);

        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:sqlite:" + dbFile.toAbsolutePath());
        ds.setDriverClassName("org.sqlite.JDBC");
        this.jdbc = new JdbcTemplate(ds);
        // El driver de SQLite ejecuta una sentencia por llamada.
        for (String statement : readSchema().split(";")) {
            if (!statement.isBlank()) {
                jdbc.execute(statement);
            }
        }

        ZoneId zone = ZoneId.of(properties.getTimezone());
        this.clock = MutableClock.at(isoLocalDateTime, zone);
        this.reminders = new ReminderRepository(jdbc);
        this.pauses = new PauseRepository(jdbc);
        this.sessionLog = new SessionLogRepository(jdbc);
        this.calendar = new WorkCalendar(properties, pauses);
        this.schedule = new ReminderSchedule(properties);
        ReminderMessages messages = new ReminderMessages(properties);
        this.scheduler = new ReminderScheduler(
                properties, reminders, calendar, schedule, notifier, clock);
        this.assistant = new AssistantService(
                properties, reminders, pauses, messages, calendar, schedule, sessionLog, clock);
    }

    /** Simula un reinicio: nuevo planificador sobre la misma base de datos. */
    public ReminderScheduler restartedScheduler() {
        return new ReminderScheduler(
                properties, reminders, calendar, schedule, notifier, clock);
    }

    public void tick() {
        scheduler.runAt(clock.instant());
    }

    private static String readSchema() {
        try (InputStream in = TestFixture.class.getResourceAsStream("/schema.sql")) {
            if (in == null) {
                throw new IllegalStateException("No se encontro schema.sql");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}

package mx.rodrigo.timeclock.config;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import mx.rodrigo.timeclock.domain.EventType;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Toda la configuracion operativa llega por variables de entorno. No hay
 * ningun secreto corporativo aqui: ni contrasenas, ni cookies, ni tokens
 * de Dynamics. Solo el token del bot de Telegram, que es personal.
 */
@ConfigurationProperties(prefix = "timeclock")
public class TimeclockProperties {

    /** Zona horaria para interpretar los horarios y la fecha local. */
    private String timezone = "America/Mexico_City";

    /** URL del portal de fichaje. Se envia como enlace en los avisos. */
    private String portalUrl = "";

    /** Horas locales de cada evento. */
    private Map<EventType, LocalTime> schedule = defaultSchedule();

    /** Dias laborables. */
    private Set<DayOfWeek> workDays = EnumSet.of(
            DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY,
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);

    /** Festivos y dias excluidos de forma fija. */
    private Set<LocalDate> holidays = new LinkedHashSet<>();

    /**
     * Margen de tolerancia tras la hora prevista. Si el servicio arranca
     * dentro del margen, el aviso se envia marcado como tardio; si arranca
     * despues, el aviso se registra como MISSED y no se envia.
     */
    private Duration lateGrace = Duration.ofMinutes(15);

    /** Tiempo hasta reenviar un aviso sin confirmar. */
    private Duration repeatAfter = Duration.ofMinutes(10);

    /** Numero maximo de envios por evento antes de dejar de insistir. */
    private int maxReminders = 2;

    /**
     * Variacion maxima de minutos sobre la hora configurada, hacia adelante.
     * Con PT5M, el aviso de las 09:00 llega entre 09:00 y 09:05. El valor es
     * fijo para cada dia y evento, no cambia entre revisiones.
     */
    private Duration jitter = Duration.ofMinutes(5);

    /**
     * Rangos de fechas sin avisos, para dejar estipuladas las vacaciones por
     * adelantado. Formato: AAAA-MM-DD..AAAA-MM-DD, separados por coma.
     */
    private List<String> vacations = new ArrayList<>();

    private final Telegram telegram = new Telegram();

    private static Map<EventType, LocalTime> defaultSchedule() {
        Map<EventType, LocalTime> map = new EnumMap<>(EventType.class);
        map.put(EventType.CLOCK_IN, LocalTime.of(9, 0));
        map.put(EventType.LUNCH_START, LocalTime.of(14, 0));
        map.put(EventType.LUNCH_END, LocalTime.of(16, 0));
        map.put(EventType.CLOCK_OUT, LocalTime.of(19, 0));
        return map;
    }

    public ZoneId zone() {
        return ZoneId.of(timezone);
    }

    /**
     * Ventana maxima para repetir un aviso, medida desde el ultimo envio.
     * Pasado ese tiempo el aviso se considera antiguo y se deja de insistir,
     * en lugar de reaparecer horas despues.
     */
    public Duration repeatWindow() {
        return repeatAfter.multipliedBy(3);
    }

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }

    public String getPortalUrl() {
        return portalUrl;
    }

    public void setPortalUrl(String portalUrl) {
        this.portalUrl = portalUrl;
    }

    public Map<EventType, LocalTime> getSchedule() {
        return schedule;
    }

    public void setSchedule(Map<EventType, LocalTime> schedule) {
        this.schedule = schedule;
    }

    public Set<DayOfWeek> getWorkDays() {
        return workDays;
    }

    public void setWorkDays(Set<DayOfWeek> workDays) {
        this.workDays = workDays;
    }

    public Set<LocalDate> getHolidays() {
        return holidays;
    }

    public void setHolidays(Set<LocalDate> holidays) {
        this.holidays = holidays;
    }

    public Duration getLateGrace() {
        return lateGrace;
    }

    public void setLateGrace(Duration lateGrace) {
        this.lateGrace = lateGrace;
    }

    public Duration getRepeatAfter() {
        return repeatAfter;
    }

    public void setRepeatAfter(Duration repeatAfter) {
        this.repeatAfter = repeatAfter;
    }

    public int getMaxReminders() {
        return maxReminders;
    }

    public void setMaxReminders(int maxReminders) {
        this.maxReminders = maxReminders;
    }

    public Duration getJitter() {
        return jitter;
    }

    public void setJitter(Duration jitter) {
        this.jitter = jitter;
    }

    public List<String> getVacations() {
        return vacations;
    }

    public void setVacations(List<String> vacations) {
        this.vacations = vacations;
    }

    /**
     * Rangos de vacaciones ya interpretados. Un rango mal escrito se ignora
     * en lugar de impedir el arranque, pero se avisa en el log.
     */
    public List<DateRange> vacationRanges() {
        List<DateRange> ranges = new ArrayList<>();
        for (String raw : vacations) {
            String entry = raw == null ? "" : raw.trim();
            if (entry.isEmpty()) {
                continue;
            }
            String[] parts = entry.split("\\.\\.");
            try {
                LocalDate start = LocalDate.parse(parts[0].trim());
                LocalDate end = parts.length > 1 ? LocalDate.parse(parts[1].trim()) : start;
                if (!end.isBefore(start)) {
                    ranges.add(new DateRange(start, end));
                }
            } catch (RuntimeException e) {
                // Se ignora el rango invalido; WorkCalendar lo registra.
            }
        }
        return ranges;
    }

    /** Rango de fechas inclusivo. */
    public record DateRange(LocalDate start, LocalDate end) {
        public boolean covers(LocalDate date) {
            return !date.isBefore(start) && !date.isAfter(end);
        }
    }

    public Telegram getTelegram() {
        return telegram;
    }

    /** Canal de avisos. Si esta deshabilitado, los avisos solo van al log. */
    public static class Telegram {

        private boolean enabled = false;
        private String botToken = "";
        private String chatId = "";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getBotToken() {
            return botToken;
        }

        public void setBotToken(String botToken) {
            this.botToken = botToken;
        }

        public String getChatId() {
            return chatId;
        }

        public void setChatId(String chatId) {
            this.chatId = chatId;
        }

        public boolean usable() {
            return enabled && !botToken.isBlank() && !chatId.isBlank();
        }
    }
}

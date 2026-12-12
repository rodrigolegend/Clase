package mx.rodrigo.timeclock.schedule;

import java.time.LocalDate;

import mx.rodrigo.timeclock.config.TimeclockProperties;
import mx.rodrigo.timeclock.storage.PauseRepository;
import org.springframework.stereotype.Component;

/**
 * Decide si un dia genera avisos. Combina los dias laborables y festivos de
 * la configuracion con las pausas que la persona registra en caliente.
 */
@Component
public class WorkCalendar {

    private final TimeclockProperties properties;
    private final PauseRepository pauses;

    public WorkCalendar(TimeclockProperties properties, PauseRepository pauses) {
        this.properties = properties;
        this.pauses = pauses;
    }

    public boolean isWorkDay(LocalDate date) {
        return reasonToSkip(date) == null;
    }

    /**
     * @return motivo legible por el que el dia no genera avisos, o null si es
     *         un dia laborable normal.
     */
    public String reasonToSkip(LocalDate date) {
        if (!properties.getWorkDays().contains(date.getDayOfWeek())) {
            return "no es dia laborable";
        }
        if (properties.getHolidays().contains(date)) {
            return "festivo configurado";
        }
        if (properties.vacationRanges().stream().anyMatch(r -> r.covers(date))) {
            return "vacaciones estipuladas";
        }
        if (pauses.isPaused(date)) {
            return "avisos suspendidos";
        }
        return null;
    }
}

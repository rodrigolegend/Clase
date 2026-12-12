package mx.rodrigo.timeclock.schedule;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;
import java.util.Random;

import mx.rodrigo.timeclock.config.TimeclockProperties;
import mx.rodrigo.timeclock.domain.EventType;
import org.springframework.stereotype.Component;

/**
 * Resuelve a que hora toca cada aviso, aplicando la variacion de minutos
 * configurada.
 *
 * <p>La variacion es <strong>determinista</strong> por dia y evento: se deriva
 * de la fecha y del tipo de evento, no de un sorteo en cada revision. Esto es
 * imprescindible, porque el planificador recalcula la hora prevista cada pocos
 * segundos: si cambiara entre revisiones, el margen de tolerancia y el registro
 * de la hora prevista dejarian de ser coherentes.
 *
 * <p>La variacion solo desplaza el aviso hacia adelante, nunca antes de la hora
 * configurada: no tiene sentido recordarte la entrada antes de tu hora.
 */
@Component
public class ReminderSchedule {

    private final TimeclockProperties properties;

    public ReminderSchedule(TimeclockProperties properties) {
        this.properties = properties;
    }

    /** Hora local del aviso, con la variacion ya aplicada. */
    public Optional<LocalTime> localTime(LocalDate date, EventType type) {
        LocalTime base = properties.getSchedule().get(type);
        if (base == null) {
            return Optional.empty();
        }
        return Optional.of(base.plusMinutes(jitterMinutes(date, type)));
    }

    /** Instante del aviso en la zona configurada. */
    public Optional<Instant> scheduledAt(LocalDate date, EventType type) {
        return localTime(date, type)
                .map(time -> date.atTime(time).atZone(properties.zone()).toInstant());
    }

    /**
     * Minutos de desplazamiento para un dia y evento concretos. Siempre
     * devuelve el mismo valor para la misma pareja.
     */
    int jitterMinutes(LocalDate date, EventType type) {
        long max = properties.getJitter().toMinutes();
        if (max <= 0) {
            return 0;
        }
        long seed = date.toEpochDay() * 1000L + type.ordinal();
        return new Random(seed).nextInt((int) max + 1);
    }
}

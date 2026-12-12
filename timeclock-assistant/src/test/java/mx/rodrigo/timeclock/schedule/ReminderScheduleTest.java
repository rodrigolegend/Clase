package mx.rodrigo.timeclock.schedule;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;

import mx.rodrigo.timeclock.config.TimeclockProperties;
import mx.rodrigo.timeclock.domain.EventType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReminderScheduleTest {

    private static final LocalDate LUNES = LocalDate.of(2026, 12, 14);

    private ReminderSchedule schedule(Duration jitter) {
        TimeclockProperties props = new TimeclockProperties();
        props.setJitter(jitter);
        return new ReminderSchedule(props);
    }

    @Test
    @DisplayName("Sin variacion configurada la hora es exacta")
    void sinVariacion() {
        ReminderSchedule s = schedule(Duration.ZERO);

        assertThat(s.localTime(LUNES, EventType.CLOCK_IN)).contains(LocalTime.of(9, 0));
        assertThat(s.localTime(LUNES, EventType.CLOCK_OUT)).contains(LocalTime.of(19, 0));
    }

    @Test
    @DisplayName("La variacion es estable: el mismo dia y evento dan siempre la misma hora")
    void variacionEstable() {
        ReminderSchedule s = schedule(Duration.ofMinutes(5));

        LocalTime primera = s.localTime(LUNES, EventType.CLOCK_IN).orElseThrow();
        for (int i = 0; i < 50; i++) {
            assertThat(s.localTime(LUNES, EventType.CLOCK_IN)).contains(primera);
        }
    }

    @Test
    @DisplayName("La variacion solo desplaza hacia adelante y respeta el maximo")
    void variacionDentroDelRango() {
        ReminderSchedule s = schedule(Duration.ofMinutes(5));

        for (int dia = 0; dia < 120; dia++) {
            LocalDate fecha = LUNES.plusDays(dia);
            for (EventType type : EventType.values()) {
                int minutos = s.jitterMinutes(fecha, type);
                assertThat(minutos).isBetween(0, 5);
            }
        }
    }

    @Test
    @DisplayName("La variacion cambia entre dias y entre eventos")
    void variacionVariada() {
        ReminderSchedule s = schedule(Duration.ofMinutes(5));

        Set<Integer> porDia = new HashSet<>();
        for (int dia = 0; dia < 30; dia++) {
            porDia.add(s.jitterMinutes(LUNES.plusDays(dia), EventType.CLOCK_IN));
        }
        assertThat(porDia).hasSizeGreaterThan(1);

        Set<Integer> porEvento = new HashSet<>();
        for (EventType type : EventType.values()) {
            porEvento.add(s.jitterMinutes(LUNES, type));
        }
        assertThat(porEvento).hasSizeGreaterThan(1);
    }
}

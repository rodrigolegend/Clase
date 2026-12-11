package mx.rodrigo.timeclock.schedule;

import java.nio.file.Path;
import java.time.LocalDate;

import mx.rodrigo.timeclock.support.TestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

class WorkCalendarTest {

    @TempDir
    Path tmp;

    private TestFixture fixture() {
        return new TestFixture(tmp.resolve("test.db"), "2026-12-14T09:00:00");
    }

    @Test
    @DisplayName("Lunes a viernes son laborables; sabado y domingo no")
    void diasLaborables() {
        TestFixture f = fixture();

        assertThat(f.calendar.isWorkDay(LocalDate.of(2026, 12, 14))).isTrue();  // lunes
        assertThat(f.calendar.isWorkDay(LocalDate.of(2026, 12, 18))).isTrue();  // viernes
        assertThat(f.calendar.isWorkDay(LocalDate.of(2026, 12, 19))).isFalse(); // sabado
        assertThat(f.calendar.isWorkDay(LocalDate.of(2026, 12, 20))).isFalse(); // domingo
    }

    @Test
    @DisplayName("El motivo de exclusion es legible")
    void motivoDeExclusion() {
        TestFixture f = fixture();
        f.properties.getHolidays().add(LocalDate.of(2026, 12, 25));
        f.pauses.add(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 8), "vacaciones",
                f.clock.instant());

        assertThat(f.calendar.reasonToSkip(LocalDate.of(2026, 12, 14))).isNull();
        assertThat(f.calendar.reasonToSkip(LocalDate.of(2026, 12, 19)))
                .isEqualTo("no es dia laborable");
        assertThat(f.calendar.reasonToSkip(LocalDate.of(2026, 12, 25)))
                .isEqualTo("festivo configurado");
        assertThat(f.calendar.reasonToSkip(LocalDate.of(2027, 1, 6)))
                .isEqualTo("avisos suspendidos");
    }

    @Test
    @DisplayName("Las pausas son inclusivas en los dos extremos")
    void pausasInclusivas() {
        TestFixture f = fixture();
        f.pauses.add(LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 2), "vacaciones",
                f.clock.instant());

        assertThat(f.pauses.isPaused(LocalDate.of(2026, 12, 21))).isFalse();
        assertThat(f.pauses.isPaused(LocalDate.of(2026, 12, 22))).isTrue();
        assertThat(f.pauses.isPaused(LocalDate.of(2027, 1, 2))).isTrue();
        assertThat(f.pauses.isPaused(LocalDate.of(2027, 1, 3))).isFalse();
    }
}

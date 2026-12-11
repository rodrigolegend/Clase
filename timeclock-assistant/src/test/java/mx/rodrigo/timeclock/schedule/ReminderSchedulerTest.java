package mx.rodrigo.timeclock.schedule;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;

import mx.rodrigo.timeclock.domain.EventType;
import mx.rodrigo.timeclock.domain.ReminderState;
import mx.rodrigo.timeclock.support.TestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Criterios de aceptacion del planificador, con reloj simulado y notificador
 * falso. 2026-12-14 es lunes y 2026-12-19 sabado.
 */
class ReminderSchedulerTest {

    @TempDir
    Path tmp;

    private TestFixture fixture(String isoLocalDateTime) {
        return new TestFixture(tmp.resolve("test.db"), isoLocalDateTime);
    }

    @Test
    @DisplayName("Avisa de la entrada a la hora prevista, una sola vez por tick")
    void avisaEntrada() {
        TestFixture f = fixture("2026-12-14T09:00:00");

        f.tick();

        assertThat(f.notifier.count()).isEqualTo(1);
        assertThat(f.notifier.sent.getFirst().reminder().type()).isEqualTo(EventType.CLOCK_IN);
        assertThat(f.notifier.sent.getFirst().repeat()).isFalse();

        f.tick();
        assertThat(f.notifier.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("No avisa antes de la hora")
    void noAvisaAntesDeLaHora() {
        TestFixture f = fixture("2026-12-14T08:59:00");

        f.tick();

        assertThat(f.notifier.count()).isZero();
    }

    @Test
    @DisplayName("Reiniciar el servicio no duplica avisos")
    void reinicioNoDuplica() {
        TestFixture f = fixture("2026-12-14T09:00:00");
        f.tick();
        assertThat(f.notifier.count()).isEqualTo(1);

        // Mismo instante, planificador nuevo, misma base de datos.
        f.restartedScheduler().runAt(f.clock.instant());

        assertThat(f.notifier.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Dentro del margen de tolerancia avisa; fuera del margen registra MISSED sin avisar")
    void margenDeTolerancia() {
        TestFixture dentro = fixture("2026-12-14T09:14:00");
        dentro.tick();
        assertThat(dentro.notifier.count()).isEqualTo(1);

        TestFixture fuera = new TestFixture(tmp.resolve("fuera.db"), "2026-12-14T09:40:00");
        fuera.tick();

        assertThat(fuera.notifier.count()).isZero();
        assertThat(fuera.reminders.find(LocalDate.of(2026, 12, 14), EventType.CLOCK_IN))
                .get()
                .extracting("state")
                .isEqualTo(ReminderState.MISSED);
    }

    @Test
    @DisplayName("Repite el aviso una vez y despues deja de insistir")
    void repiteYSeDetiene() {
        TestFixture f = fixture("2026-12-14T09:00:00");
        f.tick();

        // Antes del intervalo de repeticion no insiste.
        f.clock.advance(Duration.ofMinutes(9));
        f.tick();
        assertThat(f.notifier.count()).isEqualTo(1);

        // Pasado el intervalo, segundo aviso.
        f.clock.advance(Duration.ofMinutes(2));
        f.tick();
        assertThat(f.notifier.count()).isEqualTo(2);
        assertThat(f.notifier.sent.getLast().repeat()).isTrue();

        // Alcanzado el maximo, no hay tercer aviso.
        f.clock.advance(Duration.ofMinutes(30));
        f.tick();
        assertThat(f.notifier.count()).isEqualTo(2);
    }

    @Test
    @DisplayName("Confirmar detiene las repeticiones")
    void confirmarDetieneRepeticiones() {
        TestFixture f = fixture("2026-12-14T09:00:00");
        f.tick();

        f.clock.advance(Duration.ofMinutes(2));
        f.assistant.confirm(LocalDate.of(2026, 12, 14), EventType.CLOCK_IN);

        f.clock.advance(Duration.ofMinutes(30));
        f.tick();

        assertThat(f.notifier.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Los cuatro avisos del dia salen en su hora local")
    void cuatroAvisosPorDia() {
        TestFixture f = fixture("2026-12-14T09:00:00");
        f.tick();
        f.clock.set("2026-12-14T14:00:00");
        f.tick();
        f.clock.set("2026-12-14T16:00:00");
        f.tick();
        f.clock.set("2026-12-14T19:00:00");
        f.tick();

        assertThat(f.notifier.sent)
                .extracting(s -> s.reminder().type())
                .containsExactly(EventType.CLOCK_IN, EventType.LUNCH_START,
                        EventType.LUNCH_END, EventType.CLOCK_OUT);
    }

    @Test
    @DisplayName("No avisa en sabado")
    void noAvisaEnFinDeSemana() {
        TestFixture f = fixture("2026-12-19T09:00:00");

        f.tick();

        assertThat(f.notifier.count()).isZero();
    }

    @Test
    @DisplayName("No avisa en un festivo configurado")
    void noAvisaEnFestivo() {
        TestFixture f = fixture("2026-12-25T09:00:00");
        f.properties.getHolidays().add(LocalDate.of(2026, 12, 25));

        f.tick();

        assertThat(f.notifier.count()).isZero();
    }

    @Test
    @DisplayName("No avisa durante una suspension por vacaciones")
    void noAvisaDuranteSuspension() {
        TestFixture f = fixture("2026-12-14T09:00:00");
        f.assistant.pause(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 18), "vacaciones");

        f.tick();

        assertThat(f.notifier.count()).isZero();

        // Al reanudar vuelve a avisar.
        f.assistant.resume(LocalDate.of(2026, 12, 14));
        f.tick();
        assertThat(f.notifier.count()).isEqualTo(1);
    }

    @Test
    @DisplayName("Postergar vuelve a avisar tras el intervalo")
    void postergarVuelveAAvisar() {
        TestFixture f = fixture("2026-12-14T09:00:00");
        f.tick();

        f.clock.advance(Duration.ofMinutes(1));
        f.assistant.snooze(LocalDate.of(2026, 12, 14), EventType.CLOCK_IN);

        f.clock.advance(Duration.ofMinutes(11));
        f.tick();

        assertThat(f.notifier.count()).isEqualTo(2);
    }
}

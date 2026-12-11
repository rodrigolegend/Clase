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

class AssistantServiceTest {

    private static final LocalDate LUNES = LocalDate.of(2026, 12, 14);

    @TempDir
    Path tmp;

    private TestFixture fixture(String isoLocalDateTime) {
        return new TestFixture(tmp.resolve("test.db"), isoLocalDateTime);
    }

    @Test
    @DisplayName("Confirmar registra la hora real de la accion, no la hora prevista")
    void confirmarRegistraHoraReal() {
        TestFixture f = fixture("2026-12-14T09:00:00");
        f.tick();

        f.clock.advance(Duration.ofMinutes(7));
        f.assistant.confirm(LUNES, EventType.CLOCK_IN);

        var reminder = f.reminders.find(LUNES, EventType.CLOCK_IN).orElseThrow();
        assertThat(reminder.state()).isEqualTo(ReminderState.CONFIRMED);
        assertThat(reminder.confirmedAt()).isEqualTo(f.clock.instant());
        assertThat(reminder.confirmedAt()).isNotEqualTo(reminder.scheduledAt());
    }

    @Test
    @DisplayName("Confirmar nunca marca el aviso como verificado en el portal")
    void confirmarNoEsMarcajeVerificado() {
        TestFixture f = fixture("2026-12-14T09:00:00");
        f.tick();

        String respuesta = f.assistant.confirm(LUNES, EventType.CLOCK_IN);

        var reminder = f.reminders.find(LUNES, EventType.CLOCK_IN).orElseThrow();
        assertThat(reminder.state()).isNotEqualTo(ReminderState.VERIFIED);
        assertThat(reminder.verifiedAt()).isNull();
        assertThat(respuesta).contains("no un marcaje verificado");
    }

    @Test
    @DisplayName("Una segunda confirmacion no sobrescribe la hora original")
    void dobleConfirmacionNoSobrescribe() {
        TestFixture f = fixture("2026-12-14T09:00:00");
        f.tick();
        f.clock.advance(Duration.ofMinutes(3));
        f.assistant.confirm(LUNES, EventType.CLOCK_IN);
        var primera = f.reminders.find(LUNES, EventType.CLOCK_IN).orElseThrow().confirmedAt();

        f.clock.advance(Duration.ofMinutes(5));
        String respuesta = f.assistant.confirm(LUNES, EventType.CLOCK_IN);

        assertThat(f.reminders.find(LUNES, EventType.CLOCK_IN).orElseThrow().confirmedAt())
                .isEqualTo(primera);
        assertThat(respuesta).contains("ya estaba registrada");
    }

    @Test
    @DisplayName("Omitir un evento evita cualquier aviso posterior del mismo")
    void omitirEvitaAvisos() {
        TestFixture f = fixture("2026-12-14T09:00:00");
        f.tick();
        f.assistant.skip(LUNES, EventType.CLOCK_IN);

        f.clock.advance(Duration.ofMinutes(11));
        f.tick();

        assertThat(f.notifier.count()).isEqualTo(1);
        assertThat(f.reminders.find(LUNES, EventType.CLOCK_IN).orElseThrow().state())
                .isEqualTo(ReminderState.SKIPPED);
    }

    @Test
    @DisplayName("El estado del dia advierte que nada equivale a un marcaje verificado")
    void estadoIncluyeAdvertencia() {
        TestFixture f = fixture("2026-12-14T09:00:00");
        f.tick();

        String estado = f.assistant.status();

        assertThat(estado)
                .contains("Entrada")
                .contains("avisado")
                .contains("equivale a un marcaje verificado");
    }

    @Test
    @DisplayName("Un rango de vacaciones con fechas invertidas se rechaza")
    void rangoInvertidoSeRechaza() {
        TestFixture f = fixture("2026-12-14T09:00:00");

        String respuesta = f.assistant.pause(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 15), "");

        assertThat(respuesta).contains("anterior");
        assertThat(f.pauses.isPaused(LocalDate.of(2026, 12, 18))).isFalse();
    }

    @Test
    @DisplayName("Un aviso antiguo sin confirmar no se repite horas despues")
    void avisoAntiguoNoSeRepite() {
        TestFixture f = fixture("2026-12-14T09:00:00");
        f.tick();

        f.clock.set("2026-12-14T13:00:00");
        f.tick();

        assertThat(f.notifier.count()).isEqualTo(1);
    }
}

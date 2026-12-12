package mx.rodrigo.timeclock.schedule;

import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import mx.rodrigo.timeclock.support.TestFixture;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bitacora de reautenticaciones: con ella se responde con datos propios si la
 * sesion del portal aguanta una jornada. La jornada configurada va de 09:00 a
 * 19:00, es decir 10 horas.
 */
class SessionLogTest {

    @TempDir
    Path tmp;

    private TestFixture fixture() {
        return new TestFixture(tmp.resolve("test.db"), "2026-12-14T09:00:00");
    }

    @Test
    @DisplayName("Sin datos, el informe explica como empezar a medir")
    void sinDatos() {
        TestFixture f = fixture();

        assertThat(f.assistant.sessionSummary())
                .contains("Todavia no hay datos")
                .contains("/relogin")
                .contains("10 h");
    }

    @Test
    @DisplayName("El primer registro no puede medir ningun intervalo")
    void primerRegistro() {
        TestFixture f = fixture();

        String respuesta = f.assistant.recordRelogin("");

        assertThat(respuesta).contains("Primera reautenticacion");
        assertThat(f.assistant.sessionSummary()).contains("todavia no hay ningun intervalo");
    }

    @Test
    @DisplayName("Cada registro informa cuanto aguanto la sesion anterior")
    void informaIntervalo() {
        TestFixture f = fixture();
        f.assistant.recordRelogin("");

        f.clock.advance(Duration.ofHours(8).plusMinutes(20));
        String respuesta = f.assistant.recordRelogin("me lo pidio otra vez");

        assertThat(respuesta).contains("8 h 20 min");
    }

    @Test
    @DisplayName("Con una sesion que cubre la jornada, el veredicto es un login al dia")
    void sesionLarga() {
        TestFixture f = fixture();
        for (int i = 0; i < 4; i++) {
            f.assistant.recordRelogin("");
            f.clock.advance(Duration.ofHours(30));
        }

        String informe = f.assistant.sessionSummary();

        assertThat(informe)
                .contains("Mediana: 1 d 6 h")
                .contains("Aguantaron una jornada completa (10 h 0 min): 3 de 3")
                .contains("un inicio de sesion al dia");
    }

    @Test
    @DisplayName("Con una sesion corta, el veredicto advierte de varios logins al dia")
    void sesionCorta() {
        TestFixture f = fixture();
        for (int i = 0; i < 4; i++) {
            f.assistant.recordRelogin("");
            f.clock.advance(Duration.ofHours(2));
        }

        String informe = f.assistant.sessionSummary();

        assertThat(informe)
                .contains("Mediana: 2 h 0 min")
                .contains("0 de 3")
                .contains("varias veces al dia");
    }

    @Test
    @DisplayName("La bitacora no guarda credenciales, solo hora y nota propia")
    void soloHoraYNota() {
        TestFixture f = fixture();
        f.assistant.recordRelogin("MFA por notificacion");

        List<String> columnas = f.jdbc.queryForList(
                "SELECT name FROM pragma_table_info('session_events')", String.class);

        assertThat(columnas).containsExactlyInAnyOrder("id", "happened_at", "note");
    }

    @Test
    @DisplayName("Las vacaciones estipuladas por configuracion excluyen el dia")
    void vacacionesEstipuladas() {
        TestFixture f = fixture();
        f.properties.getVacations().add("2026-12-22..2027-01-02");

        assertThat(f.calendar.reasonToSkip(LocalDate.of(2026, 12, 23)))
                .isEqualTo("vacaciones estipuladas");
        assertThat(f.calendar.isWorkDay(LocalDate.of(2026, 12, 21))).isTrue();
        assertThat(f.calendar.isWorkDay(LocalDate.of(2027, 1, 5))).isTrue();
    }

    @Test
    @DisplayName("Un rango de vacaciones mal escrito se ignora sin romper el arranque")
    void rangoInvalidoSeIgnora() {
        TestFixture f = fixture();
        f.properties.getVacations().add("no-es-una-fecha");
        f.properties.getVacations().add("2026-12-22..2026-12-23");

        assertThat(f.properties.vacationRanges()).hasSize(1);
        assertThat(f.calendar.isWorkDay(LocalDate.of(2026, 12, 22))).isFalse();
    }
}

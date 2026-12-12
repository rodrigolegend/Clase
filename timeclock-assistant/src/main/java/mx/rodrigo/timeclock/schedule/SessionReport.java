package mx.rodrigo.timeclock.schedule;

import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import mx.rodrigo.timeclock.config.TimeclockProperties;
import mx.rodrigo.timeclock.domain.EventType;
import mx.rodrigo.timeclock.storage.SessionLogRepository;

/**
 * Resume cuanto aguanta la sesion del portal entre reautenticaciones.
 *
 * <p>Responde con datos propios a la pregunta practica: ¿la sesion sobrevive
 * una jornada completa? La duracion de la jornada se toma del horario
 * configurado (de la entrada a la salida).
 */
public class SessionReport {

    private final TimeclockProperties properties;

    public SessionReport(TimeclockProperties properties) {
        this.properties = properties;
    }

    /** Duracion de la jornada segun el horario configurado. */
    public Duration workdaySpan() {
        LocalTime in = properties.getSchedule().get(EventType.CLOCK_IN);
        LocalTime out = properties.getSchedule().get(EventType.CLOCK_OUT);
        if (in == null || out == null) {
            return Duration.ofHours(8);
        }
        Duration span = Duration.between(in, out);
        return span.isNegative() ? span.plusDays(1) : span;
    }

    public String render(List<SessionLogRepository.Entry> entries) {
        Duration jornada = workdaySpan();
        if (entries.isEmpty()) {
            return """
                    Todavia no hay datos de duracion de sesion.

                    Cada vez que el portal te pida iniciar sesion y MFA, manda
                    /relogin. Con tres o cuatro registros ya se puede ver si la
                    sesion aguanta una jornada (%s) o se cae antes.""".formatted(formato(jornada));
        }

        List<Duration> intervals = new ArrayList<>();
        for (int i = 1; i < entries.size(); i++) {
            intervals.add(Duration.between(entries.get(i - 1).at(), entries.get(i).at()));
        }

        StringBuilder sb = new StringBuilder("Duracion de la sesion del portal\n");
        sb.append("Reautenticaciones registradas: ").append(entries.size());

        if (intervals.isEmpty()) {
            sb.append("\n\nSolo hay un registro, asi que todavia no hay ningun intervalo"
                    + " que medir. Manda /relogin la proxima vez que te lo pida.");
            return sb.toString();
        }

        List<Duration> ordenados = new ArrayList<>(intervals);
        ordenados.sort(Comparator.naturalOrder());
        Duration minimo = ordenados.getFirst();
        Duration maximo = ordenados.getLast();
        Duration mediana = ordenados.get(ordenados.size() / 2);
        long cubrenJornada = intervals.stream().filter(d -> d.compareTo(jornada) >= 0).count();

        sb.append("\nIntervalos medidos: ").append(intervals.size())
                .append("\nMediana: ").append(formato(mediana))
                .append("\nMas corto: ").append(formato(minimo))
                .append("\nMas largo: ").append(formato(maximo))
                .append("\n\nAguantaron una jornada completa (").append(formato(jornada))
                .append("): ").append(cubrenJornada).append(" de ").append(intervals.size());

        sb.append("\n\n").append(veredicto(mediana, jornada, intervals.size()));
        return sb.toString();
    }

    private String veredicto(Duration mediana, Duration jornada, int muestras) {
        if (muestras < 3) {
            return "Con " + muestras + " intervalo(s) todavia es pronto para concluir."
                    + " Sigue registrando unos dias.";
        }
        if (mediana.compareTo(jornada) >= 0) {
            return "La sesion suele cubrir la jornada completa: normalmente te"
                    + " bastaria un inicio de sesion al dia.";
        }
        if (mediana.compareTo(jornada.dividedBy(2)) >= 0) {
            return "La sesion suele cubrir media jornada: esperate a volver a"
                    + " autenticarte una vez durante el dia.";
        }
        return "La sesion caduca bastante antes de la jornada. Con esta politica,"
                + " automatizar el portal exigiria reautenticarte varias veces al dia.";
    }

    static String formato(Duration d) {
        long horas = d.toHours();
        long minutos = d.toMinutesPart();
        if (horas >= 24) {
            return d.toDays() + " d " + (horas % 24) + " h";
        }
        return horas > 0 ? horas + " h " + minutos + " min" : minutos + " min";
    }
}

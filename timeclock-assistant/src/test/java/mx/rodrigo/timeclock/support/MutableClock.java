package mx.rodrigo.timeclock.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** Reloj simulado: avanza solo cuando la prueba lo pide. */
public class MutableClock extends Clock {

    private final ZoneId zone;
    private Instant now;

    public MutableClock(Instant now, ZoneId zone) {
        this.now = now;
        this.zone = zone;
    }

    /** Fija el reloj a una hora local de la zona indicada. */
    public static MutableClock at(String isoLocalDateTime, ZoneId zone) {
        return new MutableClock(LocalDateTime.parse(isoLocalDateTime).atZone(zone).toInstant(), zone);
    }

    public void advance(Duration amount) {
        now = now.plus(amount);
    }

    public void set(String isoLocalDateTime) {
        now = LocalDateTime.parse(isoLocalDateTime).atZone(zone).toInstant();
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId other) {
        return new MutableClock(now, other);
    }

    @Override
    public Instant instant() {
        return now;
    }
}

package mx.rodrigo.timeclock.support;

import java.util.ArrayList;
import java.util.List;

import mx.rodrigo.timeclock.domain.Reminder;
import mx.rodrigo.timeclock.notify.Notifier;

/**
 * Notificador falso: registra los envios en memoria y no habla con ningun
 * servicio externo. Las pruebas nunca escriben en produccion.
 */
public class RecordingNotifier implements Notifier {

    public record Sent(Reminder reminder, boolean repeat) {
    }

    public final List<Sent> sent = new ArrayList<>();
    public final List<String> infos = new ArrayList<>();

    @Override
    public void remind(Reminder reminder, boolean repeat) {
        sent.add(new Sent(reminder, repeat));
    }

    @Override
    public void info(String text) {
        infos.add(text);
    }

    public int count() {
        return sent.size();
    }

    public void clear() {
        sent.clear();
        infos.clear();
    }
}

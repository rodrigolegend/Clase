package mx.rodrigo.timeclock.notify;

import mx.rodrigo.timeclock.domain.Reminder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Canal de respaldo cuando no hay Telegram configurado: el aviso solo queda
 * en el log. Util en la primera prueba local, inutil en el VPS.
 */
public class LoggingNotifier implements Notifier {

    private static final Logger log = LoggerFactory.getLogger(LoggingNotifier.class);

    private final ReminderMessages messages;

    public LoggingNotifier(ReminderMessages messages) {
        this.messages = messages;
    }

    @Override
    public void remind(Reminder reminder, boolean repeat) {
        log.info("[AVISO {} {}]\n{}", reminder.localDate(), reminder.type(),
                messages.reminder(reminder, repeat));
    }

    @Override
    public void info(String text) {
        log.info("[INFO] {}", text);
    }
}

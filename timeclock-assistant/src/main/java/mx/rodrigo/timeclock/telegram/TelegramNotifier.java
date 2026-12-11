package mx.rodrigo.timeclock.telegram;

import java.util.List;

import mx.rodrigo.timeclock.domain.Reminder;
import mx.rodrigo.timeclock.notify.Notifier;
import mx.rodrigo.timeclock.notify.ReminderMessages;

/**
 * Avisos por Telegram con botones de confirmacion. El boton no ficha: registra
 * tu confirmacion y te recuerda el boton del portal.
 */
public class TelegramNotifier implements Notifier {

    private final TelegramClient client;
    private final ReminderMessages messages;

    public TelegramNotifier(TelegramClient client, ReminderMessages messages) {
        this.client = client;
        this.messages = messages;
    }

    @Override
    public void remind(Reminder reminder, boolean repeat) {
        String suffix = reminder.localDate() + "|" + reminder.type().name();
        List<List<TelegramClient.Button>> keyboard = List.of(
                List.of(new TelegramClient.Button("Ya fiche", "ok|" + suffix)),
                List.of(
                        new TelegramClient.Button("Recuerdame luego", "later|" + suffix),
                        new TelegramClient.Button("Hoy no aplica", "skip|" + suffix)));
        client.sendMessage(messages.reminder(reminder, repeat), keyboard);
    }

    @Override
    public void info(String text) {
        client.sendMessage(text, List.of());
    }
}

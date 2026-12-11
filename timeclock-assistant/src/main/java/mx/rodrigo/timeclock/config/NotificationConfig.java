package mx.rodrigo.timeclock.config;

import java.time.Clock;

import mx.rodrigo.timeclock.notify.LoggingNotifier;
import mx.rodrigo.timeclock.notify.Notifier;
import mx.rodrigo.timeclock.notify.ReminderMessages;
import mx.rodrigo.timeclock.schedule.AssistantService;
import mx.rodrigo.timeclock.storage.SettingsRepository;
import mx.rodrigo.timeclock.telegram.TelegramBotRunner;
import mx.rodrigo.timeclock.telegram.TelegramClient;
import mx.rodrigo.timeclock.telegram.TelegramNotifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;

/**
 * Elige el canal de avisos segun la configuracion. Sin Telegram el servicio
 * sigue funcionando, pero los avisos solo quedan en el log.
 */
@Configuration
public class NotificationConfig {

    private static final Logger log = LoggerFactory.getLogger(NotificationConfig.class);

    @Bean
    public Clock clock(TimeclockProperties properties) {
        return Clock.system(properties.zone());
    }

    @Bean
    public TelegramClient telegramClient(TimeclockProperties properties) {
        return new TelegramClient(properties.getTelegram());
    }

    @Bean
    public Notifier notifier(TimeclockProperties properties,
                             ReminderMessages messages,
                             TelegramClient telegramClient) {
        if (properties.getTelegram().usable()) {
            log.info("Canal de avisos: Telegram");
            return new TelegramNotifier(telegramClient, messages);
        }
        log.warn("Telegram no configurado: los avisos solo se escribiran en el log");
        return new LoggingNotifier(messages);
    }

    /**
     * El bucle de escucha solo existe si Telegram esta habilitado. Se marca
     * perezoso respecto a AssistantService para evitar un ciclo con el
     * notificador.
     */
    @Bean
    @ConditionalOnProperty(name = "timeclock.telegram.enabled", havingValue = "true")
    public TelegramBotRunner telegramBotRunner(TimeclockProperties properties,
                                               TelegramClient telegramClient,
                                               @Lazy AssistantService assistant,
                                               SettingsRepository settings) {
        return new TelegramBotRunner(telegramClient, assistant, settings, properties);
    }
}

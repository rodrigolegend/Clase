package mx.rodrigo.timeclock.telegram;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

import com.fasterxml.jackson.databind.JsonNode;
import mx.rodrigo.timeclock.config.TimeclockProperties;
import mx.rodrigo.timeclock.domain.EventType;
import mx.rodrigo.timeclock.schedule.AssistantService;
import mx.rodrigo.timeclock.storage.SettingsRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;

/**
 * Escucha las respuestas de Telegram en un hilo propio.
 *
 * <p>Solo atiende al chat configurado: cualquier otro remitente se descarta
 * sin responder, para que nadie mas pueda consultar ni alterar tu jornada.
 * El desplazamiento de updates se guarda en la base de datos para no
 * reprocesar mensajes despues de un reinicio.
 */
public class TelegramBotRunner {

    private static final Logger log = LoggerFactory.getLogger(TelegramBotRunner.class);
    private static final String OFFSET_KEY = "telegram.offset";
    private static final int POLL_TIMEOUT_SECONDS = 50;

    private final TelegramClient client;
    private final AssistantService assistant;
    private final SettingsRepository settings;
    private final TimeclockProperties properties;

    private volatile boolean running = true;

    public TelegramBotRunner(TelegramClient client,
                             AssistantService assistant,
                             SettingsRepository settings,
                             TimeclockProperties properties) {
        this.client = client;
        this.assistant = assistant;
        this.settings = settings;
        this.properties = properties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        Thread.ofPlatform().name("telegram-poller").daemon(true).start(this::loop);
        log.info("Escuchando respuestas de Telegram");
    }

    public void stop() {
        running = false;
    }

    private void loop() {
        while (running) {
            try {
                long offset = settings.getLong(OFFSET_KEY, 0L);
                List<JsonNode> updates = client.getUpdates(offset, POLL_TIMEOUT_SECONDS);
                for (JsonNode update : updates) {
                    long id = update.path("update_id").asLong();
                    try {
                        handle(update);
                    } catch (RuntimeException e) {
                        log.error("No se pudo procesar un update: {}", e.getMessage());
                    }
                    settings.put(OFFSET_KEY, Long.toString(id + 1));
                }
                if (updates.isEmpty()) {
                    Thread.sleep(1000);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (RuntimeException e) {
                log.error("Fallo en el bucle de Telegram: {}", e.getMessage());
                sleepQuietly(5000);
            }
        }
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void handle(JsonNode update) {
        if (update.has("callback_query")) {
            handleCallback(update.get("callback_query"));
        } else if (update.has("message")) {
            handleMessage(update.get("message"));
        }
    }

    private boolean authorized(JsonNode chat) {
        return properties.getTelegram().getChatId().equals(chat.path("id").asText());
    }

    private void handleCallback(JsonNode callback) {
        client.answerCallback(callback.path("id").asText());
        JsonNode chat = callback.path("message").path("chat");
        if (!authorized(chat)) {
            log.warn("Pulsacion de boton descartada: chat no autorizado");
            return;
        }
        String[] parts = callback.path("data").asText("").split("\\|");
        if (parts.length != 3) {
            return;
        }
        LocalDate date;
        EventType type;
        try {
            date = LocalDate.parse(parts[1]);
            type = EventType.valueOf(parts[2]);
        } catch (DateTimeParseException | IllegalArgumentException e) {
            return;
        }
        String reply = switch (parts[0]) {
            case "ok" -> assistant.confirm(date, type);
            case "skip" -> assistant.skip(date, type);
            case "later" -> assistant.snooze(date, type);
            default -> null;
        };
        if (reply != null) {
            client.sendMessage(reply, List.of());
        }
    }

    private void handleMessage(JsonNode message) {
        if (!authorized(message.path("chat"))) {
            log.warn("Mensaje descartado: chat no autorizado");
            return;
        }
        String text = message.path("text").asText("").trim();
        if (text.isEmpty()) {
            return;
        }
        String[] parts = text.split("\\s+");
        String command = parts[0].toLowerCase().split("@")[0];
        String reply = switch (command) {
            case "/estado", "/hoy" -> assistant.status();
            case "/pausa" -> pausa(parts);
            case "/vacaciones" -> vacaciones(parts);
            case "/reanudar" -> reanudar(parts);
            case "/suspensiones" -> assistant.pauseList();
            case "/relogin" -> assistant.recordRelogin(
                    parts.length > 1 ? String.join(" ", List.of(parts).subList(1, parts.length)) : "");
            case "/sesion" -> assistant.sessionSummary();
            case "/ayuda", "/start", "/help" -> help();
            default -> "No conozco ese comando. Usa /ayuda.";
        };
        client.sendMessage(reply, List.of());
    }

    private String pausa(String[] parts) {
        LocalDate date = parts.length > 1 ? parseDate(parts[1]) : assistant.today();
        if (date == null) {
            return "Fecha no valida. Usa /pausa AAAA-MM-DD o /pausa hoy.";
        }
        String reason = parts.length > 2 ? String.join(" ", List.of(parts).subList(2, parts.length)) : "";
        return assistant.pause(date, date, reason);
    }

    private String vacaciones(String[] parts) {
        if (parts.length < 3) {
            return "Usa /vacaciones AAAA-MM-DD AAAA-MM-DD [motivo].";
        }
        LocalDate start = parseDate(parts[1]);
        LocalDate end = parseDate(parts[2]);
        if (start == null || end == null) {
            return "Fechas no validas. Usa /vacaciones AAAA-MM-DD AAAA-MM-DD.";
        }
        String reason = parts.length > 3
                ? String.join(" ", List.of(parts).subList(3, parts.length))
                : "vacaciones";
        return assistant.pause(start, end, reason);
    }

    private String reanudar(String[] parts) {
        LocalDate date = parts.length > 1 ? parseDate(parts[1]) : assistant.today();
        if (date == null) {
            return "Fecha no valida. Usa /reanudar AAAA-MM-DD.";
        }
        return assistant.resume(date);
    }

    private LocalDate parseDate(String value) {
        if ("hoy".equalsIgnoreCase(value)) {
            return assistant.today();
        }
        if ("manana".equalsIgnoreCase(value) || "mañana".equalsIgnoreCase(value)) {
            return assistant.today().plusDays(1);
        }
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private String help() {
        return """
                Comandos:
                /estado - horario y estado de hoy
                /pausa [hoy|AAAA-MM-DD] [motivo] - suspende los avisos de un dia
                /vacaciones INICIO FIN [motivo] - suspende un rango
                /reanudar [hoy|AAAA-MM-DD] - reactiva los avisos
                /suspensiones - lista las suspensiones activas
                /relogin [nota] - anota que el portal te pidio sesion y MFA
                /sesion - cuanto aguanta la sesion segun lo registrado

                Este asistente solo avisa. No ficha por ti ni comprueba el
                portal corporativo: el marcaje lo haces tu en Time Clock.""";
    }
}

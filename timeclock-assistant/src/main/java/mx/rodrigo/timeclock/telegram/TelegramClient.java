package mx.rodrigo.timeclock.telegram;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import mx.rodrigo.timeclock.config.TimeclockProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Cliente minimo de la API de bots de Telegram, sobre HttpClient para no
 * arrastrar dependencias.
 *
 * <p>El token nunca se escribe en los logs: solo aparece en la URL de la
 * peticion, y los mensajes de error se recortan a proposito.
 */
public class TelegramClient {

    private static final Logger log = LoggerFactory.getLogger(TelegramClient.class);
    private static final String BASE = "https://api.telegram.org/bot";

    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();
    private final TimeclockProperties.Telegram config;

    public TelegramClient(TimeclockProperties.Telegram config) {
        this.config = config;
    }

    /** Envia un mensaje de texto con botones opcionales. */
    public void sendMessage(String text, List<List<Button>> keyboard) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("chat_id", config.getChatId());
        body.put("text", text);
        body.put("disable_web_page_preview", false);
        if (keyboard != null && !keyboard.isEmpty()) {
            List<List<Map<String, String>>> rows = keyboard.stream()
                    .map(row -> row.stream()
                            .map(b -> Map.of("text", b.text(), "callback_data", b.data()))
                            .toList())
                    .toList();
            body.put("reply_markup", Map.of("inline_keyboard", rows));
        }
        call("sendMessage", body);
    }

    /** Cierra el reloj del boton pulsado para que Telegram no lo deje girando. */
    public void answerCallback(String callbackId) {
        call("answerCallbackQuery", Map.of("callback_query_id", callbackId));
    }

    /**
     * Long polling de updates.
     *
     * @param offset  primer update a recibir
     * @param timeout segundos de espera en el servidor
     * @return nodos de update, posiblemente vacio
     */
    public List<JsonNode> getUpdates(long offset, int timeout) {
        JsonNode result = call("getUpdates", Map.of(
                "offset", offset,
                "timeout", timeout,
                "allowed_updates", List.of("message", "callback_query")));
        if (result == null || !result.isArray()) {
            return List.of();
        }
        return java.util.stream.StreamSupport
                .stream(result.spliterator(), false)
                .toList();
    }

    private JsonNode call(String method, Map<String, Object> body) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(BASE + config.getBotToken() + "/" + method))
                    .timeout(Duration.ofSeconds(90))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            JsonNode json = mapper.readTree(response.body());
            if (!json.path("ok").asBoolean(false)) {
                log.warn("Telegram rechazo {}: codigo {} ({})", method,
                        json.path("error_code").asInt(), json.path("description").asText(""));
                return null;
            }
            return json.get("result");
        } catch (IOException e) {
            log.warn("Fallo de red al llamar a Telegram ({}): {}", method, e.getMessage());
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    public record Button(String text, String data) {
    }
}

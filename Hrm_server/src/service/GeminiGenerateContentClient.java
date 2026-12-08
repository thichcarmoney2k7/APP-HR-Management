package service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

@Component
public class GeminiGenerateContentClient {

    private static final String API_URL_PREFIX =
            "https://generativelanguage.googleapis.com/v1beta/models/";
    private static final Logger LOGGER =
            Logger.getLogger(GeminiGenerateContentClient.class.getName());

    @Value("${gemini.api.key:}")
    private String apiKey;

    @Value("${GEMINI_API_MODELS:gemini-4-hydrogen,gemini-3.8-flash,gemini-3.6-flash,gemini-3.5-flash-lite}")
    private String configuredModels;

    private final RestTemplate restTemplate = createRestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public String generateText(String prompt, List<String> base64Images) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("GEMINI_API_KEY is not configured");
        }

        List<String> models = Arrays.stream(configuredModels.split(","))
                .map(String::trim)
                .filter(model -> !model.isEmpty())
                .distinct()
                .toList();
        if (models.isEmpty()) {
            throw new IllegalStateException("No Gemini models are configured");
        }

        List<String> failures = new ArrayList<>();
        for (String model : models) {
            try {
                return callModel(model, prompt, base64Images);
            } catch (RestClientException | JsonProcessingException | IllegalStateException error) {
                LOGGER.log(Level.WARNING, "Gemini model {0} failed ({1}); trying the next model.",
                        new Object[]{model, error.getClass().getSimpleName()});
                failures.add(model + " (" + error.getClass().getSimpleName() + ")");
            }
        }

        throw new IllegalStateException("All configured Gemini models failed: "
                + String.join(", ", failures));
    }

    private String callModel(String model, String prompt, List<String> base64Images)
            throws JsonProcessingException {
        if (!model.matches("[A-Za-z0-9._-]+")) {
            throw new IllegalStateException("Invalid Gemini model ID configured");
        }

        List<Map<String, Object>> parts = new ArrayList<>();
        parts.add(Map.of("text", prompt));
        for (String image : base64Images) {
            parts.add(Map.of("inlineData", Map.of(
                    "mimeType", "image/jpeg",
                    "data", image)));
        }

        String requestBody = objectMapper.writeValueAsString(Map.of(
                "contents", List.of(Map.of(
                        "role", "user",
                        "parts", parts))));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("x-goog-api-key", apiKey.trim().replace("\"", "").replace("'", ""));

        HttpEntity<String> entity = new HttpEntity<>(requestBody, headers);
        ResponseEntity<String> response = restTemplate.postForEntity(
                API_URL_PREFIX + model + ":generateContent", entity, String.class);
        if (response.getBody() == null) {
            throw new IllegalStateException("Gemini returned an empty response");
        }

        JsonNode candidates = objectMapper.readTree(response.getBody()).path("candidates");
        if (!candidates.isArray() || candidates.isEmpty()) {
            throw new IllegalStateException("Gemini response contained no candidates");
        }

        StringBuilder text = new StringBuilder();
        JsonNode partsNode = candidates.path(0).path("content").path("parts");
        if (partsNode.isArray()) {
            for (JsonNode part : partsNode) {
                JsonNode textNode = part.path("text");
                if (!textNode.isMissingNode() && !textNode.isNull()) {
                    text.append(textNode.asText());
                }
            }
        }
        if (text.isEmpty()) {
            throw new IllegalStateException("Gemini response contained no generated text");
        }
        return text.toString();
    }

    private static RestTemplate createRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(60));
        return new RestTemplate(factory);
    }
}

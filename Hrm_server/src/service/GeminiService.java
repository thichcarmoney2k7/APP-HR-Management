// Gọi AI: Trích xuất CV, Tạo câu hỏi phỏng vấn, Phân tích KPI
package service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class GeminiService {

    @Value("${gemini.api.key:}")
    private String apiKey;

    @Value("${gemini.api.url:https://generativelanguage.googleapis.com/v1beta/models/gemini-3.1-flash-lite-preview:generateContent}")
    private String apiUrl;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public String callGeminiAPI(String promptText) {
        try {
            if (apiKey == null || apiKey.trim().isEmpty()) {
                return "Lỗi cấu hình: Chưa tìm thấy gemini.api.key trong application.properties";
            }

            // Loại bỏ khoảng trắng và dấu ngoặc kép thừa nếu có trong file .env
            String cleanKey = apiKey.trim().replace("\"", "").replace("'", "");
            System.out.println("DEBUG API KEY = [" + cleanKey + "] (length: " + cleanKey.length() + ")");

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("x-goog-api-key", cleanKey);

            JsonObject textPart = new JsonObject();
            textPart.addProperty("text", promptText);

            JsonArray parts = new JsonArray();
            parts.add(textPart);

            JsonObject contentObj = new JsonObject();
            contentObj.add("parts", parts);

            JsonArray contents = new JsonArray();
            contents.add(contentObj);

            JsonObject thinkingConfig = new JsonObject();
            thinkingConfig.addProperty("thinkingLevel", "MINIMAL");

            JsonObject generationConfig = new JsonObject();
            generationConfig.add("thinkingConfig", thinkingConfig);

            JsonObject body = new JsonObject();
            body.add("contents", contents);
            body.add("generationConfig", generationConfig);

            HttpEntity<String> entity = new HttpEntity<>(body.toString(), headers);

            ResponseEntity<String> response = restTemplate.postForEntity(apiUrl, entity, String.class);

            JsonNode rootNode = objectMapper.readTree(response.getBody());
            JsonNode textNode = rootNode.path("candidates")
                    .path(0)
                    .path("content")
                    .path("parts")
                    .path(0)
                    .path("text");

            return textNode.asText();
        } catch (Exception e) {
            e.printStackTrace();
            return "Lỗi khi kết nối với AI Gemini: " + e.getMessage();
        }
    }
}
package service;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;

@Service
public class FaceRecognitionService {

    @Value("${gemini.api.key:}")
    private String apiKey;

    @Value("${gemini.model:gemini-3.1-flash-lite}")
    private String model;

    // Cạnh dài tối đa của ảnh gửi lên Gemini (px). Nhỏ hơn = nhanh hơn.
    private static final int MAX_IMAGE_SIDE = 512;

    // [SỬA 3] RestTemplate có timeout, không bị treo vô hạn
    private final RestTemplate restTemplate = createRestTemplate();

    private static RestTemplate createRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);   // tối đa 5 giây để kết nối
        factory.setReadTimeout(30000);     // tối đa 30 giây chờ kết quả
        return new RestTemplate(factory);
    }

    /**
     * Đối chiếu ảnh khuôn mặt mẫu (lúc đăng ký) và ảnh chụp lúc Check-in qua Gemini AI.
     * Trả về true nếu Gemini xác nhận là cùng một người.
     */
    public boolean verifyFace(String registeredFaceBase64, String capturedFaceBase64) {
        if (registeredFaceBase64 == null || registeredFaceBase64.isBlank()
                || capturedFaceBase64 == null || capturedFaceBase64.isBlank()) {
            return false;
        }

        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Chưa cấu hình gemini.api.key cho FaceRecognitionService!");
        }

        try {
            // [SỬA 2] Thu nhỏ ảnh trước khi gửi
            String cleanRegistered = resizeToBase64(stripBase64Prefix(registeredFaceBase64));
            String cleanCaptured = resizeToBase64(stripBase64Prefix(capturedFaceBase64));

            String prompt = """
                    Bạn là hệ thống xác thực khuôn mặt chấm công.
                    Ảnh thứ nhất là ảnh khuôn mặt mẫu đã đăng ký của nhân viên.
                    Ảnh thứ hai là ảnh chụp trực tiếp từ webcam lúc nhân viên check-in.
                    Hãy so sánh đặc điểm khuôn mặt của hai ảnh.
                    Chỉ trả lời đúng một dòng theo định dạng sau, không giải thích thêm:
                    MATCH: YES
                    hoặc
                    MATCH: NO
                    """;

            JsonObject textPart = new JsonObject();
            textPart.addProperty("text", prompt);

            JsonArray parts = new JsonArray();
            parts.add(textPart);
            parts.add(buildInlineImagePart(cleanRegistered, "image/jpeg"));
            parts.add(buildInlineImagePart(cleanCaptured, "image/jpeg"));

            JsonObject content = new JsonObject();
            content.add("parts", parts);

            JsonArray contents = new JsonArray();
            contents.add(content);

            // [SỬA 1] Giảm "thinking" xuống mức thấp nhất để trả lời nhanh.
            // Không đặt temperature vì Gemini 3.x khuyến nghị dùng mặc định.
            JsonObject thinkingConfig = new JsonObject();
            thinkingConfig.addProperty("thinkingLevel", "MINIMAL");

            JsonObject generationConfig = new JsonObject();
            generationConfig.add("thinkingConfig", thinkingConfig);

            JsonObject body = new JsonObject();
            body.add("contents", contents);
            body.add("generationConfig", generationConfig);

            // [SỬA 3] Key đi theo header, không để trong URL (tránh lộ key vào log)
            String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                    + model + ":generateContent";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("x-goog-api-key", apiKey.trim());

            HttpEntity<String> entity = new HttpEntity<>(body.toString(), headers);

            long startTime = System.currentTimeMillis();
            ResponseEntity<String> response =
                    restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
            System.out.println("Gemini mất " + (System.currentTimeMillis() - startTime) + " ms");

            String aiReply = extractTextFromGeminiResponse(response.getBody());
            // Bỏ hết khoảng trắng để "MATCH:YES" và "MATCH: YES" đều nhận được
            String normalized = aiReply == null ? "" : aiReply.toUpperCase().replaceAll("\\s+", "");
            return normalized.contains("MATCH:YES");
        } catch (Exception e) {
            System.err.println("Lỗi xác thực khuôn mặt qua Gemini AI: " + e.getMessage());
            return false;
        }
    }

    private JsonObject buildInlineImagePart(String base64Data, String mimeType) {
        JsonObject inlineData = new JsonObject();
        inlineData.addProperty("mime_type", mimeType);
        inlineData.addProperty("data", base64Data);

        JsonObject part = new JsonObject();
        part.add("inline_data", inlineData);
        return part;
    }

    private String stripBase64Prefix(String base64) {
        String trimmed = base64.trim();
        int commaIndex = trimmed.indexOf(',');
        if (trimmed.startsWith("data:") && commaIndex != -1) {
            return trimmed.substring(commaIndex + 1);
        }
        return trimmed;
    }

    /**
     * Thu nhỏ ảnh về tối đa MAX_IMAGE_SIDE px ở cạnh dài, xuất lại JPEG base64.
     * Nếu có lỗi thì trả về ảnh gốc để không làm hỏng chức năng.
     */
    private String resizeToBase64(String base64) {
        try {
            byte[] bytes = Base64.getDecoder().decode(base64);
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(bytes));
            if (src == null) return base64;

            int w = src.getWidth();
            int h = src.getHeight();
            double scale = Math.min(1.0, (double) MAX_IMAGE_SIDE / Math.max(w, h));
            int newW = Math.max(1, (int) (w * scale));
            int newH = Math.max(1, (int) (h * scale));

            BufferedImage out = new BufferedImage(newW, newH, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = out.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(src, 0, 0, newW, newH, null);
            g.dispose();

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ImageIO.write(out, "jpg", bos);
            return Base64.getEncoder().encodeToString(bos.toByteArray());
        } catch (Exception e) {
            return base64;
        }
    }

    private String extractTextFromGeminiResponse(String rawJson) {
        if (rawJson == null || rawJson.isBlank()) return "";
        JsonObject root = JsonParser.parseString(rawJson).getAsJsonObject();
        JsonArray candidates = root.getAsJsonArray("candidates");
        if (candidates == null || candidates.isEmpty()) return "";

        JsonObject content = candidates.get(0).getAsJsonObject().getAsJsonObject("content");
        if (content == null) return "";

        JsonArray parts = content.getAsJsonArray("parts");
        if (parts == null || parts.isEmpty()) return "";

        // Ghép tất cả phần text (phòng khi model trả nhiều phần)
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            JsonObject p = parts.get(i).getAsJsonObject();
            if (p.has("text")) sb.append(p.get("text").getAsString());
        }
        return sb.toString();
    }
}
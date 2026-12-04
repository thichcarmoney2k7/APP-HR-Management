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
import java.util.List;

@Service
public class FaceRecognitionService {

    @Value("${gemini.api.key:}")
    private String apiKey;

    @Value("${gemini.model:gemini-3.1-flash-lite}")
    private String model;

    private static final int MAX_IMAGE_SIDE = 512;
    private final RestTemplate restTemplate = createRestTemplate();

    public record FaceVerifyResult(boolean valid, String reason) {}

    private static RestTemplate createRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(30000);
        return new RestTemplate(factory);
    }

    /**
     * 1. REGISTER: Kiểm tra ảnh đăng ký khuôn mặt mẫu có phải người thật hợp lệ không
     */
    public FaceVerifyResult validateRegistrationFace(String registerFaceBase64) {
        if (registerFaceBase64 == null || registerFaceBase64.isBlank()) {
            return new FaceVerifyResult(false, "Không nhận được dữ liệu ảnh từ webcam!");
        }

        String prompt = """
                Bạn là hệ thống kiểm duyệt ảnh đăng ký Face ID chấm công. Hãy kiểm tra nghiêm ngặt ảnh chụp từ webcam này:
                1. Phải có DUY NHẤT 1 khuôn mặt người thật đang ngồi/đứng trực tiếp trước camera.
                2. Khuôn mặt phải rõ nét, đủ sáng, nhìn thẳng, KHÔNG đeo khẩu trang hay kính râm che mặt.
                3. CẤU TRÚC CƠ THỂ: Khuôn mặt phải nối liền tự nhiên với phần cổ và vai của người thật trong khung hình (loại bỏ ảnh cắt ghép, mặt nạ hoặc ảnh thẻ).
                4. CHỐNG GIAN LẬN (LIVENESS): Tuyệt đối từ chối nếu phát hiện chụp lại qua màn hình điện thoại, máy tính bảng, laptop, ảnh in trên giấy, có viền thiết bị, ánh chói màn hình hoặc moiré pixel.

                Trả lời đúng 2 dòng theo định dạng sau, không giải thích dài dòng:
                VALID: YES hoặc NO
                REASON: [Nếu NO, ghi rõ lý do bằng tiếng Việt ngắn gọn dưới 15 từ; nếu YES ghi Hợp lệ]
                """;

        return callGeminiFaceCheck(prompt, List.of(registerFaceBase64));
    }

    /**
     * 2. CHECK-IN: Đối chiếu ảnh check-in với ảnh mẫu đã đăng ký + chống gian lận
     */
    public FaceVerifyResult verifyCheckIn(String registeredFaceBase64, String checkInFaceBase64) {
        return verifyLiveAttendance(registeredFaceBase64, checkInFaceBase64, "Check-in vào ca");
    }

    /**
     * 3. CHECK-OUT: Đối chiếu ảnh check-out với ảnh mẫu đã đăng ký + chống gian lận
     */
    public FaceVerifyResult verifyCheckOut(String registeredFaceBase64, String checkOutFaceBase64) {
        return verifyLiveAttendance(registeredFaceBase64, checkOutFaceBase64, "Check-out ra về");
    }

    private FaceVerifyResult verifyLiveAttendance(String registeredFaceBase64, String liveFaceBase64, String actionLabel) {
        if (registeredFaceBase64 == null || registeredFaceBase64.isBlank()) {
            return new FaceVerifyResult(false, "Nhân viên chưa đăng ký Face ID mẫu!");
        }
        if (liveFaceBase64 == null || liveFaceBase64.isBlank()) {
            return new FaceVerifyResult(false, "Không chụp được ảnh webcam lúc " + actionLabel + "!");
        }

        String prompt = String.format("""
                Bạn là hệ thống bảo mật xác thực khuôn mặt %s.
                - Ảnh 1: Ảnh khuôn mặt mẫu gốc đã đăng ký của nhân viên.
                - Ảnh 2: Ảnh chụp trực tiếp từ webcam tại thời điểm %s.

                Hãy kiểm tra nghiêm ngặt toàn bộ 4 tiêu chí sau:
                1. CHỐNG GIAN LẬN ẢNH GIẢ (ANTI-SPOOFING): Ảnh 2 bắt buộc là người thật đang đứng/ngồi trực tiếp trước webcam. Từ chối ngay nếu Ảnh 2 là ảnh chụp từ màn hình điện thoại, iPad, laptop, ảnh giấy in ra, có viền màn hình, phản chiếu ánh sáng màn hình hoặc tay cầm điện thoại đưa vào camera.
                2. LIỀN MẠCH CƠ THỂ: Trong Ảnh 2, đầu và khuôn mặt bắt buộc phải gắn liền tự nhiên với cổ và phần thân/vai bên dưới (không chấp nhận ảnh chân dung cắt rời hoặc vật thể che mất vùng cổ).
                3. KHỚP DANH TÍNH: Cấu trúc xương mặt, mắt, mũi, miệng, chân mày của người trong Ảnh 2 phải là CÙNG MỘT NGƯỜI với Ảnh 1.
                4. ĐỦ ĐIỀU KIỆN NHẬN DIỆN: Chỉ có 1 người trong khung hình, không che mặt.

                Chỉ trả lời đúng 2 dòng theo định dạng sau:
                VALID: YES hoặc NO
                REASON: [Nếu NO, nêu rõ lý do tiếng Việt ngắn gọn dưới 15 từ, ví dụ: "Phát hiện dùng ảnh qua màn hình điện thoại" hoặc "Khuôn mặt không khớp với người đã đăng ký"; nếu YES ghi Xác thực thành công]
                """, actionLabel, actionLabel);

        return callGeminiFaceCheck(prompt, List.of(registeredFaceBase64, liveFaceBase64));
    }

    private FaceVerifyResult callGeminiFaceCheck(String prompt, List<String> base64Images) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Chưa cấu hình gemini.api.key cho FaceRecognitionService!");
        }

        try {
            JsonArray parts = new JsonArray();
            JsonObject textPart = new JsonObject();
            textPart.addProperty("text", prompt);
            parts.add(textPart);

            for (String img : base64Images) {
                String cleanImg = resizeToBase64(stripBase64Prefix(img));
                parts.add(buildInlineImagePart(cleanImg, "image/jpeg"));
            }

            JsonObject content = new JsonObject();
            content.add("parts", parts);

            JsonArray contents = new JsonArray();
            contents.add(content);

            JsonObject thinkingConfig = new JsonObject();
            thinkingConfig.addProperty("thinkingLevel", "MINIMAL");

            JsonObject generationConfig = new JsonObject();
            generationConfig.add("thinkingConfig", thinkingConfig);

            JsonObject body = new JsonObject();
            body.add("contents", contents);
            body.add("generationConfig", generationConfig);

            String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                    + model + ":generateContent";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("x-goog-api-key", apiKey.trim());

            HttpEntity<String> entity = new HttpEntity<>(body.toString(), headers);
            ResponseEntity<String> response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);

            String aiReply = extractTextFromGeminiResponse(response.getBody());
            return parseVerifyResult(aiReply);
        } catch (Exception e) {
            System.err.println("Lỗi xác thực khuôn mặt qua Gemini AI: " + e.getMessage());
            return new FaceVerifyResult(false, "Lỗi kết nối AI xác thực khuôn mặt: " + e.getMessage());
        }
    }

    private FaceVerifyResult parseVerifyResult(String aiReply) {
        if (aiReply == null || aiReply.isBlank()) {
            return new FaceVerifyResult(false, "AI không phản hồi kết quả xác thực.");
        }
        String upper = aiReply.toUpperCase().replaceAll("\\s+", "");
        boolean isValid = upper.contains("VALID:YES");

        String reason = isValid ? "Xác thực thành công" : "Khuôn mặt không hợp lệ hoặc không khớp";
        for (String line : aiReply.split("\n")) {
            if (line.trim().toUpperCase().startsWith("REASON:")) {
                reason = line.substring(line.indexOf(':') + 1).trim();
                break;
            }
        }
        return new FaceVerifyResult(isValid, reason);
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
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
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

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            JsonObject p = parts.get(i).getAsJsonObject();
            if (p.has("text")) sb.append(p.get("text").getAsString());
        }
        return sb.toString();
    }
}
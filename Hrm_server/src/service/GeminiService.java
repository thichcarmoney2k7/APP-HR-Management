// Gọi AI: Trích xuất CV, Tạo câu hỏi phỏng vấn, Phân tích KPI
package service;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

@Service
public class GeminiService {

    private static final Logger LOGGER = Logger.getLogger(GeminiService.class.getName());

    private final GeminiGenerateContentClient geminiClient;

    public GeminiService(GeminiGenerateContentClient geminiClient) {
        this.geminiClient = geminiClient;
    }

    public String callGeminiAPI(String promptText) {
        try {
            return geminiClient.generateText(promptText, List.of());
        } catch (IllegalStateException error) {
            LOGGER.log(Level.SEVERE, "Gemini model chain failed: {0}", error.getMessage());
            return "Lỗi khi kết nối với AI Gemini: " + error.getMessage();
        }
    }
}

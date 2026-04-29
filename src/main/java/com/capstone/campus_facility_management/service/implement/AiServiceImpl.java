package com.capstone.campus_facility_management.service.implement;

import com.capstone.campus_facility_management.dto.request.AiAnalyzeRequest;
import com.capstone.campus_facility_management.service.AiService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeoutException;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiServiceImpl implements AiService {

    @Value("${gemini.api-url}")
    private String geminiApiUrl;

    @Value("${gemini.api-key}")
    private String geminiApiKey;

    private final ObjectMapper objectMapper;
    private final WebClient webClient;

    @Override
    public String analyzeWarehouseStats(AiAnalyzeRequest request) {
        try {
            // 1. Chuyển JSON stats thành String
            String statsJson = objectMapper.writeValueAsString(request.getStats());

            // 2. Viết Prompt bằng tiếng Việt
            String prompt = "Bạn là trợ lý quản lý kho thiết bị của một trường đại học. " +
                    "Dưới đây là số liệu tồn kho hiện tại (định dạng JSON): \n" + statsJson + "\n" +
                    "Hãy viết 3–5 câu nhận xét ngắn gọn bằng tiếng Việt theo phong cách báo cáo " +
                    "của người quản lý kho. Chỉ nêu những điểm đáng chú ý, cảnh báo nếu có bất thường. " +
                    "Không liệt kê lại số liệu một cách máy móc.";

            // 3. Build Body cho Gemini API
            Map<String, Object> requestBody = Map.of(
                    "contents", List.of(
                            Map.of("parts", List.of(
                                    Map.of("text", prompt)
                            ))
                    )
            );

            // 4. Gọi API Gemini qua WebClient
            Map<String, Object> response = webClient.post()
                    .uri(geminiApiUrl + "?key=" + geminiApiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(requestBody)
                    .retrieve()
                    .bodyToMono(Map.class)
                    .timeout(Duration.ofSeconds(10))
                    .block();

            // 5. Trích xuất câu trả lời từ Response của Gemini
            return extractTextFromGeminiResponse(response);

        } catch (WebClientResponseException.TooManyRequests e) {
            log.warn("Gemini rate limit hit");
            return "Hệ thống AI đang quá tải, vui lòng thử lại sau ít phút.";
        } catch (TimeoutException e) {
            log.warn("Gemini timeout sau 10 giây");
            return "Tính năng AI phản hồi quá chậm. Vui lòng thử lại sau.";
        } catch (JsonProcessingException e) {
            log.error("Lỗi khi parse JSON stats", e);
            return "Hệ thống đang gặp sự cố khi đọc dữ liệu phân tích.";
        } catch (Exception e) {
            log.error("Lỗi khi gọi API Google Gemini", e);
            return "Tính năng AI đang bận hoặc quá tải. Vui lòng tự đánh giá số liệu trên Dashboard.";
        }
    }

    private String extractTextFromGeminiResponse(Map<String, Object> response) {
        try {
            List<Map<String, Object>> candidates = (List<Map<String, Object>>) response.get("candidates");
            if (candidates != null && !candidates.isEmpty()) {
                Map<String, Object> content = (Map<String, Object>) candidates.get(0).get("content");
                List<Map<String, Object>> parts = (List<Map<String, Object>>) content.get("parts");
                return (String) parts.get(0).get("text");
            }
        } catch (Exception e) {
            log.warn("Không thể parse được format trả về từ Gemini: {}", e.getMessage());
        }
        return "Không có nhận xét nào được tạo ra từ AI.";
    }
}

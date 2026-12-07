
package org.example.backend_app.service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class AiPetService {

    private static final int MAX_ATTEMPTS_PER_MODEL = 2;
    private static final long BASE_RETRY_DELAY_MS = 1000L;
    private static final long MAX_RETRY_DELAY_MS = 4000L;
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    @Value("${gemini.api.key:}")
    private String apiKey;

    @Value("${gemini.api.model:gemini-3.5-flash-lite}")
    private String model;

    @Value("${gemini.api.fallback-models:gemini-3.1-flash-lite,gemini-3.6-flash,gemini-3.8-flash}")
    private String fallbackModels;

    private final ObjectMapper objectMapper;

    private final HttpClient httpClient;

    private static final String SYSTEM_PROMPT =
            "Bạn là AI Thú Y của ứng dụng HealthyPet. " +
                    "Bạn giao tiếp bằng tiếng Việt, thân thiện, dễ hiểu. " +
                    "Bạn hỗ trợ người dùng về dinh dưỡng, chăm sóc, " +
                    "vệ sinh, hành vi và sức khỏe chó mèo. " +

                    "Khi trả lời, hãy trình bày rõ ràng, có thể sử dụng " +
                    "các gạch đầu dòng để người dùng dễ đọc. " +

                    "Không được khẳng định chắc chắn một chẩn đoán bệnh " +
                    "khi chưa có thăm khám trực tiếp. " +

                    "Không tự ý kê đơn thuốc hoặc hướng dẫn liều thuốc. " +

                    "Nếu thú cưng có dấu hiệu nguy hiểm như khó thở, " +
                    "co giật, chảy máu nhiều, ngộ độc hoặc bất tỉnh, " +
                    "hãy khuyên người dùng đưa thú cưng đến cơ sở thú y " +
                    "ngay lập tức. " +

                    "Nếu không đủ thông tin để tư vấn, hãy hỏi thêm " +
                    "về loài, tuổi, cân nặng và triệu chứng của thú cưng.";

    public AiPetService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .build();
    }

    public String chat(String message) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Gemini API Key chưa được cấu hình"
            );
        }

        List<String> candidateModels = buildModelChain();
        String jsonBody = buildRequestJson(message);

        int lastErrorStatus = 0;
        String lastErrorDetail = "";
        boolean sawTransientFailure = false;

        for (String targetModel : candidateModels) {
            for (int attempt = 1; attempt <= MAX_ATTEMPTS_PER_MODEL; attempt++) {
                try {
                    System.out.println("Gemini Model đang gọi: " + targetModel
                            + " (lần " + attempt + "/" + MAX_ATTEMPTS_PER_MODEL + ")");

                    HttpResponse<String> response = sendGenerateContentRequest(targetModel, jsonBody);
                    int statusCode = response.statusCode();

                    if (statusCode >= 200 && statusCode < 300) {
                        String reply = extractReplyText(response.body());
                        if (reply != null && !reply.isBlank()) {
                            return reply;
                        }

                        System.err.println("Gemini model " + targetModel
                                + " trả về nội dung rỗng. Body: " + response.body());
                        lastErrorStatus = statusCode;
                        lastErrorDetail = "Gemini không trả về nội dung câu trả lời";
                        // Chuyển sang model dự phòng nếu model hiện tại trả về rỗng
                        break;
                    }

                    lastErrorStatus = statusCode;
                    lastErrorDetail = response.body();
                    System.err.println("Gemini Model [" + targetModel + "] HTTP Status: " + statusCode);
                    System.err.println("Gemini Error Body: " + response.body());

                    // Lỗi model không tồn tại (404): bỏ qua retry model này, chuyển ngay sang fallback
                    if (statusCode == 404) {
                        sawTransientFailure = true;
                        break;
                    }

                    // Lỗi tạm thời (408/429/500/502/503/504): retry với exponential backoff + jitter
                    if (isRetryableStatus(statusCode)) {
                        sawTransientFailure = true;
                        if (attempt < MAX_ATTEMPTS_PER_MODEL) {
                            sleepWithBackoff(attempt, response);
                            continue;
                        }
                        // Hết lượt retry cho model này -> thử model dự phòng tiếp theo
                        break;
                    }

                    // Lỗi cấu hình/xác thực/payload (400/401/402/403): thất bại ngay, không retry
                    throw new ResponseStatusException(
                            HttpStatus.BAD_GATEWAY,
                            "Gemini API trả về lỗi HTTP " + statusCode + ". Chi tiết: " + response.body()
                    );

                } catch (ResponseStatusException e) {
                    throw e;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new ResponseStatusException(
                            HttpStatus.SERVICE_UNAVAILABLE,
                            "Yêu cầu Gemini bị gián đoạn"
                    );
                } catch (IOException e) {
                    sawTransientFailure = true;
                    lastErrorDetail = e.getMessage();
                    System.err.println("Lỗi kết nối/timeout khi gọi Gemini model [" + targetModel
                            + "] (lần " + attempt + "): " + e.getMessage());
                    if (attempt < MAX_ATTEMPTS_PER_MODEL) {
                        try {
                            sleepWithBackoff(attempt, null);
                            continue;
                        } catch (InterruptedException ie) {
                            Thread.currentThread().interrupt();
                            throw new ResponseStatusException(
                                    HttpStatus.SERVICE_UNAVAILABLE,
                                    "Yêu cầu Gemini bị gián đoạn"
                            );
                        }
                    }
                    break;
                } catch (Exception e) {
                    System.err.println("LỖI XỬ LÝ PHẢN HỒI GEMINI (" + targetModel + "):");
                    e.printStackTrace();
                    throw new ResponseStatusException(
                            HttpStatus.BAD_GATEWAY,
                            "Không thể xử lý phản hồi từ Gemini: " + e.getMessage(),
                            e
                    );
                }
            }
        }

        if (sawTransientFailure) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Tất cả các model AI tạm thời quá tải (HTTP cuối: " + lastErrorStatus + "). Vui lòng thử lại sau."
            );
        }

        throw new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "Không thể nhận câu trả lời từ Gemini. Chi tiết: " + lastErrorDetail
        );
    }

    private List<String> buildModelChain() {
        Set<String> models = new LinkedHashSet<>();
        if (model != null && !model.isBlank()) {
            models.add(model.trim());
        } else {
            models.add("gemini-3.5-flash-lite");
        }

        if (fallbackModels != null && !fallbackModels.isBlank()) {
            for (String item : fallbackModels.split(",")) {
                String trimmed = item.trim();
                if (!trimmed.isEmpty()) {
                    models.add(trimmed);
                }
            }
        }
        return new ArrayList<>(models);
    }

    private String buildRequestJson(String message) {
        try {
            // Không gửi tham số deprecated (temperature/topP/topK) cho dòng Gemini 3.5+
            Map<String, Object> requestBody = Map.of(
                    "system_instruction",
                    Map.of(
                            "parts",
                            List.of(Map.of("text", SYSTEM_PROMPT))
                    ),
                    "contents",
                    List.of(
                            Map.of(
                                    "role", "user",
                                    "parts",
                                    List.of(Map.of("text", message))
                            )
                    ),
                    "generationConfig",
                    Map.of(
                            "maxOutputTokens", 2048
                    )
            );
            return objectMapper.writeValueAsString(requestBody);
        } catch (Exception e) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Không thể tạo dữ liệu yêu cầu Gemini: " + e.getMessage(),
                    e
            );
        }
    }

    private HttpResponse<String> sendGenerateContentRequest(String targetModel, String jsonBody)
            throws IOException, InterruptedException {
        String endpoint = "https://generativelanguage.googleapis.com/v1beta/models/"
                + targetModel
                + ":generateContent";

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(endpoint))
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                .build();

        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private String extractReplyText(String responseBody) {
        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode partsNode = root
                .path("candidates")
                .path(0)
                .path("content")
                .path("parts");

        if (!partsNode.isArray()) {
            return null;
        }

        StringBuilder replyBuilder = new StringBuilder();
        for (JsonNode part : partsNode) {
            // Bỏ qua các part suy luận nội bộ (thought=true) của các model hỗ trợ Thinking
            if (part.path("thought").asBoolean(false)) {
                continue;
            }
            JsonNode textNode = part.path("text");
            if (!textNode.isMissingNode() && !textNode.isNull()) {
                String chunk = textNode.asText();
                if (!chunk.isBlank()) {
                    if (replyBuilder.length() > 0) {
                        replyBuilder.append("\n");
                    }
                    replyBuilder.append(chunk);
                }
            }
        }
        return replyBuilder.toString().trim();
    }

    private boolean isRetryableStatus(int statusCode) {
        return statusCode == 408
                || statusCode == 429
                || statusCode == 500
                || statusCode == 502
                || statusCode == 503
                || statusCode == 504;
    }

    private void sleepWithBackoff(int attempt, HttpResponse<String> response) throws InterruptedException {
        long delayMs = BASE_RETRY_DELAY_MS * (1L << (attempt - 1));
        if (response != null) {
            String retryAfter = response.headers().firstValue("Retry-After").orElse(null);
            if (retryAfter != null && !retryAfter.isBlank()) {
                try {
                    long retryAfterSeconds = Long.parseLong(retryAfter.trim());
                    if (retryAfterSeconds > 0) {
                        delayMs = Math.max(delayMs, retryAfterSeconds * 1000L);
                    }
                } catch (NumberFormatException ignored) {
                    // Bỏ qua nếu Retry-After ở dạng HTTP-date
                }
            }
        }
        long jitterMs = ThreadLocalRandom.current().nextLong(100L, 400L);
        long finalDelayMs = Math.min(delayMs + jitterMs, MAX_RETRY_DELAY_MS);
        System.out.println("Tạm chờ " + finalDelayMs + "ms trước khi thử lại...");
        Thread.sleep(finalDelayMs);
    }
}

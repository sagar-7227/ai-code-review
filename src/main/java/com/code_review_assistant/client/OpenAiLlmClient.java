package com.code_review_assistant.client;

import com.code_review_assistant.dto.LLMReviewRequest;
import com.code_review_assistant.dto.ReviewComment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.*;

@Slf4j
@Component
@RequiredArgsConstructor
public class OpenAiLlmClient implements LlmClient {

    private final WebClient.Builder webClientBuilder;

    @Value("${openai.base-url}")
    private String baseUrl;

    @Value("${openai.api-key}")
    private String apiKey;

    @Value("${openai.model:gpt-4o-mini}")
    private String model;

    private static final int MAX_DIFF_LENGTH = 8000; // safe per-request cap

    @Override
    public List<ReviewComment> generateReviewComments(LLMReviewRequest request) {

        WebClient client = webClientBuilder
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .build();

        List<ReviewComment> finalComments = new ArrayList<>();

        for (LLMReviewRequest.FileChunk chunk : request.getChunks()) {

            String safeDiff = chunk.getDiff();
            if (safeDiff.length() > MAX_DIFF_LENGTH) {
                safeDiff = safeDiff.substring(0, MAX_DIFF_LENGTH) + "\n...TRUNCATED...";
            }

            log.info("🔍 Sending diff for file {} ({} chars)", chunk.getFilePath(), safeDiff.length());

            var body = Map.of(
                    "model", model,
                    "response_format", Map.of("type", "json_object"),
                    "messages", List.of(
                            Map.of("role", "system", "content",
                                    "You are a senior Java code reviewer. Return JSON with: filePath, lineNumber, severity, category, commentText."),
                            Map.of("role", "user", "content",
                                    "File: " + chunk.getFilePath() + "\nDiff:\n" + safeDiff)
                    )
            );

            try {
                Map<String, Object> json = client.post()
                        .uri("/v1/chat/completions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(body)
                        .retrieve()
                        .bodyToMono(Map.class)
                        .retryWhen(
                                Retry.fixedDelay(4, Duration.ofSeconds(3))
                                        .filter(ex -> ex instanceof WebClientResponseException.TooManyRequests)
                                        .doBeforeRetry(sig -> log.warn("Retrying due to 429 for file {} attempt {}",
                                                chunk.getFilePath(), sig.totalRetries() + 1))
                        )
                        .block();

                Map<String, Object> choices0 = (Map<String, Object>) ((List<?>) json.get("choices")).get(0);
                Map<String, Object> message = (Map<String, Object>) choices0.get("message");
                Map<String, Object> content = (Map<String, Object>) message.get("content");

                List<Map<String, Object>> comments = (List<Map<String, Object>>) content.get("comments");

                if (comments != null) {
                    for (Map<String, Object> c : comments) {
                        ReviewComment rc = new ReviewComment(
                                (String) c.get("filePath"),
                                ((Number) c.get("lineNumber")).intValue(),
                                (String) c.get("severity"),
                                (String) c.get("category"),
                                (String) c.get("commentText")
                        );
                        finalComments.add(rc);
                    }
                }

            } catch (Exception e) {
                log.error("❌ LLM failed for file {} : {}", chunk.getFilePath(), e.getMessage());
            }
        }

        return finalComments;
    }
}
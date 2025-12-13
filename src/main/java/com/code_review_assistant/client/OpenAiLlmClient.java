package com.code_review_assistant.client;

import com.code_review_assistant.dto.LLMReviewRequest;
import com.code_review_assistant.dto.ReviewComment;
import com.fasterxml.jackson.databind.ObjectMapper;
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
    private final ObjectMapper mapper = new ObjectMapper();

    @Value("${openai.base-url}")
    private String baseUrl;

    @Value("${openai.api-key}")
    private String apiKey;

    @Value("${openai.model:gpt-4o-mini}")
    private String model;

    private static final int MAX_DIFF_LENGTH = 8000;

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

            Map<String, Object> body = Map.of(
                    "model", model,
                    "response_format", Map.of("type", "json_object"),
                    "messages", List.of(
                            Map.of("role", "system", "content",
                                    "You are a senior Java code reviewer. Return ONLY JSON with: comments:[{filePath,lineNumber,severity,category,commentText}]."),
                            Map.of("role", "user", "content",
                                    "File: " + chunk.getFilePath() + "\nDiff:\n" + safeDiff)
                    )
            );

            try {

                Map response = client.post()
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

                if (response == null) {
                    log.error("❌ Null response from OpenAI for file {}", chunk.getFilePath());
                    continue;
                }

                // Extract content string
                Map choice = (Map)((List)response.get("choices")).get(0);
                Map message = (Map) choice.get("message");

                String contentString = (String) message.get("content");
                if (contentString == null) {
                    log.error("❌ No 'content' returned for file {}", chunk.getFilePath());
                    continue;
                }

                // Parse JSON string into a Map
                Map contentObj = mapper.readValue(contentString, Map.class);
                List<Map<String, Object>> comments = (List<Map<String, Object>>) contentObj.get("comments");

                if (comments != null) {
                    for (Map<String, Object> c : comments) {
                        finalComments.add(new ReviewComment(
                                (String) c.getOrDefault("filePath", chunk.getFilePath()),
                                ((Number) c.getOrDefault("lineNumber", 0)).intValue(),
                                (String) c.getOrDefault("severity", "INFO"),
                                (String) c.getOrDefault("category", "general"),
                                (String) c.getOrDefault("commentText", "")
                        ));
                    }
                }

            } catch (Exception e) {
                log.error("❌ LLM failed for file {} : {}", chunk.getFilePath(), e.getMessage());
            }
        }

        return finalComments;
    }
}
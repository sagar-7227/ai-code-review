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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class OpenAiLlmClient implements LlmClient {

    @Value("${openai.api-key}")
    private String apiKey;

    @Value("${openai.model}")
    private String model;

    @Value("${openai.base-url}")
    private String baseUrl;

    private final WebClient.Builder webClientBuilder;

    @Override
    public List<ReviewComment> generateReviewComments(LLMReviewRequest request) {

        String systemPrompt = """
            You are a senior Java code reviewer.
            Review the diff and produce JSON: filePath, lineNumber, severity, category, commentText.
            Focus on correctness, performance, readability.
            """;

        String userPrompt =
                "Repository: " + request.getRepository() + "\n" +
                        "Branch: " + request.getBranch() + "\n" +
                        "Author: " + request.getAuthor() + "\n" +
                        "Guidelines: " + String.join(", ", request.getGuidelines()) + "\n" +
                        "Diff:\n" + request.getDiff();

        WebClient client = webClientBuilder.baseUrl(baseUrl).build();

        var body = Map.of(
                "model", model,
                "response_format", Map.of(
                        "type", "json_schema",
                        "json_schema", Map.of(
                                "name", "code_review",
                                "schema", Map.of(
                                        "type", "object",
                                        "properties", Map.of(
                                                "comments", Map.of(
                                                        "type", "array",
                                                        "items", Map.of(
                                                                "type", "object",
                                                                "properties", Map.of(
                                                                        "filePath", Map.of("type", "string"),
                                                                        "lineNumber", Map.of("type", "integer"),
                                                                        "severity", Map.of("type", "string"),
                                                                        "category", Map.of("type", "string"),
                                                                        "commentText", Map.of("type", "string")
                                                                ),
                                                                "required", List.of("filePath", "lineNumber", "severity", "category", "commentText")
                                                        )
                                                )
                                        ),
                                        "required", List.of("comments")
                                )
                        )
                ),
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", userPrompt)
                )
        );

        log.info("body sent to open-ai:{}",body);

        String rawResponse = client.post()
                .uri("/v1/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(h -> h.setBearerAuth(apiKey))
                .bodyValue(body)
                .retrieve()
                .bodyToMono(String.class)
                .retryWhen(
                        Retry.backoff(3, Duration.ofSeconds(1))
                                .filter(ex -> ex instanceof WebClientResponseException.TooManyRequests)
                )
                .block();

        return new ArrayList<>(); // placeholder
    }

    // helper to JSON-escape
    private String toJsonString(String s) {
        return "\"" + s.replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }

    private String escape(String s) {
        return s.replace("\"", "\\\"");
    }
}

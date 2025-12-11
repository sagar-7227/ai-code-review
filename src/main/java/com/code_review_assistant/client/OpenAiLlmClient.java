package com.code_review_assistant.client;

import com.code_review_assistant.dto.LLMReviewRequest;
import com.code_review_assistant.dto.ReviewComment;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.ArrayList;
import java.util.List;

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
                Review the following diff and return JSON array of comments.
                Each comment has: filePath, lineNumber, severity(INFO|WARN|ERROR), category, commentText.
                Be concise and focus on correctness, performance and readability.
                """;

        String userContent = "Repository: " + request.getRepository() + "\n"
                + "Branch: " + request.getBranch() + "\n"
                + "Author: " + request.getAuthor() + "\n"
                + "Guidelines: " + String.join(", ", request.getGuidelines()) + "\n"
                + "Diff:\n" + request.getDiff();

        WebClient client = webClientBuilder.baseUrl(baseUrl).build();

        // Define request body according to OpenAI Chat Completion spec
        var response = client.post()
                .uri("")
                .contentType(MediaType.APPLICATION_JSON)
                .headers(h -> h.setBearerAuth(apiKey))
                .bodyValue("""
                    {
                      "model": "%s",
                      "response_format": { "type": "json_schema",
                                            "json_schema": {
                                               "name": "code_review",
                                               "schema": {
                                                 "type": "object",
                                                 "properties": {
                                                   "comments": {
                                                     "type": "array",
                                                     "items": {
                                                       "type": "object",
                                                       "properties": {
                                                         "filePath": { "type": "string" },
                                                         "lineNumber": { "type": "integer" },
                                                         "severity": { "type": "string" },
                                                         "category": { "type": "string" },
                                                         "commentText": { "type": "string" }
                                                       },
                                                       "required": ["filePath", "lineNumber", "severity", "category", "commentText"]
                                                     }
                                                   }
                                                 },
                                                 "required": ["comments"]
                                               }
                                            }
                                          },
                      "messages": [
                        { "role": "system", "content": %s },
                        { "role": "user", "content": %s }
                      ]
                    }
                    """.formatted(escape(model), toJsonString(systemPrompt), toJsonString(userContent)))
                .retrieve()
                .bodyToMono(String.class)
                .block();

        // Parse response JSON -> List<ReviewComment>
        // For brevity, assume `comments` is extracted via ObjectMapper
        // TODO: implement proper parsing logic
        return new ArrayList<>();
    }

    // helper to JSON-escape
    private String toJsonString(String s) {
        return "\"" + s.replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }

    private String escape(String s) {
        return s.replace("\"", "\\\"");
    }
}

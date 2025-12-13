package com.code_review_assistant.client;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.List;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class GitHubClient {

    private final WebClient.Builder webClientBuilder;

    @Value("${github.app.token}")
    private String githubToken;

    private WebClient githubClient() {
        return webClientBuilder
                .baseUrl("https://api.github.com")
                .defaultHeader("Authorization", "Bearer " + githubToken)
                .defaultHeader("Accept", "application/vnd.github+json")
                .build();
    }

    /** Fetch the diff of a PR */
    public String fetchPullRequestDiff(String repoFullName, int prNumber) {
        return githubClient()
                .get()
                .uri("/repos/" + repoFullName + "/pulls/" + prNumber)
                .header("Accept", "application/vnd.github.v3.diff")
                .retrieve()
                .bodyToMono(String.class)
                .block();
    }

    /**
     * Post a multi-comment review in a single call.
     */
    public void postReviewComments(String repoFullName,
                                   int prNumber,
                                   String summary,
                                   List<Map<String, Object>> commentsPayload) {

        var body = Map.of(
                "body", summary,
                "event", "COMMENT",   // Required for multi-comment reviews
                "comments", commentsPayload
        );

        log.info("📤 Sending GitHub review payload: {}", body);

        try {
            String response = githubClient()
                    .post()
                    .uri("/repos/" + repoFullName + "/pulls/" + prNumber + "/reviews")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();

            log.info("✅ GitHub review submitted: {}", response);

        } catch (WebClientResponseException ex) {
            log.error("""
                ❌ GitHub Review API failed
                Status: {}
                Message: {}
                Body: {}
                """, ex.getStatusCode(), ex.getMessage(), ex.getResponseBodyAsString());

            throw ex;
        }
    }
}
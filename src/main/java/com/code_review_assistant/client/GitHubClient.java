package com.code_review_assistant.client;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class GitHubClient {

    private final WebClient.Builder webClientBuilder;

    @Value("${github.app.token}")
    private String githubToken;

    public String fetchPullRequestDiff(String repoFullName, int prNumber) {
        WebClient client = webClientBuilder
                .baseUrl("https://api.github.com")
                .defaultHeader("Authorization", "Bearer " + githubToken)
                .defaultHeader("Accept", "application/vnd.github.v3.diff")
                .build();

        return client.get()
                .uri("/repos/{repo}/pulls/{number}", repoFullName, prNumber)
                .retrieve()
                .bodyToMono(String.class)
                .block();
    }

    public void postReviewComments(String repoFullName,
                                   int prNumber,
                                   String summary,
                                   List<Map<String, Object>> commentsPayload) {
        WebClient client = webClientBuilder
                .baseUrl("https://api.github.com")
                .defaultHeader("Authorization", "Bearer " + githubToken)
                .defaultHeader("Accept", "application/vnd.github+json")
                .build();

        var body = Map.of(
                "body", summary,
                "event", "COMMENT",
                "comments", commentsPayload
        );

        client.post()
                .uri("/repos/{repo}/pulls/{number}/reviews", repoFullName, prNumber)
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(body)
                .retrieve()
                .bodyToMono(String.class)
                .block();
    }
}

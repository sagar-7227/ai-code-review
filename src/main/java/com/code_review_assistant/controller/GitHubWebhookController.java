package com.code_review_assistant.controller;

import com.code_review_assistant.dto.GitHubPullRequestEvent;
import com.code_review_assistant.service.PullRequestReviewService;
import com.code_review_assistant.util.JsonUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/webhook/github")
@RequiredArgsConstructor
public class GitHubWebhookController {

    private final PullRequestReviewService reviewService;

    @Value("${github.app.webhook-secret}")
    private String webhookSecret;

    @PostMapping
    public ResponseEntity<String> handleWebhook(
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature,
            @RequestBody String payloadRaw) {

        // TODO: implement real HMAC SHA256 validation
        // For MVP, skip signature validation or just log it.

        // Deserialize payload manually to DTO
        GitHubPullRequestEvent event = JsonUtil.fromJson(payloadRaw, GitHubPullRequestEvent.class);

        if (!"opened".equals(event.getAction()) && !"synchronize".equals(event.getAction())) {
            return ResponseEntity.ok("Ignored action: " + event.getAction());
        }

        reviewService.handlePullRequestEvent(event);
        return ResponseEntity.ok("Accepted");
    }
}

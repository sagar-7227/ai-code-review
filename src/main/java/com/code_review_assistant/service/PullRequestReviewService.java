package com.code_review_assistant.service;

import com.code_review_assistant.client.GitHubClient;
import com.code_review_assistant.client.LlmClient;
import com.code_review_assistant.dto.GitHubPullRequestEvent;
import com.code_review_assistant.dto.LLMReviewRequest;
import com.code_review_assistant.dto.ReviewComment;
import com.code_review_assistant.model.PullRequestEntity;
import com.code_review_assistant.model.ReviewCommentEntity;
import com.code_review_assistant.model.ReviewEntity;
import com.code_review_assistant.repository.PullRequestRepository;
import com.code_review_assistant.repository.ReviewCommentRepository;
import com.code_review_assistant.repository.ReviewRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PullRequestReviewService {

    private final PullRequestRepository pullRequestRepository;
    private final ReviewRepository reviewRepository;
    private final ReviewCommentRepository reviewCommentRepository;
    private final GitHubClient gitHubClient;
    private final LlmClient llmClient;

    public void handlePullRequestEvent(GitHubPullRequestEvent event) {
        String repoFullName = event.getRepository().getFull_name();
        int prNumber = event.getPull_request().getNumber();
        Long providerPrId = event.getPull_request().getId();

        PullRequestEntity prEntity = pullRequestRepository
                .findByProviderPrIdAndRepositoryFullName(providerPrId, repoFullName)
                .orElseGet(() -> createPullRequestEntity(event, repoFullName, providerPrId));

        String diff = gitHubClient.fetchPullRequestDiff(repoFullName, prNumber);

        if (diff.contains("Binary files")) {
            // skip binary diffs to avoid exploding token count
            diff = diff.lines()
                    .filter(line -> !line.contains("Binary files"))
                    .reduce("", (a, b) -> a + "\n" + b);
        }

        LLMReviewRequest llmRequest = LLMReviewRequest.builder()
                .repository(repoFullName)
                .branch(event.getPull_request().getHead().getRef())
                .author(event.getPull_request().getUser().getLogin())
                .diff(diff)
                .guidelines(List.of(
                        "Use clean code principles",
                        "Avoid N+1 queries",
                        "Use Optional carefully",
                        "Avoid unnecessary object creation"
                ))
                .build();

        List<ReviewComment> comments = llmClient.generateReviewComments(llmRequest);

        ReviewEntity review = ReviewEntity.builder()
                .pullRequestId(prEntity.getId())
                .modelName("gpt-4o-mini")
                .summary("AI generated " + comments.size() + " review comments.")
                .createdAt(Instant.now())
                .build();
        review = reviewRepository.save(review);

        ReviewEntity finalReview = review;
        List<ReviewCommentEntity> commentEntities = comments.stream()
                .map(c -> ReviewCommentEntity.builder()
                        .reviewId(finalReview.getId())
                        .filePath(c.getFilePath())
                        .lineNumber(c.getLineNumber())
                        .severity(c.getSeverity())
                        .category(c.getCategory())
                        .commentText(c.getCommentText())
                        .build())
                .toList();
        reviewCommentRepository.saveAll(commentEntities);

        // prepare payload for GitHub
        List<Map<String, Object>> commentsPayload = comments.stream()
                .map(c -> {
                    Map<String, Object> m = new HashMap<>();
                    m.put("path", c.getFilePath());
                    m.put("position", c.getLineNumber());
                    m.put("body", c.getCommentText());
                    return m;
                })
                .collect(Collectors.toList());

        gitHubClient.postReviewComments(
                repoFullName,
                prNumber,
                review.getSummary(),
                commentsPayload
        );
    }

    private PullRequestEntity createPullRequestEntity(GitHubPullRequestEvent event,
                                                      String repoFullName,
                                                      Long providerPrId) {
        PullRequestEntity entity = PullRequestEntity.builder()
                .providerPrId(providerPrId)
                .repositoryFullName(repoFullName)
                .branchName(event.getPull_request().getHead().getRef())
                .author(event.getPull_request().getUser().getLogin())
                .status(event.getPull_request().getState())
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
        return pullRequestRepository.save(entity);
    }
}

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
import com.code_review_assistant.util.DiffSplitter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PullRequestReviewService {

    private final PullRequestRepository pullRequestRepository;
    private final ReviewRepository reviewRepository;
    private final ReviewCommentRepository reviewCommentRepository;
    private final GitHubClient gitHubClient;
    private final LlmClient llmClient;

    @Async
    public void handlePullRequestEvent(GitHubPullRequestEvent event) {

        String repoFullName = event.getRepository().getFull_name();
        int prNumber = event.getPull_request().getNumber();
        Long providerPrId = event.getPull_request().getId();

        PullRequestEntity prEntity = pullRequestRepository
                .findByProviderPrIdAndRepositoryFullName(providerPrId, repoFullName)
                .orElseGet(() -> createPullRequestEntity(event, repoFullName, providerPrId));

        log.info("📥 Fetching diff for PR {}/{}", repoFullName, prNumber);
        String fullDiff = gitHubClient.fetchPullRequestDiff(repoFullName, prNumber);

        fullDiff = fullDiff.lines()
                .filter(line -> !line.contains("Binary files"))
                .collect(Collectors.joining("\n"));

        log.info("🔍 Splitting diff into chunks per file...");
        List<DiffSplitter.FileDiff> fileChunks = DiffSplitter.splitIntoFiles(fullDiff);

        // Build LLM request
        LLMReviewRequest llmRequest = new LLMReviewRequest();
        llmRequest.setRepository(repoFullName);
        llmRequest.setAuthor(event.getPull_request().getUser().getLogin());
        llmRequest.setBranch(event.getPull_request().getHead().getRef());
        llmRequest.setChunks(
                fileChunks.stream()
                        .map(c -> new LLMReviewRequest.FileChunk(c.getFilePath(), c.getDiffContent()))
                        .toList()
        );

        log.info("🤖 Sending {} file chunks to LLM…", llmRequest.getChunks().size());
        List<ReviewComment> comments = llmClient.generateReviewComments(llmRequest);

        log.info("💾 Saving {} comments to DB", comments.size());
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

        // Convert lineNumber → GitHub diff position
        List<Map<String, Object>> commentsPayload = new ArrayList<>();

        for (ReviewComment comment : comments) {

            DiffSplitter.FileDiff fileDiff = fileChunks.stream()
                    .filter(f -> f.getFilePath().equals(comment.getFilePath()))
                    .findFirst()
                    .orElse(null);

            if (fileDiff == null) {
                log.warn("⚠ No matching diff found for file {}", comment.getFilePath());
                continue;
            }

            Integer position = findPositionInDiff(fileDiff.getDiffContent(), comment.getLineNumber());

            if (position == null) {
                log.warn("⚠ Unable to map line {} → diff position for file {}",
                        comment.getLineNumber(), comment.getFilePath());
                continue;
            }

            Map<String, Object> payload = new HashMap<>();
            payload.put("path", comment.getFilePath());
            payload.put("position", position);
            payload.put("body", comment.getCommentText());

            commentsPayload.add(payload);
        }

        log.info("📤 Posting {} inline comments to GitHub…", commentsPayload.size());
        gitHubClient.postReviewComments(
                repoFullName,
                prNumber,
                review.getSummary(),
                commentsPayload
        );

        log.info("✅ Review completed successfully.");
    }

    /**
     * Convert actual line number → GitHub diff position.
     */
    private Integer findPositionInDiff(String diff, int targetNewLine) {

        int position = 0;
        int currentNewLine = 0;

        for (String line : diff.split("\n")) {

            if (line.startsWith("@@")) {
                // parse hunk header: @@ -a,b +c,d @@
                String[] parts = line.split(" ");
                String newRange = parts[2]; // e.g. "+14,7"

                String[] nums = newRange.substring(1).split(",");
                currentNewLine = Integer.parseInt(nums[0]); // new file starting line

                position = 0;
                continue;
            }

            if (line.startsWith("+") || line.startsWith(" ")) {
                position++;

                if (currentNewLine == targetNewLine) {
                    return position;
                }

                currentNewLine++;
            }

            // "-" is deletion → diff position increments but not new file line
            if (line.startsWith("-")) {
                position++;
            }
        }

        return null;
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
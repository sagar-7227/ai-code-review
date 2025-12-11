package com.code_review_assistant.client;

import com.code_review_assistant.dto.LLMReviewRequest;
import com.code_review_assistant.dto.ReviewComment;

import java.util.List;

public interface LlmClient {
    List<ReviewComment> generateReviewComments(LLMReviewRequest request);
}

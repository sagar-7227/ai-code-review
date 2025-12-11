package com.code_review_assistant.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class LLMReviewRequest {
    private String repository;
    private String branch;
    private String author;
    private String diff;          // unified diff for PR
    private List<String> guidelines;
}
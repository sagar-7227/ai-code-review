package com.code_review_assistant.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
public class LLMReviewRequest {

    private String repository;
    private String branch;
    private String author;

    private List<FileChunk> chunks;

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class FileChunk {
        private String filePath;
        private String diff;
    }
}
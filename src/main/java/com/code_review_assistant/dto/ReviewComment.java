package com.code_review_assistant.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ReviewComment {
    private String filePath;
    private Integer lineNumber;
    private String severity;   // INFO/WARN/ERROR
    private String category;   // style/performance/security
    private String commentText;
}

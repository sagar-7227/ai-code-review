package com.code_review_assistant.dto;

import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReviewComment {
    private String filePath;
    private Integer lineNumber;
    private String severity;   // INFO/WARN/ERROR
    private String category;   // style/performance/security
    private String commentText;
}

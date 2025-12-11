package com.code_review_assistant.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "review_comments")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReviewCommentEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long reviewId;
    private String filePath;
    private Integer lineNumber;
    private String severity;
    private String category;

    @Column(columnDefinition = "TEXT")
    private String commentText;
}

package com.code_review_assistant.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "reviews")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReviewEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long pullRequestId;
    private String modelName;

    @Column(columnDefinition = "TEXT")
    private String summary;

    private Instant createdAt;
}

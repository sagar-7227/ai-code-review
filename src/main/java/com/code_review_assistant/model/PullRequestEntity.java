package com.code_review_assistant.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "pull_requests")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PullRequestEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long providerPrId;
    private String repositoryFullName;
    private String branchName;
    private String author;
    private String status;

    private Instant createdAt;
    private Instant updatedAt;
}

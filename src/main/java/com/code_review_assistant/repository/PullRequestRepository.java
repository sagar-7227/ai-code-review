package com.code_review_assistant.repository;

import com.code_review_assistant.model.PullRequestEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PullRequestRepository extends JpaRepository<PullRequestEntity, Long> {
    Optional<PullRequestEntity> findByProviderPrIdAndRepositoryFullName(Long prId, String repoFullName);
}
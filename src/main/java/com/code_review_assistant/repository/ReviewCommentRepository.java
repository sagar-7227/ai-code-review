package com.code_review_assistant.repository;

import com.code_review_assistant.model.ReviewCommentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReviewCommentRepository extends JpaRepository<ReviewCommentEntity, Long> {
}

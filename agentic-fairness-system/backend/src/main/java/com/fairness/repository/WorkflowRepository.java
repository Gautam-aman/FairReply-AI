package com.fairness.repository;

import com.fairness.domain.WorkflowEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowRepository extends JpaRepository<WorkflowEntity, Long> {
    Optional<WorkflowEntity> findByWorkflowId(UUID workflowId);
}

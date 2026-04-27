package com.fairness.repository;

import com.fairness.domain.MetricResultEntity;
import com.fairness.domain.WorkflowEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MetricResultRepository extends JpaRepository<MetricResultEntity, Long> {
    List<MetricResultEntity> findByWorkflowOrderByComputedAtAsc(WorkflowEntity workflow);
    void deleteByWorkflow(WorkflowEntity workflow);
}

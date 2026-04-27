package com.fairness.api;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record WorkflowResponse(
        UUID workflowId,
        String status,
        String datasetPath,
        String modelPath,
        List<String> protectedAttributes,
        String targetColumn,
        Instant createdAt,
        Instant updatedAt,
        Instant completedAt,
        Map<String, Object> metrics
) {
}

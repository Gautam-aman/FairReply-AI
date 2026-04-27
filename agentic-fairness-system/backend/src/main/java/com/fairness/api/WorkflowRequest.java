package com.fairness.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

public record WorkflowRequest(
        @NotBlank String datasetPath,
        String modelPath,
        @NotEmpty List<String> protectedAttributes,
        @NotBlank String targetColumn
) {
}

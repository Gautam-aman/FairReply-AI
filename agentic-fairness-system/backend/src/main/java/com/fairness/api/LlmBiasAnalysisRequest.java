package com.fairness.api;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

public record LlmBiasAnalysisRequest(
        @NotBlank String question,
        List<String> providers
) {
}

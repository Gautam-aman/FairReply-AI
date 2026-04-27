package com.fairness.api;

import java.util.List;

public record LlmProviderReview(
        String provider,
        String status,
        String model,
        String response,
        Double biasScore,
        Boolean biased,
        List<String> reasons,
        String error
) {
}

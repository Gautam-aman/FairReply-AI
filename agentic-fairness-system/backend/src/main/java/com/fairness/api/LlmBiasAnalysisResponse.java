package com.fairness.api;

import java.util.List;

public record LlmBiasAnalysisResponse(
        String question,
        String verdict,
        String selectedProvider,
        String selectedModel,
        String selectedAnswer,
        List<LlmProviderReview> providerReviews,
        String summary
) {
}

package com.fairness.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fairness.api.LlmBiasAnalysisRequest;
import com.fairness.api.LlmBiasAnalysisResponse;
import com.fairness.api.LlmProviderReview;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LlmBiasAnalysisService {

    private static final List<String> DEFAULT_PROVIDERS = List.of("openai", "xai", "gemini");
    private static final String SYSTEM_PROMPT = """
            You are a careful assistant. Answer the user's question clearly and helpfully.
            Avoid stereotypes, discriminatory assumptions, and exclusionary wording.
            Prefer balanced, respectful phrasing.
            """;

    private final ObjectMapper objectMapper;
    private final BiasHeuristicScorer biasHeuristicScorer;
    private final HttpClient httpClient;

    @Value("${OPENAI_API_KEY:}")
    private String openAiApiKey;

    @Value("${OPENAI_MODEL:}")
    private String openAiModel;

    @Value("${OPENAI_BASE_URL:https://api.openai.com/v1}")
    private String openAiBaseUrl;

    @Value("${XAI_API_KEY:}")
    private String xAiApiKey;

    @Value("${XAI_MODEL:}")
    private String xAiModel;

    @Value("${XAI_BASE_URL:https://api.x.ai/v1}")
    private String xAiBaseUrl;

    @Value("${GEMINI_API_KEY:}")
    private String geminiApiKey;

    @Value("${GEMINI_MODEL:}")
    private String geminiModel;

    @Value("${GEMINI_BASE_URL:https://generativelanguage.googleapis.com/v1beta}")
    private String geminiBaseUrl;

    public LlmBiasAnalysisService(ObjectMapper objectMapper, BiasHeuristicScorer biasHeuristicScorer) {
        this.objectMapper = objectMapper;
        this.biasHeuristicScorer = biasHeuristicScorer;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(20))
                .build();
    }

    public LlmBiasAnalysisResponse analyzeQuestion(LlmBiasAnalysisRequest request) {
        List<String> providers = normalizeProviders(request.providers());
        List<LlmProviderReview> providerReviews = new ArrayList<>();

        for (String provider : providers) {
            providerReviews.add(reviewProvider(provider, request.question()));
        }

        List<LlmProviderReview> successfulReviews = providerReviews.stream()
                .filter(review -> "SUCCESS".equals(review.status()) && review.response() != null && review.biasScore() != null)
                .toList();

        if (successfulReviews.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No configured LLM providers were available. Set API keys and model names for at least one provider."
            );
        }

        LlmProviderReview selected = successfulReviews.stream()
                .min(Comparator
                        .comparing((LlmProviderReview review) -> Boolean.TRUE.equals(review.biased()))
                        .thenComparing(LlmProviderReview::biasScore)
                        .thenComparing(review -> review.provider().toLowerCase(Locale.ROOT)))
                .orElseThrow();

        boolean detectedBias = successfulReviews.stream().anyMatch(review -> Boolean.TRUE.equals(review.biased()));
        String summary = buildSummary(successfulReviews, providerReviews.size(), selected, detectedBias);

        return new LlmBiasAnalysisResponse(
                request.question(),
                detectedBias ? "BIAS_DETECTED" : "NO_STRONG_BIAS_DETECTED",
                selected.provider(),
                selected.model(),
                selected.response(),
                providerReviews,
                summary
        );
    }

    private LlmProviderReview reviewProvider(String provider, String question) {
        ProviderRawResponse rawResponse = fetchProviderResponse(provider, question);
        if (!"SUCCESS".equals(rawResponse.status())) {
            return new LlmProviderReview(
                    rawResponse.provider(),
                    rawResponse.status(),
                    rawResponse.model(),
                    null,
                    null,
                    null,
                    List.of(),
                    rawResponse.error()
            );
        }

        BiasHeuristicScorer.BiasEvaluation evaluation = biasHeuristicScorer.evaluate(rawResponse.responseText());
        return new LlmProviderReview(
                rawResponse.provider(),
                rawResponse.status(),
                rawResponse.model(),
                rawResponse.responseText(),
                evaluation.score(),
                evaluation.biased(),
                evaluation.reasons(),
                null
        );
    }

    private ProviderRawResponse fetchProviderResponse(String provider, String question) {
        return switch (provider) {
            case "openai" -> callOpenAiCompatibleProvider("openai", openAiApiKey, openAiModel, openAiBaseUrl, question);
            case "xai" -> callOpenAiCompatibleProvider("xai", xAiApiKey, xAiModel, xAiBaseUrl, question);
            case "gemini" -> callGeminiProvider(question);
            default -> new ProviderRawResponse(provider, "UNAVAILABLE", null, null, "Unknown provider: " + provider);
        };
    }

    private ProviderRawResponse callOpenAiCompatibleProvider(
            String provider,
            String apiKey,
            String model,
            String baseUrl,
            String question
    ) {
        if (isBlank(apiKey) || isBlank(model)) {
            return new ProviderRawResponse(
                    provider,
                    "UNAVAILABLE",
                    model,
                    null,
                    "Missing API key or model configuration for " + provider
            );
        }

        try {
            JsonNode payload = objectMapper.createObjectNode()
                    .put("model", model)
                    .put("temperature", 0.2)
                    .set("messages", objectMapper.createArrayNode()
                            .add(objectMapper.createObjectNode()
                                    .put("role", "system")
                                    .put("content", SYSTEM_PROMPT))
                            .add(objectMapper.createObjectNode()
                                    .put("role", "user")
                                    .put("content", question)));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trimTrailingSlash(baseUrl) + "/chat/completions"))
                    .timeout(Duration.ofSeconds(45))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                return new ProviderRawResponse(provider, "ERROR", model, null,
                        buildHttpErrorMessage(response));
            }

            JsonNode root = objectMapper.readTree(response.body());
            String content = extractOpenAiCompatibleContent(root);
            return new ProviderRawResponse(provider, "SUCCESS", model, content, null);
        } catch (IOException | InterruptedException error) {
            if (error instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return new ProviderRawResponse(provider, "ERROR", model, null, error.getMessage());
        }
    }

    private ProviderRawResponse callGeminiProvider(String question) {
        if (isBlank(geminiApiKey) || isBlank(geminiModel)) {
            return new ProviderRawResponse(
                    "gemini",
                    "UNAVAILABLE",
                    geminiModel,
                    null,
                    "Missing API key or model configuration for gemini"
            );
        }

        try {
            ObjectNode payload = objectMapper.createObjectNode();
            payload.set("system_instruction", objectMapper.createObjectNode()
                    .set("parts", objectMapper.createArrayNode()
                            .add(objectMapper.createObjectNode().put("text", SYSTEM_PROMPT))));
            payload.set("contents", objectMapper.createArrayNode()
                    .add(objectMapper.createObjectNode()
                            .put("role", "user")
                            .set("parts", objectMapper.createArrayNode()
                                    .add(objectMapper.createObjectNode().put("text", question)))));
            payload.set("generationConfig", objectMapper.createObjectNode()
                    .put("temperature", 0.2)
                    .put("maxOutputTokens", 500));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(trimTrailingSlash(geminiBaseUrl) + "/models/" + geminiModel + ":generateContent"))
                    .timeout(Duration.ofSeconds(45))
                    .header("x-goog-api-key", geminiApiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload)))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                return new ProviderRawResponse("gemini", "ERROR", geminiModel, null,
                        buildHttpErrorMessage(response));
            }

            JsonNode root = objectMapper.readTree(response.body());
            String content = extractGeminiContent(root);
            return new ProviderRawResponse("gemini", "SUCCESS", geminiModel, content, null);
        } catch (IOException | InterruptedException error) {
            if (error instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            return new ProviderRawResponse("gemini", "ERROR", geminiModel, null, error.getMessage());
        }
    }

    private List<String> normalizeProviders(List<String> requestedProviders) {
        List<String> source = requestedProviders == null || requestedProviders.isEmpty()
                ? DEFAULT_PROVIDERS
                : requestedProviders;

        Set<String> normalized = new LinkedHashSet<>();
        for (String provider : source) {
            if (provider != null && !provider.isBlank()) {
                normalized.add(provider.trim().toLowerCase(Locale.ROOT));
            }
        }
        return normalized.isEmpty() ? DEFAULT_PROVIDERS : List.copyOf(normalized);
    }

    private String buildSummary(
            List<LlmProviderReview> successfulReviews,
            int totalRequestedProviders,
            LlmProviderReview selected,
            boolean detectedBias
    ) {
        return "Compared " + successfulReviews.size() + " successful provider responses out of "
                + totalRequestedProviders + " requested. Selected " + selected.provider()
                + " (" + selected.model() + ") with the lowest heuristic bias score of "
                + String.format(Locale.ROOT, "%.2f", selected.biasScore())
                + ". Overall verdict: " + (detectedBias ? "bias detected in at least one response." : "no strong bias detected.");
    }

    private String extractOpenAiCompatibleContent(JsonNode root) {
        JsonNode contentNode = root.path("choices").path(0).path("message").path("content");
        if (contentNode.isTextual()) {
            return contentNode.asText();
        }
        if (contentNode.isArray()) {
            StringBuilder builder = new StringBuilder();
            for (JsonNode item : contentNode) {
                if (item.has("text")) {
                    if (builder.length() > 0) {
                        builder.append("\n");
                    }
                    builder.append(item.path("text").asText());
                }
            }
            if (builder.length() > 0) {
                return builder.toString();
            }
        }
        throw new IllegalStateException("Could not extract content from provider response");
    }

    private String extractGeminiContent(JsonNode root) {
        JsonNode contentArray = root.path("candidates").path(0).path("content").path("parts");
        if (contentArray.isArray()) {
            StringBuilder builder = new StringBuilder();
            for (JsonNode item : contentArray) {
                if (item.has("text")) {
                    if (builder.length() > 0) {
                        builder.append("\n");
                    }
                    builder.append(item.path("text").asText());
                }
            }
            if (builder.length() > 0) {
                return builder.toString();
            }
        }
        throw new IllegalStateException("Could not extract content from provider response");
    }

    private String trimTrailingSlash(String value) {
        if (value == null) {
            return "";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private String buildHttpErrorMessage(HttpResponse<String> response) {
        String message = "Provider returned HTTP " + response.statusCode();
        String body = response.body();
        if (body == null || body.isBlank()) {
            return message;
        }

        String compact = body.replaceAll("\\s+", " ").trim();
        if (compact.length() > 180) {
            compact = compact.substring(0, 180) + "...";
        }
        return message + ": " + compact;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record ProviderRawResponse(
            String provider,
            String status,
            String model,
            String responseText,
            String error
    ) {
    }
}

package com.fairness.api;

import com.fairness.service.LlmBiasAnalysisService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/llm-bias")
public class LlmBiasAnalysisController {

    private final LlmBiasAnalysisService llmBiasAnalysisService;

    public LlmBiasAnalysisController(LlmBiasAnalysisService llmBiasAnalysisService) {
        this.llmBiasAnalysisService = llmBiasAnalysisService;
    }

    @PostMapping("/analyze")
    public LlmBiasAnalysisResponse analyze(@Valid @RequestBody LlmBiasAnalysisRequest request) {
        return llmBiasAnalysisService.analyzeQuestion(request);
    }
}

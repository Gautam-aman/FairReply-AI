package com.fairness.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fairness.service.WorkflowService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class AgentResultListener {

    private final WorkflowService workflowService;
    private final ObjectMapper objectMapper;

    public AgentResultListener(WorkflowService workflowService, ObjectMapper objectMapper) {
        this.workflowService = workflowService;
        this.objectMapper = objectMapper;
    }

    @KafkaListener(topics = "agent-results", groupId = "fairness-backend")
    public void onMessage(String message) throws JsonProcessingException {
        workflowService.handleAgentResult(objectMapper.readValue(message, AgentResultMessage.class));
    }
}

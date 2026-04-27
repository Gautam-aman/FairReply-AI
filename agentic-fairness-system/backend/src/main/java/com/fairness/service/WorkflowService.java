package com.fairness.service;

import com.fairness.api.WorkflowRequest;
import com.fairness.api.WorkflowResponse;
import com.fairness.domain.MetricResultEntity;
import com.fairness.domain.WorkflowEntity;
import com.fairness.domain.WorkflowStatus;
import com.fairness.messaging.AgentResultMessage;
import com.fairness.messaging.WorkflowRequestMessage;
import com.fairness.repository.MetricResultRepository;
import com.fairness.repository.WorkflowRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class WorkflowService {

    private static final double FAIRNESS_THRESHOLD = 0.80;

    private final WorkflowRepository workflowRepository;
    private final MetricResultRepository metricResultRepository;
    private final KafkaTemplate<String, WorkflowRequestMessage> kafkaTemplate;

    public WorkflowService(
            WorkflowRepository workflowRepository,
            MetricResultRepository metricResultRepository,
            KafkaTemplate<String, WorkflowRequestMessage> kafkaTemplate
    ) {
        this.workflowRepository = workflowRepository;
        this.metricResultRepository = metricResultRepository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Transactional
    public WorkflowResponse createWorkflow(WorkflowRequest request) {
        WorkflowEntity workflow = new WorkflowEntity();
        workflow.setWorkflowId(UUID.randomUUID());
        workflow.setStatus(WorkflowStatus.RUNNING);
        workflow.setDatasetPath(request.datasetPath());
        workflow.setModelPath(blankToNull(request.modelPath()));
        workflow.setProtectedAttributes(String.join(",", request.protectedAttributes()));
        workflow.setTargetColumn(request.targetColumn());

        WorkflowEntity savedWorkflow = workflowRepository.save(workflow);

        WorkflowRequestMessage message = new WorkflowRequestMessage();
        message.setWorkflowId(savedWorkflow.getWorkflowId());
        message.setDatasetPath(savedWorkflow.getDatasetPath());
        message.setModelPath(savedWorkflow.getModelPath());
        message.setProtectedAttributes(parseProtectedAttributes(savedWorkflow.getProtectedAttributes()));
        message.setTargetColumn(savedWorkflow.getTargetColumn());

        kafkaTemplate.send("agent-bias-detection-requests", savedWorkflow.getWorkflowId().toString(), message);
        return toResponse(savedWorkflow, Map.of());
    }

    @Transactional(readOnly = true)
    public WorkflowResponse getWorkflow(UUID workflowId) {
        WorkflowEntity workflow = getWorkflowEntity(workflowId);
        Map<String, Object> metrics = buildMetricsSummary(metricResultRepository.findByWorkflowOrderByComputedAtAsc(workflow));
        return toResponse(workflow, metrics);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getWorkflowResults(UUID workflowId) {
        WorkflowEntity workflow = getWorkflowEntity(workflowId);
        List<MetricResultEntity> metrics = metricResultRepository.findByWorkflowOrderByComputedAtAsc(workflow);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("workflowId", workflow.getWorkflowId());
        response.put("status", workflow.getStatus());
        response.put("error", workflow.getErrorMessage());
        response.put("metrics", buildMetricsSummary(metrics));
        return response;
    }

    @Transactional
    public void handleAgentResult(AgentResultMessage message) {
        if (message.getWorkflowId() == null) {
            return;
        }

        WorkflowEntity workflow = getWorkflowEntity(message.getWorkflowId());
        metricResultRepository.deleteByWorkflow(workflow);

        if ("COMPLETED".equalsIgnoreCase(message.getStatus())) {
            workflow.setStatus(WorkflowStatus.COMPLETED);
            workflow.setCompletedAt(Instant.now());
            workflow.setErrorMessage(null);
            persistMetrics(workflow, message);
        } else {
            workflow.setStatus(WorkflowStatus.FAILED);
            workflow.setCompletedAt(Instant.now());
            workflow.setErrorMessage(message.getError());
        }

        workflowRepository.save(workflow);
    }

    private void persistMetrics(WorkflowEntity workflow, AgentResultMessage message) {
        Map<String, Object> metrics = message.getMetrics();
        if (metrics == null || metrics.isEmpty()) {
            return;
        }

        List<String> affectedGroups = castStringList(metrics.get("affected_groups"));
        List<MetricResultEntity> metricEntities = new ArrayList<>();

        for (Map.Entry<String, Object> entry : metrics.entrySet()) {
            if (entry.getValue() instanceof Number number) {
                metricEntities.add(buildMetricEntity(workflow, message.getAgentName(), entry.getKey(),
                        number.doubleValue(), affectedGroups, null));
            } else if (entry.getValue() instanceof Boolean boolValue) {
                metricEntities.add(buildMetricEntity(workflow, message.getAgentName(), entry.getKey(),
                        boolValue ? 1.0 : 0.0, affectedGroups, boolValue));
            } else if (entry.getValue() instanceof Map<?, ?> nestedMap) {
                nestedMap.forEach((nestedKey, nestedValue) -> {
                    if (nestedValue instanceof Number nestedNumber) {
                        String metricName = entry.getKey() + "." + nestedKey;
                        metricEntities.add(buildMetricEntity(workflow, message.getAgentName(), metricName,
                                nestedNumber.doubleValue(), affectedGroups, thresholdState(metricName, nestedNumber.doubleValue())));
                    }
                });
            }
        }

        metricResultRepository.saveAll(metricEntities);
    }

    private MetricResultEntity buildMetricEntity(
            WorkflowEntity workflow,
            String agentName,
            String metricName,
            Double metricValue,
            List<String> affectedGroups,
            Boolean explicitPassedThreshold
    ) {
        MetricResultEntity entity = new MetricResultEntity();
        entity.setWorkflow(workflow);
        entity.setAgentName(agentName == null ? "unknown" : agentName);
        entity.setMetricName(metricName);
        entity.setMetricValue(metricValue);
        entity.setThresholdValue(metricName.contains("di_ratio") ? FAIRNESS_THRESHOLD : null);
        entity.setPassedThreshold(explicitPassedThreshold != null ? explicitPassedThreshold : thresholdState(metricName, metricValue));
        entity.setAffectedGroups(String.join(",", affectedGroups));
        entity.setMetadataJson(null);
        return entity;
    }

    private Boolean thresholdState(String metricName, Double metricValue) {
        if (metricName.contains("di_ratio")) {
            return metricValue >= FAIRNESS_THRESHOLD;
        }
        return null;
    }

    private WorkflowEntity getWorkflowEntity(UUID workflowId) {
        return workflowRepository.findByWorkflowId(workflowId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workflow not found: " + workflowId));
    }

    private WorkflowResponse toResponse(WorkflowEntity workflow, Map<String, Object> metrics) {
        return new WorkflowResponse(
                workflow.getWorkflowId(),
                workflow.getStatus().name(),
                workflow.getDatasetPath(),
                workflow.getModelPath(),
                parseProtectedAttributes(workflow.getProtectedAttributes()),
                workflow.getTargetColumn(),
                workflow.getCreatedAt(),
                workflow.getUpdatedAt(),
                workflow.getCompletedAt(),
                metrics
        );
    }

    private List<String> parseProtectedAttributes(String serialized) {
        if (serialized == null || serialized.isBlank()) {
            return List.of();
        }
        return List.of(serialized.split(","));
    }

    private List<String> castStringList(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        return List.of();
    }

    private Map<String, Object> buildMetricsSummary(List<MetricResultEntity> metrics) {
        Map<String, Object> response = new LinkedHashMap<>();
        List<Map<String, Object>> metricList = metrics.stream().map(metric -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", metric.getMetricName());
            item.put("value", metric.getMetricValue());
            item.put("thresholdValue", metric.getThresholdValue());
            item.put("passedThreshold", metric.getPassedThreshold());
            item.put("affectedGroups", metric.getAffectedGroups());
            item.put("computedAt", metric.getComputedAt());
            return item;
        }).collect(Collectors.toList());
        response.put("items", metricList);

        boolean hasFailedFairnessMetric = metrics.stream()
                .anyMatch(metric -> Boolean.FALSE.equals(metric.getPassedThreshold()));
        response.put("overallFairnessStatus", hasFailedFairnessMetric ? "BIASED" : "FAIR");
        return response;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}

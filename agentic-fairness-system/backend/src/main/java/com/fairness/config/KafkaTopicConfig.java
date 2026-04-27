package com.fairness.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
@ConditionalOnProperty(name = "fairness.kafka.topics.enabled", havingValue = "true", matchIfMissing = true)
public class KafkaTopicConfig {

    @Bean
    public NewTopic workflowRequestTopic() {
        return TopicBuilder.name("agent-bias-detection-requests").partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic agentResultsTopic() {
        return TopicBuilder.name("agent-results").partitions(1).replicas(1).build();
    }
}

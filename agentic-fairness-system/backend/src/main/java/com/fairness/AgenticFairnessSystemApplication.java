package com.fairness;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.kafka.annotation.EnableKafka;

@EnableKafka
@SpringBootApplication
public class AgenticFairnessSystemApplication {

    public static void main(String[] args) {
        SpringApplication.run(AgenticFairnessSystemApplication.class, args);
    }
}

package com.airtribe.taskmaster.ai;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Swap this bean to plug in a different summary implementation.
@Configuration
public class AiConfig {

    @Bean
    TaskSummaryService taskSummaryService() {
        return new RuleBasedTaskSummaryService();
    }
}

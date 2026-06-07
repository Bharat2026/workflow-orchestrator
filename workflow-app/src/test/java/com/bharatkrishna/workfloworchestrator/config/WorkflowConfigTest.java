package com.bharatkrishna.workfloworchestrator.config;

import com.bharatkrishna.workfloworchestrator.properties.WorkflowProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = {WorkflowProperties.class})
@EnableConfigurationProperties(WorkflowProperties.class)
@TestPropertySource(properties = {
    "workflow.worker.poll-interval=200ms",
    "workflow.worker.lock-duration=10m",
    "workflow.worker.execution-timeout=12h",
    "workflow.worker.threads=5",
    "spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa",
    "spring.datasource.password="
})
public class WorkflowConfigTest {

    @Autowired
    private WorkflowProperties workflowProperties;

    @Test
    public void shouldLoadProperties() {
        assertThat(workflowProperties).isNotNull();
        assertThat(workflowProperties.getPollInterval()).isEqualTo(Duration.ofMillis(200));
        assertThat(workflowProperties.getLockDuration()).isEqualTo(Duration.ofMinutes(10));
        assertThat(workflowProperties.getExecutionTimeout()).isEqualTo(Duration.ofHours(12));
        assertThat(workflowProperties.getThreads()).isEqualTo(5);
    }
}

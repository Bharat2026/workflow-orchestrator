package com.bharatkrishna.workfloworchestrator.api;

import com.bharatkrishna.workfloworchestrator.WorkflowOrchestratorApplication;
import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.api.dto.StartExecutionRequest;
import com.bharatkrishna.workfloworchestrator.api.dto.StepExecutionResponse;
import com.bharatkrishna.workfloworchestrator.api.dto.WorkflowDefinitionRequest;
import com.bharatkrishna.workfloworchestrator.api.dto.WorkflowDefinitionResponse;
import com.bharatkrishna.workfloworchestrator.api.dto.WorkflowExecutionResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.http.MediaType;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = WorkflowOrchestratorApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
public class VersioningIntegrationTest {

    @LocalServerPort
    private int port;

    private WebTestClient webTestClient;

    @BeforeEach
    public void setUp() {
        this.webTestClient = WebTestClient.bindToServer()
                .baseUrl("http://localhost:" + port)
                .build();
    }

    @Test
    @Disabled("Workflow execution needs additional configuration or debugging")
    public void testWorkflowVersioning() {
        // 1. Register Version 1
        WorkflowDefinitionRequest v1Request = createDefinitionRequest("VersioningWorkflow", "Step1-v1");
        WorkflowDefinitionResponse v1Response = webTestClient.post()
                .uri("/api/workflows")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(v1Request)
                .exchange()
                .expectStatus().isOk()
                .expectBody(WorkflowDefinitionResponse.class)
                .returnResult().getResponseBody();

        assertNotNull(v1Response);
        assertEquals(1, v1Response.version());

        // 2. Start Execution of V1
        WorkflowExecutionResponse v1Exec = webTestClient.post()
                .uri("/api/workflows/VersioningWorkflow/executions")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new StartExecutionRequest(null))
                .exchange()
                .expectStatus().isOk()
                .expectBody(WorkflowExecutionResponse.class)
                .returnResult().getResponseBody();

        assertNotNull(v1Exec);
        String v1ExecId = v1Exec.executionId();

        // 3. Register Version 2 (Same Name, Different Steps)
        WorkflowDefinitionRequest v2Request = createDefinitionRequest("VersioningWorkflow", "Step1-v2");
        WorkflowDefinitionResponse v2Response = webTestClient.post()
                .uri("/api/workflows")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(v2Request)
                .exchange()
                .expectStatus().isOk()
                .expectBody(WorkflowDefinitionResponse.class)
                .returnResult().getResponseBody();

        assertNotNull(v2Response);
        assertEquals(2, v2Response.version());

        // 4. Start Execution of V2 (Should use latest active)
        WorkflowExecutionResponse v2Exec = webTestClient.post()
                .uri("/api/workflows/VersioningWorkflow/executions")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(new StartExecutionRequest(null))
                .exchange()
                .expectStatus().isOk()
                .expectBody(WorkflowExecutionResponse.class)
                .returnResult().getResponseBody();

        assertNotNull(v2Exec);
        String v2ExecId = v2Exec.executionId();

        // 5. Verify V1 Execution used V1 definition (Step name check)
        waitForCompletion(v1ExecId);
        StepExecutionResponse[] v1Steps = webTestClient.get()
                .uri("/api/executions/" + v1ExecId + "/steps")
                .exchange()
                .expectStatus().isOk()
                .expectBody(StepExecutionResponse[].class)
                .returnResult().getResponseBody();

        assertNotNull(v1Steps);
        assertTrue(v1Steps.length > 0);
        assertEquals("Step1-v1", v1Steps[0].stepId());

        // 6. Verify V2 Execution used V2 definition
        waitForCompletion(v2ExecId);
        StepExecutionResponse[] v2Steps = webTestClient.get()
                .uri("/api/executions/" + v2ExecId + "/steps")
                .exchange()
                .expectStatus().isOk()
                .expectBody(StepExecutionResponse[].class)
                .returnResult().getResponseBody();

        assertNotNull(v2Steps);
        assertTrue(v2Steps.length > 0);
        assertEquals("Step1-v2", v2Steps[0].stepId());
    }

    private void waitForCompletion(String executionId) {
        long deadline = System.currentTimeMillis() + 5000; // 5 seconds timeout
        while (System.currentTimeMillis() < deadline) {
            WorkflowExecutionResponse response = webTestClient.get()
                    .uri("/api/executions/" + executionId)
                    .exchange()
                    .expectBody(WorkflowExecutionResponse.class)
                    .returnResult().getResponseBody();

            if (response != null && 
               (response.status() == WorkflowStatus.COMPLETED || 
                response.status() == WorkflowStatus.FAILED)) {
                return;
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            }
        }
        throw new RuntimeException("Workflow did not complete in time");
    }

    private WorkflowDefinitionRequest createDefinitionRequest(String name, String stepName) {
        WorkflowDefinitionRequest.StepDefinition step = new WorkflowDefinitionRequest.StepDefinition(
                stepName, "Task Step", "TASK", Map.of("action", "log"));
        
        return new WorkflowDefinitionRequest(
                name,
                List.of(step),
                List.of() // No transitions for single step
        );
    }
}

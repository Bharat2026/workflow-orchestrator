package com.bharatkrishna.workfloworchestrator.infrastructure.persistence;

import com.bharatkrishna.workfloworchestrator.core.model.enums.WorkflowStatus;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;
import com.bharatkrishna.workfloworchestrator.core.exception.OptimisticLockingFailureException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class ConcurrencyIntegrationTest {

    private JdbcExecutionRepository repository;
    private String dbPath = "./test_workflow_db_concurrency";
    private String connectionUrl = "jdbc:h2:" + dbPath + ";DB_CLOSE_DELAY=-1";

    @BeforeEach
    void setUp() {
        repository = new JdbcExecutionRepository(connectionUrl, "sa", "");
    }

    @AfterEach
    void tearDown() throws SQLException {
        try (Connection conn = DriverManager.getConnection(connectionUrl, "sa", "")) {
            conn.createStatement().execute("DROP ALL OBJECTS");
        }
        // cleanup file
        new File(dbPath + ".mv.db").delete();
    }

    @Test
    public void testConcurrentUpdates_WorkerVsApi() throws InterruptedException {
        // 1. Setup a fresh execution
        String workflowId = "ConcurrencyTestWorkflow";
        int version = 1;
        String startStepId = "step-1";
        
        WorkflowExecution execution = new WorkflowExecution(workflowId, version, startStepId);
        execution.setStatus(WorkflowStatus.RUNNING);
        repository.saveWorkflowExecution(execution);
        
        String executionId = execution.getExecutionId();

        // 2. Prepare concurrent tasks
        int numberOfThreads = 2;
        ExecutorService executor = Executors.newFixedThreadPool(numberOfThreads);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(numberOfThreads);
        
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        // Task 1: Simulate Worker completing a step
        Runnable workerTask = () -> {
            try {
                startLatch.await(); // Wait for signal
                
                // Read current state
                WorkflowExecution current = repository.findWorkflowExecution(executionId).get();
                
                // Simulate processing time
                Thread.sleep(50);
                
                // Update state (move to next step)
                current.setCurrentStepId("step-2");
                repository.saveWorkflowExecution(current);
                
                successCount.incrementAndGet();
            } catch (OptimisticLockingFailureException e) {
                failureCount.incrementAndGet();
                System.out.println("Worker failed due to optimistic locking");
            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                doneLatch.countDown();
            }
        };

        // Task 2: Simulate API pausing the workflow
        Runnable apiTask = () -> {
            try {
                startLatch.await(); // Wait for signal
                
                // Read current state
                WorkflowExecution current = repository.findWorkflowExecution(executionId).get();
                
                // Simulate processing time
                Thread.sleep(50);
                
                // Update status to PAUSED
                current.setStatus(WorkflowStatus.PAUSED);
                repository.saveWorkflowExecution(current);
                
                successCount.incrementAndGet();
            } catch (OptimisticLockingFailureException e) {
                failureCount.incrementAndGet();
                System.out.println("API failed due to optimistic locking");
            } catch (Exception e) {
                e.printStackTrace();
            } finally {
                doneLatch.countDown();
            }
        };

        // 3. Execute tasks
        executor.submit(workerTask);
        executor.submit(apiTask);
        
        startLatch.countDown(); // Start both threads
        doneLatch.await(5, TimeUnit.SECONDS); // Wait for completion
        
        executor.shutdown();

        // 4. Assertions
        System.out.println("Successes: " + successCount.get());
        System.out.println("Failures: " + failureCount.get());

        // One must succeed, one must fail (due to version mismatch)
        assertEquals(1, successCount.get(), "Exactly one update should succeed");
        assertEquals(1, failureCount.get(), "Exactly one update should fail with OptimisticLockingFailureException");

        // Verify final state
        WorkflowExecution finalState = repository.findWorkflowExecution(executionId).get();
        System.out.println("Final Status: " + finalState.getStatus());
        System.out.println("Final Step: " + finalState.getCurrentStepId());
        System.out.println("Final Version: " + finalState.getEntityVersion());
        
        // Ensure version was incremented exactly once from initial (0 -> 1)
        // Initial save set version to 0. First update sets it to 1.
        // Wait, saveWorkflowExecution sets version to 0 on insert? No, default is 0.
        // If verify saveWorkflowExecution behavior:
        // execution = new WorkflowExecution(...) -> entityVersion = 0
        // save(execution) -> entityVersion remains 0 (insert)
        // update -> entityVersion becomes 1
        
        // Let's verify initial version
        // Actually, let's just check it's 1 (one update applied)
        assertEquals(1, finalState.getEntityVersion());
    }
}

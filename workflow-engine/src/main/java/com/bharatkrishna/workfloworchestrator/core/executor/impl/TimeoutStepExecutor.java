package com.bharatkrishna.workfloworchestrator.core.executor.impl;

import com.bharatkrishna.workfloworchestrator.core.context.StepContext;
import com.bharatkrishna.workfloworchestrator.core.context.StepResult;
import com.bharatkrishna.workfloworchestrator.core.executor.exception.StepExecutionException;
import com.bharatkrishna.workfloworchestrator.core.executor.StepExecutor;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public class TimeoutStepExecutor implements StepExecutor {

    private static final Logger log = LoggerFactory.getLogger(TimeoutStepExecutor.class);
    private final StepExecutor delegate;

    public TimeoutStepExecutor(StepExecutor delegate) {
        this.delegate = delegate;
    }

    @Override
    public StepResult execute(WorkflowStep step, StepContext context, Object executionContext) {
        if (step.getTimeoutSeconds() != null && step.getTimeoutSeconds() > 0) {
            MDC.put("workflowId", context.getWorkflowId());
            MDC.put("stepId", context.getStepId());
            Map<String, String> mdcContext = MDC.getCopyOfContextMap();
            try {
                return CompletableFuture.supplyAsync(() -> {
                    if (mdcContext != null) {
                        MDC.setContextMap(mdcContext);
                    }
                    try {
                        return delegate.execute(step, context, executionContext);
                    } finally {
                        MDC.clear();
                    }
                }).get(step.getTimeoutSeconds(), TimeUnit.SECONDS);
            } catch (TimeoutException ex) {
                log.error("Step execution timed out for step: {}", step.getStepId());
                throw new StepExecutionException("Step execution timed out", ex);
            } catch (ExecutionException ex) {
                if (ex.getCause() instanceof RuntimeException) {
                    throw (RuntimeException) ex.getCause();
                }
                throw new StepExecutionException("Step execution failed", ex.getCause());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new StepExecutionException("Step execution interrupted", ex);
            } finally {
                MDC.clear();
            }
        } else {
            return delegate.execute(step, context, executionContext);
        }
    }
}

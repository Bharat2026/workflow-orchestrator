package com.bharatkrishna.workfloworchestrator.core.executor.impl;

import com.bharatkrishna.workfloworchestrator.core.executor.StepExecutor;
import com.bharatkrishna.workfloworchestrator.core.executor.exception.StepExecutionException;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.context.StepContext;
import com.bharatkrishna.workfloworchestrator.core.context.StepResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import java.util.Collections;

public class SimpleStepExecutor implements StepExecutor {

    private static final Logger log = LoggerFactory.getLogger(SimpleStepExecutor.class);

    @Override
    public StepResult execute(WorkflowStep step, StepContext context, Object executionContext) {
        MDC.put("workflowId", context.getWorkflowId());
        MDC.put("stepId", context.getStepId());
        try {
            return doExecute(step, context, executionContext);
        } catch (Throwable ex) {
            log.error("Step execution failed", ex);
            throw new StepExecutionException(
                    "Step execution failed for step: " + step.getStepId(),
                    ex
            );
        } finally {
            MDC.clear();
        }
    }

    protected StepResult doExecute(WorkflowStep step, StepContext context, Object executionContext) {
        log.info("Executing step: {}", step.getStepId());
        return StepResult.success(Collections.emptyMap());
    }
}

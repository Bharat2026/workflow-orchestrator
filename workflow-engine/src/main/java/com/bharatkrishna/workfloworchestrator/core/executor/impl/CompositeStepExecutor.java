package com.bharatkrishna.workfloworchestrator.core.executor.impl;

import com.bharatkrishna.workfloworchestrator.core.context.StepContext;
import com.bharatkrishna.workfloworchestrator.core.context.StepResult;
import com.bharatkrishna.workfloworchestrator.core.executor.StepExecutor;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class CompositeStepExecutor implements StepExecutor {

    private final Map<String, StepExecutor> executors = new ConcurrentHashMap<>();
    private final StepExecutor defaultExecutor;

    public CompositeStepExecutor(StepExecutor defaultExecutor) {
        this.defaultExecutor = defaultExecutor;
    }

    public void registerExecutor(String stepType, StepExecutor executor) {
        executors.put(stepType, executor);
    }

    @Override
    public StepResult execute(WorkflowStep step, StepContext context, Object executionContext) {
        StepExecutor executor = executors.getOrDefault(step.getType(), defaultExecutor);
        return executor.execute(step, context, executionContext);
    }
}

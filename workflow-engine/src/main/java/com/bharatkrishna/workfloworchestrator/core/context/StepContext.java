package com.bharatkrishna.workfloworchestrator.core.context;

import java.util.Map;

public interface StepContext {
    String getWorkflowId();
    String getStepId();
    Map<String, Object> getInput();
    int getAttemptCount();
}

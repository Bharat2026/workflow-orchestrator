package com.bharatkrishna.workfloworchestrator.core.context;

import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;
import java.util.Map;

public interface ExecutionContext {
    String getWorkflowId();
    String getCurrentStepId();
    ExecutionStatus getStepStatus(String stepId);
    Map<String, Object> getStepOutput(String stepId);
}

package com.bharatkrishna.workfloworchestrator.core.context;

import com.bharatkrishna.workfloworchestrator.core.model.enums.ExecutionStatus;
import java.time.Instant;
import java.util.Map;

public class StepResult {
    private final ExecutionStatus status;
    private final Map<String, Object> output;
    private final String errorMessage;
    private final Instant startTime;
    private final Instant endTime;

    public StepResult(ExecutionStatus status, Map<String, Object> output, String errorMessage, Instant startTime, Instant endTime) {
        this.status = status;
        this.output = output;
        this.errorMessage = errorMessage;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public ExecutionStatus getStatus() { return status; }
    public Map<String, Object> getOutput() { return output; }
    public String getErrorMessage() { return errorMessage; }
    public Instant getStartTime() { return startTime; }
    public Instant getEndTime() { return endTime; }

    public static StepResult success(Map<String, Object> output) {
        return new StepResult(ExecutionStatus.COMPLETED, output, null, Instant.now(), Instant.now());
    }

    public static StepResult failure(String errorMessage) {
        return new StepResult(ExecutionStatus.FAILED, null, errorMessage, Instant.now(), Instant.now());
    }
}

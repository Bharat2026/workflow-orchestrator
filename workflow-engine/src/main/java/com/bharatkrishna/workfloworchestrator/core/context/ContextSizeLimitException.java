package com.bharatkrishna.workfloworchestrator.core.context;

/**
 * Thrown when context size exceeds the maximum allowed
 */
public class ContextSizeLimitException extends RuntimeException {
    private final long maxSizeBytes;

    public ContextSizeLimitException(String message, long maxSizeBytes) {
        super(message);
        this.maxSizeBytes = maxSizeBytes;
    }

    public long getMaxSizeBytes() {
        return maxSizeBytes;
    }
}

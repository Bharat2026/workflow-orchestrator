package com.bharatkrishna.workfloworchestrator.api.controller;

import com.bharatkrishna.workfloworchestrator.api.dto.DeadLetterResponse;
import com.bharatkrishna.workfloworchestrator.runtime.model.DeadLetterEntry;
import com.bharatkrishna.workfloworchestrator.runtime.service.DLQService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/dlq")
@Tag(name = "Dead Letter Queue", description = "Operations for managing failed workflow steps")
public class DLQController {

    private final DLQService dlqService;

    public DLQController(DLQService dlqService) {
        this.dlqService = dlqService;
    }

    @GetMapping
    @Operation(summary = "List all dead letter entries")
    public List<DeadLetterResponse> getAllDeadLetters() {
        return dlqService.findAllDeadLetters().stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a dead letter entry by ID")
    public ResponseEntity<DeadLetterResponse> getDeadLetter(@PathVariable String id) {
        return dlqService.findDeadLetter(id)
                .map(this::toResponse)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/replay")
    @Operation(summary = "Replay a failed step from DLQ")
    public ResponseEntity<Void> replayDeadLetter(@PathVariable String id) {
        try {
            dlqService.replayDeadLetter(id);
            return ResponseEntity.ok().build();
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a dead letter entry")
    public ResponseEntity<Void> deleteDeadLetter(@PathVariable String id) {
        dlqService.deleteDeadLetter(id);
        return ResponseEntity.noContent().build();
    }

    private DeadLetterResponse toResponse(DeadLetterEntry entry) {
        DeadLetterResponse response = new DeadLetterResponse();
        response.setId(entry.getId());
        response.setExecutionId(entry.getExecutionId());
        response.setStepId(entry.getStepId());
        response.setErrorMessage(entry.getErrorMessage());
        response.setStackTrace(entry.getStackTrace());
        response.setCreatedAt(entry.getCreatedAt());
        return response;
    }
}

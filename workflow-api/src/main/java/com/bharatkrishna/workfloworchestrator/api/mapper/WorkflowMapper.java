package com.bharatkrishna.workfloworchestrator.api.mapper;

import com.bharatkrishna.workfloworchestrator.api.dto.StepExecutionResponse;
import com.bharatkrishna.workfloworchestrator.api.dto.WorkflowExecutionResponse;
import com.bharatkrishna.workfloworchestrator.runtime.model.StepExecution;
import com.bharatkrishna.workfloworchestrator.runtime.model.WorkflowExecution;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(componentModel = "spring")
public interface WorkflowMapper {

    StepExecutionResponse toStepResponse(StepExecution stepExecution);

    List<StepExecutionResponse> toStepResponseList(List<StepExecution> stepExecutions);

    @Mapping(target = "steps", source = "stepExecutions")
    WorkflowExecutionResponse toExecutionResponse(WorkflowExecution execution, List<StepExecution> stepExecutions);
}

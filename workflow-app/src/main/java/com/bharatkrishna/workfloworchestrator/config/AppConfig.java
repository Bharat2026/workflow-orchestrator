package com.bharatkrishna.workfloworchestrator.config;

import com.bharatkrishna.workfloworchestrator.api.mapper.WorkflowMapper;
import com.bharatkrishna.workfloworchestrator.api.service.WorkflowEngineAdapter;
import com.bharatkrishna.workfloworchestrator.core.engine.registry.WorkflowRegistry;
import com.bharatkrishna.workfloworchestrator.core.engine.retry.RetryPolicy;
import com.bharatkrishna.workfloworchestrator.core.engine.retry.impl.ExponentialBackoffRetryPolicy;
import com.bharatkrishna.workfloworchestrator.core.engine.retry.impl.FixedIntervalRetryPolicy;
import com.bharatkrishna.workfloworchestrator.core.engine.transition.impl.SimpleTransitionResolver;
import com.bharatkrishna.workfloworchestrator.core.engine.validation.WorkflowValidator;
import com.bharatkrishna.workfloworchestrator.core.executor.StepExecutor;
import com.bharatkrishna.workfloworchestrator.core.executor.impl.CompositeStepExecutor;
import com.bharatkrishna.workfloworchestrator.core.executor.impl.SimpleStepExecutor;
import com.bharatkrishna.workfloworchestrator.core.executor.impl.TimeoutStepExecutor;
import com.bharatkrishna.workfloworchestrator.core.model.StepTransition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowDefinition;
import com.bharatkrishna.workfloworchestrator.core.model.WorkflowStep;
import com.bharatkrishna.workfloworchestrator.core.repository.WorkflowDefinitionRepository;
import com.bharatkrishna.workfloworchestrator.infrastructure.persistence.JdbcExecutionRepository;
import com.bharatkrishna.workfloworchestrator.infrastructure.persistence.JdbcWorkflowDefinitionRepository;
import com.bharatkrishna.workfloworchestrator.infrastructure.persistence.JdbcExecutionContextRepository;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionRepository;
import com.bharatkrishna.workfloworchestrator.runtime.repository.ExecutionContextRepository;
import com.bharatkrishna.workfloworchestrator.runtime.service.DurableWorkflowEngine;
import com.bharatkrishna.workfloworchestrator.runtime.service.DLQService;
import com.bharatkrishna.workfloworchestrator.runtime.service.RecoveryManager;
import com.bharatkrishna.workfloworchestrator.runtime.service.ExecutionEventListener;
import com.bharatkrishna.workfloworchestrator.runtime.worker.WorkflowPoller;
import com.bharatkrishna.workfloworchestrator.properties.WorkflowProperties;
import com.bharatkrishna.workfloworchestrator.runtime.service.AuditExecutionListener;
import com.bharatkrishna.workfloworchestrator.runtime.service.LoggingExecutionListener;
import com.bharatkrishna.workfloworchestrator.runtime.service.MetricsExecutionListener;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.List;

@Configuration
public class AppConfig {

    @Bean(initMethod = "start", destroyMethod = "stop")
    public WorkflowPoller workflowPoller(ExecutionRepository executionRepository,
                                         WorkflowDefinitionRepository definitionRepository,
                                         DurableWorkflowEngine workflowEngine,
                                         WorkflowProperties properties) {
        return new WorkflowPoller(executionRepository, definitionRepository, workflowEngine,
                properties.getPollInterval(),
                properties.getLockDuration(),
                properties.getExecutionTimeout(),
                properties.getThreads());
    }

    @Bean
    public DLQService dlqService(ExecutionRepository repository) {
        return new DLQService(repository);
    }

    @Bean
    public ExecutionRepository executionRepository(
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password}") String password) {
        return new JdbcExecutionRepository(url, username, password);
    }

    @Bean
    public WorkflowDefinitionRepository workflowDefinitionRepository(
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password}") String password) {
        return new JdbcWorkflowDefinitionRepository(url, username, password);
    }

    @Bean
    public ExecutionContextRepository executionContextRepository(
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password}") String password) {
        return new JdbcExecutionContextRepository(url, username, password);
    }

    @Bean
    public WorkflowRegistry workflowRegistry(WorkflowDefinitionRepository repository) {
        return new WorkflowRegistry(repository);
    }

    @Bean
    public StepExecutor stepExecutor() {
        StepExecutor simple = new SimpleStepExecutor();
        CompositeStepExecutor composite = new CompositeStepExecutor(simple);
        // Can register more executors here if we had them
        // composite.registerExecutor("HTTP", new HttpStepExecutor());
        
        return new TimeoutStepExecutor(composite);
    }

    @Bean
    public DurableWorkflowEngine workflowEngine(ExecutionRepository repository,
                                                ExecutionContextRepository contextRepository,
                                                WorkflowRegistry registry, 
                                                MeterRegistry meterRegistry,
                                                WorkflowProperties properties,
                                                StepExecutor stepExecutor) {
        
        // Listeners
        List<ExecutionEventListener> listeners = new java.util.ArrayList<>();
        listeners.add(new LoggingExecutionListener());
        listeners.add(new MetricsExecutionListener(meterRegistry));
        listeners.add(new AuditExecutionListener(repository));

        DurableWorkflowEngine engine = new DurableWorkflowEngine(
                repository,
                contextRepository,
                stepExecutor,
                new SimpleTransitionResolver(),
                listeners
        );
        return engine;
    }
    
    @Bean
    public RecoveryManager recoveryManager(DurableWorkflowEngine engine, ExecutionRepository repository, WorkflowRegistry registry) {
        return new RecoveryManager(engine, repository, registry);
    }

    @Bean
    public WorkflowEngineAdapter workflowEngineAdapter(DurableWorkflowEngine engine, WorkflowRegistry registry, ExecutionRepository repository, WorkflowMapper mapper) {
        return new WorkflowEngineAdapter(engine, registry, repository, mapper);
    }
}

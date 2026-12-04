package io.miragon.miravelo.leasing.adapter.outbound.cibseven;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.miragon.miravelo.leasing.adapter.outbound.cibseven.sharding.ShardRouter;
import io.miragon.miravelo.leasing.application.domain.Region;
import io.miragon.miravelo.leasing.application.domain.StepNotOpenException;
import org.cibseven.bpm.engine.ProcessEngine;
import org.cibseven.bpm.engine.RuntimeService;
import org.cibseven.bpm.engine.TaskService;
import org.cibseven.bpm.engine.runtime.ExecutionQuery;
import org.cibseven.bpm.engine.runtime.MessageCorrelationBuilder;
import org.cibseven.bpm.engine.task.Task;
import org.cibseven.bpm.engine.task.TaskQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ShardedLeasingProcessAdapterTest {

    private final ShardRouter shardRouter = mock(ShardRouter.class);
    private final ProcessEngine southEngine = mock(ProcessEngine.class);
    private final RuntimeService runtimeService = mock(RuntimeService.class);
    private final TaskService taskService = mock(TaskService.class);
    private final TaskQuery taskQuery = mock(TaskQuery.class, RETURNS_SELF);
    private final MessageCorrelationBuilder correlation = mock(MessageCorrelationBuilder.class, RETURNS_SELF);
    private final ExecutionQuery executionQuery = mock(ExecutionQuery.class, RETURNS_SELF);
    private final ShardedLeasingProcessAdapter underTest = new ShardedLeasingProcessAdapter(shardRouter);

    @BeforeEach
    void routeSouthToItsEngine() {
        when(shardRouter.engineFor(Region.SOUTH)).thenReturn(southEngine);
        when(southEngine.getRuntimeService()).thenReturn(runtimeService);
        when(southEngine.getTaskService()).thenReturn(taskService);
        when(taskService.createTaskQuery()).thenReturn(taskQuery);
        when(runtimeService.createExecutionQuery()).thenReturn(executionQuery);
        when(runtimeService.createMessageCorrelation("bikeDelivered")).thenReturn(correlation);
    }

    @Test
    void startsTheLeasingOnTheEngineOfTheRegionWithTheApplicationIdAsBusinessKey() {
        underTest.startLeasing("APP-1", Region.SOUTH);

        verify(runtimeService).startProcessInstanceByKey("bikeLeasingProcess", "APP-1");
    }

    @Test
    void completesTheApprovalTaskOnTheEngineOfTheRegion() {
        Task task = mock(Task.class);
        when(task.getId()).thenReturn("task-1");
        when(taskQuery.singleResult()).thenReturn(task);

        underTest.approveApplication("APP-1", Region.SOUTH);

        verify(taskQuery).processInstanceBusinessKey("APP-1");
        verify(taskQuery).taskDefinitionKey("userTask_approveApplication");
        verify(taskService).complete("task-1");
    }

    @Test
    void failsWhenTheEngineOfTheRegionHasNoOpenApprovalTask() {
        when(taskQuery.singleResult()).thenReturn(null);

        assertThatThrownBy(() -> underTest.approveApplication("APP-1", Region.SOUTH))
                .isInstanceOf(StepNotOpenException.class)
                .hasMessageContaining("APP-1");

        verify(taskService, never()).complete(anyString());
    }

    @Test
    void correlatesTheDeliveryOnTheEngineOfTheRegion() {
        when(executionQuery.count()).thenReturn(1L);

        underTest.confirmBikeDelivery("APP-1", Region.SOUTH);

        verify(executionQuery).processInstanceBusinessKey("APP-1");
        verify(executionQuery).messageEventSubscriptionName("bikeDelivered");
        verify(correlation).processInstanceBusinessKey("APP-1");
        verify(correlation).correlate();
    }

    @Test
    void failsWhenTheApplicationIsNotWaitingForTheDelivery() {
        when(executionQuery.count()).thenReturn(0L);

        assertThatThrownBy(() -> underTest.confirmBikeDelivery("APP-1", Region.SOUTH))
                .isInstanceOf(StepNotOpenException.class)
                .hasMessageContaining("APP-1");

        verify(correlation, never()).correlate();
    }
}

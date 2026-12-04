package io.miragon.miravelo.leasing.adapter.inbound.cibseven.history;

import static io.miragon.miravelo.leasing.adapter.inbound.cibseven.history.PublishedProcessEvents.event;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.miragon.miravelo.leasing.adapter.process.BikeLeasingProcessProcessApi;
import io.miragon.miravelo.leasing.adapter.process.BikeLeasingProcessProcessApi.FlowNodes;
import java.util.List;
import org.cibseven.bpm.engine.HistoryService;
import org.cibseven.bpm.engine.ManagementService;
import org.cibseven.bpm.engine.RuntimeService;
import org.cibseven.bpm.engine.TaskService;
import org.cibseven.bpm.engine.runtime.Job;
import org.cibseven.bpm.engine.runtime.ProcessInstance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.stream.binder.test.OutputDestination;
import org.springframework.cloud.stream.binder.test.TestChannelBinderConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "camunda.bpm.job-execution.enabled=false")
@Import(TestChannelBinderConfiguration.class)
class ProcessEventsProcessTest {

    private static final String APPLICATION_ID = "APP-4711";

    @Autowired
    private RuntimeService runtimeService;

    @Autowired
    private TaskService taskService;

    @Autowired
    private ManagementService managementService;

    @Autowired
    private HistoryService historyService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private OutputDestination output;

    @BeforeEach
    void clearDestination() {
        output.clear();
    }

    @Test
    void publishesEveryProcessEventOfALeasingApplication() {
        ProcessInstance leasing = startLeasing();

        approveApplication(leasing);
        executeJobs(leasing);

        assertThat(PublishedProcessEvents.receiveAll(output)).containsExactly(
                event("PROCESS_STARTED", null, APPLICATION_ID),
                event("TASK_COMPLETED", FlowNodes.UserTaskApproveApplication.ELEMENT_ID, APPLICATION_ID),
                event("TASK_COMPLETED", FlowNodes.ServiceTaskOrderBike.ELEMENT_ID, APPLICATION_ID),
                event("PROCESS_ENDED", null, APPLICATION_ID));
    }

    @Test
    void keepsTheEngineHistoryForCockpit() {
        ProcessInstance leasing = startLeasing();

        approveApplication(leasing);
        executeJobs(leasing);

        assertThat(historyService.createHistoricActivityInstanceQuery()
                .processInstanceId(leasing.getId())
                .activityId(FlowNodes.UserTaskApproveApplication.ELEMENT_ID)
                .finished()
                .count()).isEqualTo(1);
    }

    @Test
    void publishesNothingWhenTheTransactionRollsBack() {
        ProcessInstance leasing = startLeasing();
        output.clear();
        TransactionTemplate callerTransaction = new TransactionTemplate(transactionManager);

        assertThatThrownBy(() -> callerTransaction.executeWithoutResult(status -> {
            approveApplication(leasing);
            throw new IllegalStateException("Caller failed after the approval");
        })).hasMessageContaining("Caller failed after the approval");

        assertThat(PublishedProcessEvents.receiveAll(output)).isEmpty();
        assertThat(openApprovalTasks(leasing)).isEqualTo(1);
    }

    private ProcessInstance startLeasing() {
        ProcessInstance leasing = runtimeService.startProcessInstanceByKey(
                BikeLeasingProcessProcessApi.PROCESS_ID.getValue(), APPLICATION_ID);
        executeJobs(leasing);
        return leasing;
    }

    private void approveApplication(ProcessInstance leasing) {
        String taskId = taskService.createTaskQuery()
                .processInstanceId(leasing.getId())
                .taskDefinitionKey(FlowNodes.UserTaskApproveApplication.ELEMENT_ID)
                .singleResult()
                .getId();
        taskService.complete(taskId);
    }

    private void executeJobs(ProcessInstance leasing) {
        List<Job> jobs;
        while (!(jobs = managementService.createJobQuery().processInstanceId(leasing.getId()).executable().list()).isEmpty()) {
            jobs.forEach(job -> managementService.executeJob(job.getId()));
        }
    }

    private long openApprovalTasks(ProcessInstance leasing) {
        return taskService.createTaskQuery()
                .processInstanceId(leasing.getId())
                .taskDefinitionKey(FlowNodes.UserTaskApproveApplication.ELEMENT_ID)
                .count();
    }
}

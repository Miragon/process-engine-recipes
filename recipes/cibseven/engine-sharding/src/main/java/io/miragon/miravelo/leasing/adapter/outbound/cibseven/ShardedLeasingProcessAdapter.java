package io.miragon.miravelo.leasing.adapter.outbound.cibseven;

import io.miragon.miravelo.leasing.adapter.outbound.cibseven.sharding.ShardRouter;
import io.miragon.miravelo.leasing.adapter.process.BikeLeasingProcessProcessApi;
import io.miragon.miravelo.leasing.adapter.process.BikeLeasingProcessProcessApi.FlowNodes;
import io.miragon.miravelo.leasing.adapter.process.Messages;
import io.miragon.miravelo.leasing.application.domain.Region;
import io.miragon.miravelo.leasing.application.domain.StepNotOpenException;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcess;
import org.cibseven.bpm.engine.ProcessEngine;
import org.cibseven.bpm.engine.RuntimeService;
import org.cibseven.bpm.engine.task.Task;
import org.springframework.stereotype.Component;

@Component
public class ShardedLeasingProcessAdapter implements LeasingProcess {

    private final ShardRouter shardRouter;

    public ShardedLeasingProcessAdapter(ShardRouter shardRouter) {
        this.shardRouter = shardRouter;
    }

    @Override
    public void startLeasing(String applicationId, Region region) {
        shardRouter.engineFor(region).getRuntimeService()
                .startProcessInstanceByKey(BikeLeasingProcessProcessApi.PROCESS_ID.getValue(), applicationId);
    }

    @Override
    public void approveApplication(String applicationId, Region region) {
        ProcessEngine engine = shardRouter.engineFor(region);
        Task task = engine.getTaskService().createTaskQuery()
                .processInstanceBusinessKey(applicationId)
                .taskDefinitionKey(FlowNodes.UserTaskApproveApplication.ELEMENT_ID)
                .singleResult();
        if (task == null) {
            throw new StepNotOpenException("approval", applicationId);
        }
        engine.getTaskService().complete(task.getId());
    }

    @Override
    public void confirmBikeDelivery(String applicationId, Region region) {
        RuntimeService runtimeService = shardRouter.engineFor(region).getRuntimeService();
        String message = Messages.BIKE_DELIVERED.getValue();
        boolean waitingForDelivery = runtimeService.createExecutionQuery()
                .processInstanceBusinessKey(applicationId)
                .messageEventSubscriptionName(message)
                .count() > 0;
        if (!waitingForDelivery) {
            throw new StepNotOpenException("the bike delivery", applicationId);
        }
        runtimeService.createMessageCorrelation(message)
                .processInstanceBusinessKey(applicationId)
                .correlate();
    }
}

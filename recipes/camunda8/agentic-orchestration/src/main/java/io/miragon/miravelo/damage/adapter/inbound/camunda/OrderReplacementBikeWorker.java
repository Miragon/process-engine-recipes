package io.miragon.miravelo.damage.adapter.inbound.camunda;

import io.camunda.client.annotation.JobWorker;
import io.camunda.client.annotation.Variable;
import io.miragon.miravelo.damage.adapter.process.ProcessVariables;
import io.miragon.miravelo.damage.adapter.process.ServiceTasks;
import io.miragon.miravelo.damage.application.service.ReplacementBikeService;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class OrderReplacementBikeWorker {

    private final ReplacementBikeService replacementBikeService;

    public OrderReplacementBikeWorker(ReplacementBikeService replacementBikeService) {
        this.replacementBikeService = replacementBikeService;
    }

    @JobWorker(type = ServiceTasks.ORDER_REPLACEMENT_BIKE)
    public Map<String, Object> orderReplacementBike(@Variable String contractId) {
        return Map.of(ProcessVariables.REPLACEMENT_ORDER_ID, replacementBikeService.orderReplacementBike(contractId));
    }
}

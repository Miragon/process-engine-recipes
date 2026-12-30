package io.miragon.miravelo.leasing.worker;

import io.camunda.client.annotation.JobWorker;
import io.camunda.client.annotation.VariablesAsType;
import io.camunda.connector.generator.java.annotation.ElementTemplate;
import io.camunda.connector.generator.java.annotation.FeelMode;
import io.camunda.connector.generator.java.annotation.TemplateProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Sends the leasing contract to the customer once the credit check approved the application.
 *
 * <p>The worker returns the contract id. A job worker merges what it returns into the process, which the model
 * cannot see; the task therefore maps {@code contractId} in an output mapping, so the lint knows it is written.
 */
@Component
@ElementTemplate(
        id = "io.miragon.miravelo.SendContract",
        name = "Send contract",
        version = 1,
        engineVersion = "^8.10",
        description = "Sends the leasing contract to the customer",
        inputDataClass = SendContractWorker.ContractRequest.class)
public class SendContractWorker {

    public static final String JOB_TYPE = "miravelo.sendContract";

    private static final Logger LOG = LoggerFactory.getLogger(SendContractWorker.class);

    public record ContractRequest(
            @TemplateProperty(label = "Application id", feel = FeelMode.required) String applicationId,
            @TemplateProperty(label = "Customer id", feel = FeelMode.required) String customerId,
            @TemplateProperty(label = "Bike id", feel = FeelMode.required) String bikeId,
            @TemplateProperty(label = "Monthly rate", feel = FeelMode.required) Double monthlyRate) {}

    /** What the worker writes back into the process. */
    public record Contract(String contractId) {}

    @JobWorker(type = JOB_TYPE)
    public Contract handle(@VariablesAsType final ContractRequest request) {
        final Contract contract = new Contract("LC-" + request.applicationId());
        LOG.info(
                "Sending contract {} to customer {}: bike {} at {} per month",
                contract.contractId(),
                request.customerId(),
                request.bikeId(),
                request.monthlyRate());
        return contract;
    }
}

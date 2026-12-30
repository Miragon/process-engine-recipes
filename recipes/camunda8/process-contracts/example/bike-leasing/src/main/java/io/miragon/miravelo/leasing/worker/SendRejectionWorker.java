package io.miragon.miravelo.leasing.worker;

import io.camunda.client.annotation.JobWorker;
import io.camunda.client.annotation.VariablesAsType;
import io.camunda.connector.generator.java.annotation.ElementTemplate;
import io.camunda.connector.generator.java.annotation.FeelMode;
import io.camunda.connector.generator.java.annotation.TemplateProperty;
import io.miragon.miravelo.templates.worker.WorkerElement;
import io.miragon.miravelo.templates.worker.WorkerElements;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Tells the customer that the leasing application was rejected.
 *
 * <p>Served by a send task: in BPMN a send task is the step that sends a message to a participant outside the
 * process. {@code @WorkerElements} moves the generated template off the default service task.
 */
@Component
@ElementTemplate(
        id = "io.miragon.miravelo.SendRejection",
        name = "Send rejection",
        version = 1,
        engineVersion = "^8.10",
        description = "Tells the customer that the leasing application was rejected",
        inputDataClass = SendRejectionWorker.Rejection.class)
@WorkerElements(WorkerElement.SEND_TASK)
public class SendRejectionWorker {

    public static final String JOB_TYPE = "miravelo.sendRejection";

    private static final Logger LOG = LoggerFactory.getLogger(SendRejectionWorker.class);

    public record Rejection(
            @TemplateProperty(label = "Application id", feel = FeelMode.required) String applicationId,
            @TemplateProperty(label = "Rejection reason", feel = FeelMode.required) String rejectionReason) {}

    @JobWorker(type = JOB_TYPE)
    public void handle(@VariablesAsType final Rejection rejection) {
        LOG.info("Rejecting application {}: {}", rejection.applicationId(), rejection.rejectionReason());
    }
}

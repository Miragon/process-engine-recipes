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
 * Checks that a leasing application is complete before the credit check.
 *
 * <p>The build generates the element template of this worker from {@code @ElementTemplate}, the record below and
 * the job type of the {@code @JobWorker} method. Applying the template puts the job type and the inputs on the
 * task, and the lint rule element-template-applied keeps the task on them.
 */
@Component
@ElementTemplate(
        id = "io.miragon.miravelo.ValidateApplication",
        name = "Validate application",
        version = 1,
        engineVersion = "^8.10",
        description = "Checks that a leasing application is complete",
        inputDataClass = ValidateApplicationWorker.Application.class)
public class ValidateApplicationWorker {

    /** The job type. A technical name, so the code owns it; applying the template puts it on the task. */
    public static final String JOB_TYPE = "miravelo.validateApplication";

    private static final Logger LOG = LoggerFactory.getLogger(ValidateApplicationWorker.class);

    /** The inputs of the task, and at the same time the properties the modeler shows. */
    public record Application(
            @TemplateProperty(label = "Application id", feel = FeelMode.required) String applicationId,
            @TemplateProperty(label = "Customer id", feel = FeelMode.required) String customerId,
            @TemplateProperty(label = "Bike id", feel = FeelMode.required) String bikeId,
            @TemplateProperty(label = "Monthly rate", feel = FeelMode.required) Double monthlyRate) {}

    @JobWorker(type = JOB_TYPE)
    public void handle(@VariablesAsType final Application application) {
        LOG.info(
                "Validating application {} of customer {} for bike {} at {} per month",
                application.applicationId(),
                application.customerId(),
                application.bikeId(),
                application.monthlyRate());
    }
}

package io.miragon.miravelo.leasing.adapter.inbound.camunda;

import io.camunda.client.annotation.JobWorker;
import io.camunda.client.annotation.Variable;
import io.miragon.miravelo.leasing.adapter.outbound.camunda.ProcessVariables;
import io.miragon.miravelo.leasing.adapter.process.ServiceTasks;
import io.miragon.miravelo.leasing.domain.ApplicationStatus;
import io.miragon.miravelo.leasing.domain.BikeModel;
import io.miragon.miravelo.leasing.domain.UserName;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** "Send rejection": a stub that logs and marks the application as rejected. */
@Component
public class SendRejectionWorker {

    private static final Logger LOG = LoggerFactory.getLogger(SendRejectionWorker.class);

    /** The variables arrive as text and become domain types right away; {@code bikeModel} is a key of the start form. */
    @JobWorker(type = ServiceTasks.SEND_REJECTION)
    public Map<String, Object> sendRejection(
            @Variable(name = ProcessVariables.APPLICANT) final String applicant, @Variable final String bikeModel) {
        final UserName to = new UserName(applicant);
        final BikeModel bike = new BikeModel(bikeModel);
        LOG.info("Sending the rejection of the lease of a {} to {}", bike, to);
        return Map.of(ProcessVariables.APPLICATION_STATUS, ApplicationStatus.REJECTED.name());
    }
}

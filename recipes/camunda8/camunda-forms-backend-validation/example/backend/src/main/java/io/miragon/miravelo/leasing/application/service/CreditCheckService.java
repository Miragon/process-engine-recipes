package io.miragon.miravelo.leasing.application.service;

import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcessPort;
import io.miragon.miravelo.leasing.domain.CreditDecision;
import io.miragon.miravelo.leasing.domain.TaskKey;
import io.miragon.miravelo.leasing.domain.UserName;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** A credit officer decides on an application: the decision completes the task "Check credit rating". */
@Service
public class CreditCheckService {

    private static final Logger LOG = LoggerFactory.getLogger(CreditCheckService.class);

    private final LeasingProcessPort process;

    public CreditCheckService(final LeasingProcessPort process) {
        this.process = process;
    }

    public void decide(final TaskKey taskKey, final UserName creditOfficer, final CreditDecision decision) {
        final String verdict = switch (decision) {
            case CreditDecision.Approved approved -> "approved";
            case CreditDecision.Rejected rejected -> "rejected";
        };
        LOG.info("{} {} the application of task {}", creditOfficer, verdict, taskKey);
        process.completeCreditCheck(taskKey, creditOfficer, decision);
    }
}

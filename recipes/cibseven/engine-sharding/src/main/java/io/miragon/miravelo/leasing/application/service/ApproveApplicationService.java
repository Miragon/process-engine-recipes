package io.miragon.miravelo.leasing.application.service;

import io.miragon.miravelo.leasing.application.domain.ApplicationNotFoundException;
import io.miragon.miravelo.leasing.application.domain.LeasingApplication;
import io.miragon.miravelo.leasing.application.port.inbound.ApproveApplicationUseCase;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingApplicationRepository;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcess;
import org.springframework.stereotype.Service;

@Service
public class ApproveApplicationService implements ApproveApplicationUseCase {

    private final LeasingApplicationRepository repository;
    private final LeasingProcess leasingProcess;

    public ApproveApplicationService(LeasingApplicationRepository repository, LeasingProcess leasingProcess) {
        this.repository = repository;
        this.leasingProcess = leasingProcess;
    }

    @Override
    public void approve(String applicationId) {
        LeasingApplication application = repository.findById(applicationId)
                .orElseThrow(() -> new ApplicationNotFoundException(applicationId));
        leasingProcess.approveApplication(application.id(), application.region());
    }
}

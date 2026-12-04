package io.miragon.miravelo.leasing.application.service;

import io.miragon.miravelo.leasing.application.domain.LeasingApplication;
import io.miragon.miravelo.leasing.application.domain.Region;
import io.miragon.miravelo.leasing.application.port.inbound.SubmitApplicationUseCase;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingApplicationRepository;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcess;
import java.util.UUID;
import org.springframework.stereotype.Service;

@Service
public class SubmitApplicationService implements SubmitApplicationUseCase {

    private final LeasingApplicationRepository repository;
    private final LeasingProcess leasingProcess;

    public SubmitApplicationService(LeasingApplicationRepository repository, LeasingProcess leasingProcess) {
        this.repository = repository;
        this.leasingProcess = leasingProcess;
    }

    @Override
    public String submit(String customerName, Region region) {
        String applicationId = "APP-" + UUID.randomUUID();
        repository.save(new LeasingApplication(applicationId, customerName, region));
        leasingProcess.startLeasing(applicationId, region);
        return applicationId;
    }
}

package io.miragon.miravelo.leasing.application.port.outbound;

import io.miragon.miravelo.leasing.application.domain.LeasingApplication;
import java.util.Optional;

public interface LeasingApplicationRepository {

    void save(LeasingApplication application);

    Optional<LeasingApplication> findById(String applicationId);
}

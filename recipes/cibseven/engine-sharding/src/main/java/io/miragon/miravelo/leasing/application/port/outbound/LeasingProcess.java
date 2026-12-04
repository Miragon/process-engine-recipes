package io.miragon.miravelo.leasing.application.port.outbound;

import io.miragon.miravelo.leasing.application.domain.Region;

public interface LeasingProcess {

    void startLeasing(String applicationId, Region region);

    void approveApplication(String applicationId, Region region);

    void confirmBikeDelivery(String applicationId, Region region);
}

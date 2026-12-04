package io.miragon.miravelo.leasing.application.port.inbound;

import io.miragon.miravelo.leasing.application.domain.Region;

public interface SubmitApplicationUseCase {

    String submit(String customerName, Region region);
}

package io.miragon.miravelo.leasing.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

import io.miragon.miravelo.leasing.application.domain.LeasingApplication;
import io.miragon.miravelo.leasing.application.domain.Region;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingApplicationRepository;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcess;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

class SubmitApplicationServiceTest {

    private final LeasingApplicationRepository repository = mock(LeasingApplicationRepository.class);
    private final LeasingProcess leasingProcess = mock(LeasingProcess.class);
    private final SubmitApplicationService underTest = new SubmitApplicationService(repository, leasingProcess);

    @Test
    void storesTheApplicationBeforeItStartsTheLeasingInTheRegion() {
        String applicationId = underTest.submit("Ada", Region.SOUTH);

        InOrder order = inOrder(repository, leasingProcess);
        order.verify(repository).save(new LeasingApplication(applicationId, "Ada", Region.SOUTH));
        order.verify(leasingProcess).startLeasing(applicationId, Region.SOUTH);
        assertThat(applicationId).startsWith("APP-");
    }
}

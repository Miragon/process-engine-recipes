package io.miragon.miravelo.leasing.application.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.miragon.miravelo.leasing.application.domain.ApplicationNotFoundException;
import io.miragon.miravelo.leasing.application.domain.LeasingApplication;
import io.miragon.miravelo.leasing.application.domain.Region;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingApplicationRepository;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcess;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ConfirmBikeDeliveryServiceTest {

    private final LeasingApplicationRepository repository = mock(LeasingApplicationRepository.class);
    private final LeasingProcess leasingProcess = mock(LeasingProcess.class);
    private final ConfirmBikeDeliveryService underTest = new ConfirmBikeDeliveryService(repository, leasingProcess);

    @Test
    void confirmsTheDeliveryInTheRegionStoredWithTheApplication() {
        when(repository.findById("APP-1")).thenReturn(Optional.of(new LeasingApplication("APP-1", "Ada", Region.NORTH)));

        underTest.confirmDelivery("APP-1");

        verify(leasingProcess).confirmBikeDelivery("APP-1", Region.NORTH);
    }

    @Test
    void failsForAnUnknownApplication() {
        when(repository.findById("APP-1")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> underTest.confirmDelivery("APP-1")).isInstanceOf(ApplicationNotFoundException.class);

        verifyNoInteractions(leasingProcess);
    }
}

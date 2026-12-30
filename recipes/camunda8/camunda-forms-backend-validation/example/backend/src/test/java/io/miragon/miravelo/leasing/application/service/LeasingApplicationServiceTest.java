package io.miragon.miravelo.leasing.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.miragon.miravelo.leasing.application.port.outbound.ApplicationRepository;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcessPort;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcessPort.StartRefusedException;
import io.miragon.miravelo.leasing.application.service.LeasingApplicationService.ApplicationView;
import io.miragon.miravelo.leasing.application.service.LeasingApplicationService.StartCommand;
import io.miragon.miravelo.leasing.domain.ApplicationId;
import io.miragon.miravelo.leasing.domain.ApplicationOutcome;
import io.miragon.miravelo.leasing.domain.ApplicationStatus;
import io.miragon.miravelo.leasing.domain.BikeModel;
import io.miragon.miravelo.leasing.domain.EmployeeId;
import io.miragon.miravelo.leasing.domain.LeaseTerm;
import io.miragon.miravelo.leasing.domain.LeasingApplication;
import io.miragon.miravelo.leasing.domain.MonthlyRate;
import io.miragon.miravelo.leasing.domain.ProcessInstanceKey;
import io.miragon.miravelo.leasing.domain.UserName;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** The application is stored before its process starts, and the business id makes a repeated start safe. */
class LeasingApplicationServiceTest {

    private static final UserName SARAH = new UserName("sarah");
    private static final StartCommand COMMAND = new StartCommand(
            SARAH,
            new BikeModel("Gravel bike"),
            new EmployeeId("E12345"),
            new LeaseTerm(36),
            new MonthlyRate(new BigDecimal("59.50")));
    private static final ProcessInstanceKey KEY = new ProcessInstanceKey(42L);

    private final LeasingProcessPort process = mock(LeasingProcessPort.class);
    private final Applications applications = new Applications();
    private final LeasingApplicationService service = new LeasingApplicationService(
            process, applications, Clock.fixed(Instant.parse("2026-12-21T10:00:00Z"), ZoneOffset.UTC));

    @Test
    void theApplicationKnowsItsInstance() {
        when(process.start(any())).thenReturn(Optional.of(KEY));

        final LeasingApplication application = service.start(COMMAND);

        assertThat(application.processInstanceKey()).isEqualTo(KEY);
        assertThat(applications.byApplicant(SARAH)).containsExactly(application);
    }

    /** The process starts with the application as it was stored, under the id it was stored with. */
    @Test
    void theProcessStartsWithTheStoredApplication() {
        when(process.start(any())).thenReturn(Optional.of(KEY));

        final LeasingApplication application = service.start(COMMAND);

        final ArgumentCaptor<LeasingApplication> started = ArgumentCaptor.forClass(LeasingApplication.class);
        verify(process).start(started.capture());
        assertThat(started.getValue())
                .usingRecursiveComparison()
                .ignoringFields("processInstanceKey")
                .isEqualTo(application);
        assertThat(started.getValue().processInstanceKey()).isNull();
    }

    @Test
    void aRefusedStartRemovesTheApplication() {
        when(process.start(any())).thenThrow(new StartRefusedException("not deployed", null));

        assertThatThrownBy(() -> service.start(COMMAND)).isInstanceOf(StartRefusedException.class);

        assertThat(applications.byApplicant(SARAH)).isEmpty();
    }

    /** The first answer got lost; the engine refuses the repeat because the instance runs, and the list finds it. */
    @Test
    void anUnclearStartIsRepeatedWithTheSameBusinessId() {
        when(process.start(any())).thenThrow(new IllegalStateException("timeout")).thenReturn(Optional.empty());

        final LeasingApplication application = service.start(COMMAND);

        assertThat(application.processInstanceKey()).isNull();
        final ArgumentCaptor<LeasingApplication> started = ArgumentCaptor.forClass(LeasingApplication.class);
        verify(process, times(2)).start(started.capture());
        assertThat(started.getAllValues())
                .extracting(LeasingApplication::applicationId)
                .containsOnly(application.applicationId());
        when(process.instanceOf(application.applicationId())).thenReturn(Optional.of(KEY));
        when(process.outcome(KEY)).thenReturn(ApplicationOutcome.of(ApplicationStatus.IN_CREDIT_CHECK));
        assertThat(service.myApplications(SARAH))
                .singleElement()
                .satisfies(view -> {
                    assertThat(view.outcome().status()).isEqualTo(ApplicationStatus.IN_CREDIT_CHECK);
                    assertThat(view.application().processInstanceKey()).isEqualTo(KEY);
                });
    }

    @Test
    void anApplicationWithoutInstanceStaysSubmitted() {
        when(process.start(any())).thenThrow(new IllegalStateException("timeout"));

        assertThatThrownBy(() -> service.start(COMMAND)).isInstanceOf(IllegalStateException.class);

        assertThat(service.myApplications(SARAH))
                .singleElement()
                .extracting(ApplicationView::outcome)
                .isEqualTo(ApplicationOutcome.of(ApplicationStatus.SUBMITTED));
    }

    private static final class Applications implements ApplicationRepository {

        private final Map<ApplicationId, LeasingApplication> stored = new ConcurrentHashMap<>();

        @Override
        public void save(final LeasingApplication application) {
            stored.put(application.applicationId(), application);
        }

        @Override
        public void remove(final ApplicationId applicationId) {
            stored.remove(applicationId);
        }

        @Override
        public List<LeasingApplication> byApplicant(final UserName applicant) {
            return stored.values().stream()
                    .filter(application -> application.applicant().equals(applicant))
                    .sorted(Comparator.comparing(LeasingApplication::startedAt))
                    .toList();
        }
    }
}

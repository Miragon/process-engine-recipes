package io.miragon.miravelo.leasing.application.service;

import io.miragon.miravelo.leasing.application.port.outbound.ApplicationRepository;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcessPort;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingProcessPort.StartRefusedException;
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
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Starts leasing applications and tells the sales person where each one stands.
 *
 * <p>The application and its process instance live in two systems. The backend stores the application first, under an
 * id it gives it, and starts the process with that id as business id. The engine refuses a second active instance with
 * the same business id, so a start whose answer got lost can be repeated safely, and an application whose start stayed
 * unclear finds its instance later by the business id.
 */
@Service
public class LeasingApplicationService {

    private static final Logger LOG = LoggerFactory.getLogger(LeasingApplicationService.class);

    private final LeasingProcessPort process;
    private final ApplicationRepository applications;
    private final Clock clock;

    public LeasingApplicationService(
            final LeasingProcessPort process, final ApplicationRepository applications, final Clock clock) {
        this.process = process;
        this.applications = applications;
        this.clock = clock;
    }

    /**
     * Stores the application, then starts its process. If the engine refuses, the application is removed again. If the
     * outcome is unclear (no answer, a timeout), the start is repeated once with the same business id; if that fails
     * too, the application stays {@link ApplicationStatus#SUBMITTED} and finds its instance when it is listed.
     */
    public LeasingApplication start(final StartCommand command) {
        final LeasingApplication application = new LeasingApplication(
                ApplicationId.random(),
                null,
                command.applicant(),
                command.bikeModel(),
                command.employeeId(),
                command.leaseTerm(),
                command.monthlyRate(),
                clock.instant());
        applications.save(application);

        final Optional<ProcessInstanceKey> key;
        try {
            key = startOrRepeat(application);
        } catch (final StartRefusedException e) {
            applications.remove(application.applicationId());
            throw e;
        }
        return key.map(found -> attach(application, found)).orElse(application);
    }

    public List<ApplicationView> myApplications(final UserName applicant) {
        return applications.byApplicant(applicant).stream().map(this::view).toList();
    }

    /** A refused start ends here; any other failure may have started the instance, so it is repeated once. */
    private Optional<ProcessInstanceKey> startOrRepeat(final LeasingApplication application) {
        try {
            return process.start(application);
        } catch (final StartRefusedException e) {
            throw e;
        } catch (final RuntimeException unclear) {
            LOG.warn(
                    "Starting application {} ended unclear, starting it again with the same business id",
                    application.applicationId(),
                    unclear);
            return process.start(application);
        }
    }

    private ApplicationView view(final LeasingApplication stored) {
        final LeasingApplication application = stored.processInstanceKey() != null
                ? stored
                : process.instanceOf(stored.applicationId()).map(key -> attach(stored, key)).orElse(stored);
        if (application.processInstanceKey() == null) {
            return new ApplicationView(application, ApplicationOutcome.of(ApplicationStatus.SUBMITTED));
        }
        return new ApplicationView(application, process.outcome(application.processInstanceKey()));
    }

    private LeasingApplication attach(final LeasingApplication application, final ProcessInstanceKey key) {
        final LeasingApplication started = application.withProcessInstance(key);
        applications.save(started);
        return started;
    }

    /** What a sales person applies for, as the start form checked it. */
    public record StartCommand(
            UserName applicant, BikeModel bikeModel, EmployeeId employeeId, LeaseTerm leaseTerm, MonthlyRate monthlyRate) {}

    public record ApplicationView(LeasingApplication application, ApplicationOutcome outcome) {}
}

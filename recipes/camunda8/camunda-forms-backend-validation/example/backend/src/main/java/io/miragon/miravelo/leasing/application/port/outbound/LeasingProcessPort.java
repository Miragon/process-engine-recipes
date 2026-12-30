package io.miragon.miravelo.leasing.application.port.outbound;

import io.miragon.miravelo.leasing.domain.ApplicationId;
import io.miragon.miravelo.leasing.domain.ApplicationOutcome;
import io.miragon.miravelo.leasing.domain.CreditDecision;
import io.miragon.miravelo.leasing.domain.LeasingApplication;
import io.miragon.miravelo.leasing.domain.ProcessInstanceKey;
import io.miragon.miravelo.leasing.domain.TaskKey;
import io.miragon.miravelo.leasing.domain.UserName;
import java.util.Optional;

/** The leasing process on the engine: start it, complete the credit check, read where an instance stands. */
public interface LeasingProcessPort {

    /**
     * Starts an instance for the application, with its id as business id.
     *
     * @return its key, or empty if an instance with this business id is active already: an earlier start of the same
     *     application went through although its answer got lost
     * @throws StartRefusedException if the engine refused the start, so no instance exists
     */
    Optional<ProcessInstanceKey> start(LeasingApplication application);

    /** The key of the instance started for the application; empty while the engine's search lacks it. */
    Optional<ProcessInstanceKey> instanceOf(ApplicationId applicationId);

    /** Completes the task "Check credit rating" for the credit officer with the decision. */
    void completeCreditCheck(TaskKey taskKey, UserName creditOfficer, CreditDecision decision);

    /**
     * Where the instance stands. An instance whose status no job worker decided yet is in the credit check; that is also
     * the answer while the engine's search does not show the instance yet, because it exists once it has a key.
     */
    ApplicationOutcome outcome(ProcessInstanceKey processInstanceKey);

    /** The engine answered and did not start the instance, for example because the process is not deployed. */
    class StartRefusedException extends RuntimeException {
        public StartRefusedException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }
}

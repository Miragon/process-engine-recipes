package io.miragon.miravelo.damage.adapter.process;

import org.cibseven.bpm.engine.ManagementService;
import org.cibseven.bpm.engine.impl.persistence.entity.JobEntity;
import org.cibseven.bpm.engine.runtime.Job;
import org.cibseven.bpm.engine.runtime.ProcessInstance;

import java.util.Comparator;

/**
 * Runs the jobs of one process instance until none is due, as the job executor would. A tool's job runs before the
 * agent's next step, so the agent always sees a finished tool and every test reads the same conversation.
 */
final class ProcessJobs {

    private static final String AGENT_STEP = "agentic-ad-hoc-turn";
    private static final int MAX_JOBS = 50;

    private ProcessJobs() {
    }

    static void runUntilIdle(ManagementService managementService, ProcessInstance processInstance) {
        for (int executed = 0; executed < MAX_JOBS; executed++) {
            var nextJob = managementService.createJobQuery()
                    .processInstanceId(processInstance.getId())
                    .executable()
                    .list().stream()
                    .min(Comparator.comparing(ProcessJobs::isAgentStep));
            if (nextJob.isEmpty()) {
                return;
            }
            managementService.executeJob(nextJob.get().getId());
        }
        throw new IllegalStateException("More than " + MAX_JOBS + " jobs for " + processInstance.getId());
    }

    private static boolean isAgentStep(Job job) {
        return AGENT_STEP.equals(((JobEntity) job).getJobHandlerType());
    }
}

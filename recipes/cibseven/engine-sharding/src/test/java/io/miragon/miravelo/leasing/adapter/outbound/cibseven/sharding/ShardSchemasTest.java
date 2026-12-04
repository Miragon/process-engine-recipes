package io.miragon.miravelo.leasing.adapter.outbound.cibseven.sharding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import io.miragon.miravelo.leasing.adapter.process.Messages;
import io.miragon.miravelo.leasing.application.domain.Region;
import java.util.Map;
import org.cibseven.bpm.engine.MismatchingMessageCorrelationException;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("shard-schemas")
class ShardSchemasTest extends ShardedLeasingScenario {

    @Override
    Map<Region, ShardLocation> shardOfRegion() {
        return Map.of(
                Region.NORTH, new ShardLocation("engines", "north"),
                Region.SOUTH, new ShardLocation("engines", "south"),
                Region.WEST, new ShardLocation("engines", "west"));
    }

    @Test
    void createsNoEngineTablesInThePublicSchema() {
        assertThat(new ShardLocation("engines", "public").engineTables()).isZero();
    }

    @Test
    void rejectsAMessageOnAShardThatDoesNotOwnTheApplication() {
        String applicationId = submitApplication.submit("Customer in the south", Region.SOUTH);
        approveOnceOpen(applicationId);
        await().atMost(JOB_EXECUTOR_TIMEOUT)
                .until(() -> shardOfRegion().get(Region.SOUTH).successfulJobs(applicationId) == SAVE_POINT_JOBS_PER_APPLICATION);

        assertThatThrownBy(() -> shardRouter.engineFor(Region.NORTH).getRuntimeService()
                .createMessageCorrelation(Messages.BIKE_DELIVERED.getValue())
                .processInstanceBusinessKey(applicationId)
                .correlate())
                .isInstanceOf(MismatchingMessageCorrelationException.class);

        confirmBikeDelivery.confirmDelivery(applicationId);
    }
}

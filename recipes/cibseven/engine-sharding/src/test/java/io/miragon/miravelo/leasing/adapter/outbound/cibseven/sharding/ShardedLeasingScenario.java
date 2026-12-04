package io.miragon.miravelo.leasing.adapter.outbound.cibseven.sharding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.miragon.miravelo.leasing.application.domain.Region;
import io.miragon.miravelo.leasing.application.port.inbound.ApproveApplicationUseCase;
import io.miragon.miravelo.leasing.application.port.inbound.ConfirmBikeDeliveryUseCase;
import io.miragon.miravelo.leasing.application.port.inbound.SubmitApplicationUseCase;
import java.time.Duration;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.cibseven.bpm.engine.ProcessEngine;
import org.cibseven.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.cibseven.bpm.engine.impl.jobexecutor.JobExecutor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(properties = {
        "camunda.bpm.job-execution.wait-time-in-millis=200",
        "camunda.bpm.job-execution.max-wait=500"
})
@DirtiesContext
abstract class ShardedLeasingScenario {

    @Autowired
    SubmitApplicationUseCase submitApplication;

    @Autowired
    ApproveApplicationUseCase approveApplication;

    @Autowired
    ConfirmBikeDeliveryUseCase confirmBikeDelivery;

    @Autowired
    ShardRouter shardRouter;

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("miravelo.postgres", SharedPostgres::address);
    }

    abstract Map<Region, ShardLocation> shardOfRegion();

    @Test
    void runsEachApplicationToTheEndOnTheShardOfItsRegionOnly() {
        Map<Region, String> applicationOfRegion = new EnumMap<>(Region.class);
        for (Region region : Region.values()) {
            applicationOfRegion.put(region, submitApplication.submit("Customer " + region, region));
        }

        applicationOfRegion.forEach((region, applicationId) -> {
            ShardLocation shard = shardOfRegion().get(region);
            await().atMost(Duration.ofSeconds(30)).until(() -> shard.successfulJobs(applicationId) == 1);
            approveApplication.approve(applicationId);
            confirmBikeDelivery.confirmDelivery(applicationId);
        });

        applicationOfRegion.forEach((region, applicationId) -> {
            ShardLocation owningShard = shardOfRegion().get(region);
            assertThat(owningShard.finishedInstances(applicationId)).as("finished on %s", owningShard).isEqualTo(1);
            shardOfRegion().values().stream()
                    .filter(shard -> !shard.equals(owningShard))
                    .forEach(otherShard -> assertThat(otherShard.instances(applicationId)).as("absent from %s", otherShard).isZero());
        });
        shardOfRegion().values().forEach(shard -> {
            assertThat(shard.deployments()).as("deployed on %s", shard).isEqualTo(1);
            assertThat(shard.openJobs()).as("open jobs on %s", shard).isZero();
        });
    }

    @Test
    void givesEveryEngineItsOwnActiveJobExecutor() {
        Set<ProcessEngine> engines = Arrays.stream(Region.values()).map(shardRouter::engineFor).collect(Collectors.toSet());

        Set<JobExecutor> jobExecutors = engines.stream()
                .map(engine -> ((ProcessEngineConfigurationImpl) engine.getProcessEngineConfiguration()).getJobExecutor())
                .collect(Collectors.toSet());

        assertThat(jobExecutors).hasSameSizeAs(engines).allMatch(JobExecutor::isActive);
    }

    @Test
    void keepsEngineTablesOutOfTheBusinessDatabase() {
        assertThat(new ShardLocation("miravelo", "public").engineTables()).isZero();
        assertThat(new ShardLocation("miravelo", "public")
                .count("select count(*) from information_schema.tables where table_name = 'leasing_application'"))
                .isEqualTo(1);
    }
}

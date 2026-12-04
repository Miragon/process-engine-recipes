package io.miragon.miravelo.leasing.adapter.outbound.cibseven.sharding;

import static org.assertj.core.api.Assertions.assertThat;

import io.miragon.miravelo.leasing.application.domain.Region;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("engine-db")
class EngineDatabaseTest extends ShardedLeasingScenario {

    private static final ShardLocation ENGINE = new ShardLocation("engine", "public");

    @Override
    Map<Region, ShardLocation> shardOfRegion() {
        return Map.of(Region.NORTH, ENGINE, Region.SOUTH, ENGINE, Region.WEST, ENGINE);
    }

    @Test
    void keepsBusinessTablesOutOfTheEngineDatabase() {
        assertThat(ENGINE.count("select count(*) from information_schema.tables where table_name = 'leasing_application'")).isZero();
    }
}

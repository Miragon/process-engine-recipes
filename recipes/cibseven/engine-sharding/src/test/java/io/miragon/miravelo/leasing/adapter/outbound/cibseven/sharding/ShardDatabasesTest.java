package io.miragon.miravelo.leasing.adapter.outbound.cibseven.sharding;

import io.miragon.miravelo.leasing.application.domain.Region;
import java.util.Map;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("shard-databases")
class ShardDatabasesTest extends ShardedLeasingScenario {

    @Override
    Map<Region, ShardLocation> shardOfRegion() {
        return Map.of(
                Region.NORTH, new ShardLocation("engine_north", "public"),
                Region.SOUTH, new ShardLocation("engine_south", "public"),
                Region.WEST, new ShardLocation("engine_west", "public"));
    }
}

package io.miragon.miravelo.leasing.adapter.outbound.cibseven.sharding;

import io.miragon.miravelo.leasing.application.domain.Region;
import java.util.HashMap;
import java.util.Map;
import org.cibseven.bpm.engine.ProcessEngine;
import org.springframework.stereotype.Component;

@Component
public class ShardRouter {

    private final Map<Region, ProcessEngine> enginesByRegion = new HashMap<>();

    public ShardRouter(ProcessEngine starterEngine, ShardEngines shardEngines, ShardingProperties sharding) {
        Map<String, ProcessEngine> enginesByShard = new HashMap<>(shardEngines.engines());
        enginesByShard.put(starterEngine.getName(), starterEngine);
        for (Region region : Region.values()) {
            String shardName = sharding.regions().get(region);
            ProcessEngine engine = enginesByShard.get(shardName);
            if (engine == null) {
                throw new IllegalStateException("Region " + region + " points to no known shard: " + shardName);
            }
            enginesByRegion.put(region, engine);
        }
    }

    public ProcessEngine engineFor(Region region) {
        return enginesByRegion.get(region);
    }
}

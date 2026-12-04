package io.miragon.miravelo.leasing.adapter.outbound.cibseven.sharding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.miragon.miravelo.leasing.application.domain.Region;
import java.util.Map;
import org.cibseven.bpm.engine.ProcessEngine;
import org.junit.jupiter.api.Test;

class ShardRouterTest {

    private final ProcessEngine north = engine("north");
    private final ProcessEngine south = engine("south");
    private final ShardEngines shardEngines = mock(ShardEngines.class);

    @Test
    void routesEachRegionToTheEngineOfItsShard() {
        when(shardEngines.engines()).thenReturn(Map.of("south", south));

        ShardRouter underTest = new ShardRouter(north, shardEngines, regions(Map.of(
                Region.NORTH, "north", Region.SOUTH, "south", Region.WEST, "south")));

        assertThat(underTest.engineFor(Region.NORTH)).isSameAs(north);
        assertThat(underTest.engineFor(Region.SOUTH)).isSameAs(south);
        assertThat(underTest.engineFor(Region.WEST)).isSameAs(south);
    }

    @Test
    void refusesToStartWhenARegionHasNoShard() {
        when(shardEngines.engines()).thenReturn(Map.of());

        assertThatThrownBy(() -> new ShardRouter(north, shardEngines, regions(Map.of(Region.NORTH, "north", Region.SOUTH, "north"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("WEST");
    }

    @Test
    void refusesToStartWhenARegionPointsToAnUnknownShard() {
        when(shardEngines.engines()).thenReturn(Map.of());

        assertThatThrownBy(() -> new ShardRouter(north, shardEngines, regions(Map.of(
                Region.NORTH, "north", Region.SOUTH, "north", Region.WEST, "east"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("east");
    }

    private static ShardingProperties regions(Map<Region, String> shardOfRegion) {
        return new ShardingProperties(shardOfRegion, Map.of());
    }

    private static ProcessEngine engine(String name) {
        ProcessEngine engine = mock(ProcessEngine.class);
        when(engine.getName()).thenReturn(name);
        return engine;
    }
}

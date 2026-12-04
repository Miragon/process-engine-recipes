package io.miragon.miravelo.leasing.adapter.outbound.cibseven.sharding;

import com.zaxxer.hikari.HikariDataSource;
import io.miragon.miravelo.leasing.application.domain.Region;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("miravelo.sharding")
public record ShardingProperties(Map<Region, String> regions, Map<String, Shard> shards) {

    public record Shard(String url, String username, String password, String schema) {

        public HikariDataSource createDataSource(String shardName) {
            HikariDataSource dataSource = new HikariDataSource();
            dataSource.setPoolName(shardName);
            dataSource.setJdbcUrl(url);
            dataSource.setUsername(username);
            dataSource.setPassword(password);
            return dataSource;
        }

        public String tablePrefix() {
            return schema == null ? "" : schema + ".";
        }
    }
}

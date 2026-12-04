package io.miragon.miravelo.leasing.adapter.outbound.cibseven.sharding;

import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.cibseven.bpm.spring.boot.starter.property.CamundaBpmProperties;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.DataSourceProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.support.JdbcTransactionManager;

@Configuration
@EnableConfigurationProperties(ShardingProperties.class)
class DataSourceConfiguration {

    @Bean
    @Primary
    HikariDataSource dataSource(DataSourceProperties businessDataSource) {
        return businessDataSource.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    @Bean
    @Primary
    JdbcTransactionManager transactionManager(DataSource dataSource) {
        return new JdbcTransactionManager(dataSource);
    }

    @Bean
    HikariDataSource camundaBpmDataSource(ShardingProperties sharding, CamundaBpmProperties camunda) {
        String starterShardName = camunda.getProcessEngineName();
        ShardingProperties.Shard starterShard = sharding.shards().get(starterShardName);
        if (starterShard == null) {
            throw new IllegalStateException("No shard configured for the starter engine " + starterShardName);
        }
        return starterShard.createDataSource(starterShardName);
    }

    @Bean
    JdbcTransactionManager camundaBpmTransactionManager(@Qualifier("camundaBpmDataSource") DataSource dataSource) {
        return new JdbcTransactionManager(dataSource);
    }
}

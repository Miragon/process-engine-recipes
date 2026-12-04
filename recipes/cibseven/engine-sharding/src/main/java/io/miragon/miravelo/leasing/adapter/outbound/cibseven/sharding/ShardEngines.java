package io.miragon.miravelo.leasing.adapter.outbound.cibseven.sharding;

import com.zaxxer.hikari.HikariDataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.cibseven.bpm.engine.ProcessEngine;
import org.cibseven.bpm.engine.impl.cfg.AbstractProcessEnginePlugin;
import org.cibseven.bpm.engine.impl.cfg.CompositeProcessEnginePlugin;
import org.cibseven.bpm.engine.impl.cfg.ProcessEngineConfigurationImpl;
import org.cibseven.bpm.engine.impl.cfg.ProcessEnginePlugin;
import org.cibseven.bpm.engine.impl.jobexecutor.JobExecutor;
import org.cibseven.bpm.engine.spring.ProcessEngineFactoryBean;
import org.cibseven.bpm.engine.spring.SpringProcessEngineConfiguration;
import org.cibseven.bpm.spring.boot.starter.configuration.impl.DefaultJobConfiguration.JobConfiguration;
import org.cibseven.bpm.spring.boot.starter.property.CamundaBpmProperties;
import org.cibseven.bpm.spring.boot.starter.util.CamundaSpringBootUtil;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

@Component
public class ShardEngines implements DisposableBean {

    private final List<ShardEngine> shardEngines = new ArrayList<>();
    private final boolean jobExecutionEnabled;

    public ShardEngines(
            ApplicationContext applicationContext,
            List<ProcessEnginePlugin> starterPlugins,
            ShardingProperties sharding,
            CamundaBpmProperties camunda,
            @Value("${camunda.bpm.job-execution.enabled:true}") boolean jobExecutionEnabled) {
        this.jobExecutionEnabled = jobExecutionEnabled;
        try {
            sharding.shards().forEach((shardName, shard) -> {
                if (!shardName.equals(camunda.getProcessEngineName())) {
                    shardEngines.add(ShardEngine.build(shardName, shard, applicationContext, starterPlugins, camunda));
                }
            });
        } catch (RuntimeException startupFailure) {
            destroy();
            throw startupFailure;
        }
    }

    public Map<String, ProcessEngine> engines() {
        return shardEngines.stream().collect(Collectors.toMap(ShardEngine::name, ShardEngine::engine));
    }

    @EventListener(ApplicationReadyEvent.class)
    public void startJobExecutors() {
        if (!jobExecutionEnabled) {
            return;
        }
        shardEngines.forEach(shardEngine -> shardEngine.jobExecutor().start());
    }

    @Override
    public void destroy() {
        shardEngines.forEach(ShardEngine::close);
    }

    private record ShardEngine(
            String name,
            ProcessEngine engine,
            JobExecutor jobExecutor,
            ThreadPoolTaskExecutor jobThreads,
            HikariDataSource dataSource) {

        static ShardEngine build(
                String shardName,
                ShardingProperties.Shard shard,
                ApplicationContext applicationContext,
                List<ProcessEnginePlugin> starterPlugins,
                CamundaBpmProperties camunda) {
            HikariDataSource dataSource = shard.createDataSource(shardName);
            ThreadPoolTaskExecutor jobThreads = (ThreadPoolTaskExecutor) JobConfiguration.camundaTaskExecutor(camunda);
            jobThreads.setThreadNamePrefix(shardName + "-job-");
            jobThreads.setWaitForTasksToCompleteOnShutdown(true);
            jobThreads.setAwaitTerminationSeconds(30);
            jobThreads.initialize();
            JobExecutor jobExecutor = JobConfiguration.jobExecutor(jobThreads, camunda);

            SpringProcessEngineConfiguration configuration = CamundaSpringBootUtil.springProcessEngineConfiguration();
            configuration.setApplicationContext(applicationContext);
            configuration.getProcessEnginePlugins().add(new CompositeProcessEnginePlugin(starterPlugins));
            configuration.getProcessEnginePlugins().add(new AbstractProcessEnginePlugin() {
                @Override
                public void preInit(ProcessEngineConfigurationImpl shardConfiguration) {
                    shardConfiguration.setProcessEngineName(shardName);
                    shardConfiguration.setDataSource(dataSource);
                    ((SpringProcessEngineConfiguration) shardConfiguration)
                            .setTransactionManager(new JdbcTransactionManager(dataSource));
                    shardConfiguration.setDatabaseSchema(shard.schema());
                    shardConfiguration.setDatabaseTablePrefix(shard.tablePrefix());
                    shardConfiguration.setJobExecutor(jobExecutor);
                    shardConfiguration.setJobExecutorActivate(false);
                }
            });

            ProcessEngineFactoryBean factory = new ProcessEngineFactoryBean();
            factory.setApplicationContext(applicationContext);
            factory.setProcessEngineConfiguration(configuration);
            try {
                return new ShardEngine(shardName, factory.getObject(), jobExecutor, jobThreads, dataSource);
            } catch (Exception e) {
                jobThreads.shutdown();
                dataSource.close();
                throw new IllegalStateException("Engine of shard " + shardName + " did not start", e);
            }
        }

        void close() {
            jobExecutor.shutdown();
            jobThreads.shutdown();
            engine.close();
            dataSource.close();
        }
    }
}

package io.miragon.miravelo.leasing.adapter.outbound.persistence;

import io.miragon.miravelo.leasing.application.domain.LeasingApplication;
import io.miragon.miravelo.leasing.application.domain.Region;
import io.miragon.miravelo.leasing.application.port.outbound.LeasingApplicationRepository;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcLeasingApplicationRepository implements LeasingApplicationRepository {

    private final JdbcClient jdbcClient;

    public JdbcLeasingApplicationRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public void save(LeasingApplication application) {
        jdbcClient.sql("insert into leasing_application (id, customer_name, region) values (?, ?, ?)")
                .params(application.id(), application.customerName(), application.region().name())
                .update();
    }

    @Override
    public Optional<LeasingApplication> findById(String applicationId) {
        return jdbcClient.sql("select id, customer_name, region from leasing_application where id = ?")
                .param(applicationId)
                .query((row, rowNumber) -> new LeasingApplication(
                        row.getString("id"),
                        row.getString("customer_name"),
                        Region.valueOf(row.getString("region"))))
                .optional();
    }
}

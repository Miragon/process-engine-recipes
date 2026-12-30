package io.miragon.miravelo.leasing.adapter.outbound.memory;

import io.miragon.miravelo.leasing.application.port.outbound.ApplicationRepository;
import io.miragon.miravelo.leasing.domain.ApplicationId;
import io.miragon.miravelo.leasing.domain.LeasingApplication;
import io.miragon.miravelo.leasing.domain.UserName;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** Demo only: the applications live as long as the backend runs. */
@Component
class InMemoryApplicationRepository implements ApplicationRepository {

    private final Map<ApplicationId, LeasingApplication> applications = new ConcurrentHashMap<>();

    @Override
    public void save(final LeasingApplication application) {
        applications.put(application.applicationId(), application);
    }

    @Override
    public void remove(final ApplicationId applicationId) {
        applications.remove(applicationId);
    }

    @Override
    public List<LeasingApplication> byApplicant(final UserName applicant) {
        return applications.values().stream()
                .filter(application -> application.applicant().equals(applicant))
                .sorted(Comparator.comparing(LeasingApplication::startedAt).reversed())
                .toList();
    }
}

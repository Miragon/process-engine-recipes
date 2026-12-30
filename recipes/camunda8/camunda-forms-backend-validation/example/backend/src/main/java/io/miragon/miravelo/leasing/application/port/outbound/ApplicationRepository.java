package io.miragon.miravelo.leasing.application.port.outbound;

import io.miragon.miravelo.leasing.domain.ApplicationId;
import io.miragon.miravelo.leasing.domain.LeasingApplication;
import io.miragon.miravelo.leasing.domain.UserName;
import java.util.List;

/** The applications the back office stored, each before its process started. */
public interface ApplicationRepository {

    /** Stores a new application or replaces the one with the same id. */
    void save(LeasingApplication application);

    void remove(ApplicationId applicationId);

    /** The applications of one sales person, the newest first. */
    List<LeasingApplication> byApplicant(UserName applicant);
}

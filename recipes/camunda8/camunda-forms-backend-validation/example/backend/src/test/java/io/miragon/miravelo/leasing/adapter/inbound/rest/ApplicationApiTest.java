package io.miragon.miravelo.leasing.adapter.inbound.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.miragon.miravelo.leasing.config.Role;
import io.miragon.miravelo.leasing.domain.ApplicationOutcome;
import io.miragon.miravelo.leasing.domain.ApplicationStatus;
import io.miragon.miravelo.leasing.domain.BikeModel;
import io.miragon.miravelo.leasing.domain.EmployeeId;
import io.miragon.miravelo.leasing.domain.LeaseTerm;
import io.miragon.miravelo.leasing.domain.LeasingApplication;
import io.miragon.miravelo.leasing.domain.MonthlyRate;
import io.miragon.miravelo.leasing.domain.ProcessInstanceKey;
import io.miragon.miravelo.leasing.domain.RejectionReason;
import io.miragon.miravelo.leasing.domain.UserName;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** The start form: only sales people apply, and only with what the form allows. */
class ApplicationApiTest extends WebTest {

    private static final RequestPostProcessor SARAH = user("sarah").roles(Role.SALES.name());
    private static final RequestPostProcessor CARL = user("carl").roles(Role.CREDIT_OFFICER.name());
    private static final String VALID =
            "{\"bikeModel\": \"Gravel bike\", \"employeeId\": \"E12345\", \"leaseTerm\": \"36\", \"monthlyRate\": 59.5}";

    @Test
    void aSalesPersonStartsAnApplication() throws Exception {
        when(process.start(any(LeasingApplication.class))).thenReturn(Optional.of(new ProcessInstanceKey(42L)));

        mvc.perform(post("/api/applications").with(SARAH).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicationId").isString())
                .andExpect(jsonPath("$.processInstanceKey").value("42"));

        final ArgumentCaptor<LeasingApplication> started = ArgumentCaptor.forClass(LeasingApplication.class);
        verify(process).start(started.capture());
        assertThat(started.getValue())
                .returns(new UserName("sarah"), LeasingApplication::applicant)
                .returns(new BikeModel("Gravel bike"), LeasingApplication::bikeModel)
                .returns(new EmployeeId("E12345"), LeasingApplication::employeeId)
                .returns(new LeaseTerm(36), LeasingApplication::leaseTerm)
                .returns(new MonthlyRate(new BigDecimal("59.5")), LeasingApplication::monthlyRate);
    }

    /** The list shows each application as the form took it, the lease term as its option value, and the outcome. */
    @Test
    void aSalesPersonSeesTheOutcomeOfTheirApplications() throws Exception {
        final RequestPostProcessor sam = user("sam").roles(Role.SALES.name());
        final ProcessInstanceKey key = new ProcessInstanceKey(43L);
        when(process.start(any(LeasingApplication.class))).thenReturn(Optional.of(key));
        when(process.outcome(key))
                .thenReturn(new ApplicationOutcome(
                        ApplicationStatus.REJECTED, Optional.of(new RejectionReason("Not taking part"))));
        mvc.perform(post("/api/applications").with(sam).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/applications").with(sam))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].processInstanceKey").value("43"))
                .andExpect(jsonPath("$[0].bikeModel").value("Gravel bike"))
                .andExpect(jsonPath("$[0].leaseTerm").value("36"))
                .andExpect(jsonPath("$[0].monthlyRate").value(59.5))
                .andExpect(jsonPath("$[0].status").value("REJECTED"))
                .andExpect(jsonPath("$[0].rejectionReason").value("Not taking part"));
    }

    @Test
    void theStartFormRulesHold() throws Exception {
        mvc.perform(post("/api/applications")
                        .with(SARAH)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID.replace("E12345", "12345").replace("\"36\"", "\"60\"").replace("59.5", "900")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[*].code").value(org.hamcrest.Matchers.contains("pattern", "invalidOption", "max")));
        verify(process, never()).start(any());
    }

    @Test
    void onlySalesPeopleApply() throws Exception {
        mvc.perform(get("/api/applications/form").with(CARL)).andExpect(status().isForbidden());
        mvc.perform(post("/api/applications").with(CARL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/applications/form").with(SARAH))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schema.id").value("Form_LeasingApplication"));
    }
}

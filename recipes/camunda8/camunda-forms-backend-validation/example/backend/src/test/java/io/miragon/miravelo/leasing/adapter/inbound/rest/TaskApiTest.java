package io.miragon.miravelo.leasing.adapter.inbound.rest;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.ElementId;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.FormElement;
import io.miragon.miravelo.formsbackendvalidation.runtime.dispatch.ProcessId;
import io.miragon.miravelo.leasing.adapter.process.LeasingApplicationProcessApi;
import io.miragon.miravelo.leasing.adapter.process.LeasingApplicationProcessApi.FlowNodes.UserTaskCheckCreditRating;
import io.miragon.miravelo.leasing.application.port.outbound.TaskInboxPort.OpenTask;
import io.miragon.miravelo.leasing.application.port.outbound.TaskVariables;
import io.miragon.miravelo.leasing.config.Role;
import io.miragon.miravelo.leasing.domain.CreditDecision;
import io.miragon.miravelo.leasing.domain.ProcessInstanceKey;
import io.miragon.miravelo.leasing.domain.RejectionReason;
import io.miragon.miravelo.leasing.domain.TaskKey;
import io.miragon.miravelo.leasing.domain.TaskName;
import io.miragon.miravelo.leasing.domain.UserName;
import io.miragon.miravelo.leasing.forms.CheckCreditRatingForm;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** Who sees which task, and what a submission must keep to complete it. */
class TaskApiTest extends WebTest {

    private static final TaskKey KEY = new TaskKey(2251799813685249L);
    private static final String FORM = "/api/tasks/" + KEY + "/form";
    private static final RequestPostProcessor CARL = user("carl").roles(Role.CREDIT_OFFICER.name());
    private static final RequestPostProcessor SARAH = user("sarah").roles(Role.SALES.name());
    private static final RequestPostProcessor NINA = user("nina").roles();

    @BeforeEach
    void creditCheckIsOpen() {
        final OpenTask task = new OpenTask(
                KEY,
                Optional.of(new TaskName("Check credit rating")),
                new ProcessInstanceKey(7L),
                new FormElement(
                        new ProcessId(LeasingApplicationProcessApi.PROCESS_ID.getValue()),
                        new ElementId(UserTaskCheckCreditRating.ELEMENT_ID)),
                Set.of(Role.CREDIT_OFFICER.candidateGroup()),
                OffsetDateTime.parse("2026-12-01T09:00:00Z"));
        when(inbox.openTasks(Set.of(Role.CREDIT_OFFICER.candidateGroup()))).thenReturn(List.of(task));
        when(inbox.openTask(KEY)).thenReturn(Optional.of(task));
        when(inbox.formId(KEY)).thenReturn(Optional.of(CheckCreditRatingForm.FORM_ID));
        when(inbox.formVariables(KEY))
                .thenReturn(new TaskVariables(Map.of(
                        CheckCreditRatingForm.BIKE_MODEL.value(), "Cargo bike",
                        CheckCreditRatingForm.MONTHLY_RATE.value(), 89.9,
                        "applicant", "sarah")));
    }

    @Test
    void theCreditOfficerSeesTheTaskWithTheValuesOfItsForm() throws Exception {
        mvc.perform(get("/api/tasks").with(CARL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].key").value(KEY.toString()))
                .andExpect(jsonPath("$[0].name").value("Check credit rating"))
                .andExpect(jsonPath("$[0].processInstanceKey").value("7"));
        mvc.perform(get(FORM).with(CARL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.formId").value(CheckCreditRatingForm.FORM_ID.value()))
                .andExpect(jsonPath("$.schema.id").value(CheckCreditRatingForm.FORM_ID.value()))
                .andExpect(jsonPath("$.data.bikeModel").value("Cargo bike"))
                // only the keys of the form, never the rest of the process
                .andExpect(jsonPath("$.data.applicant").doesNotExist());
    }

    @Test
    void otherRolesAndNoRoleSeeNothing() throws Exception {
        mvc.perform(get("/api/tasks").with(SARAH)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/tasks").with(NINA)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(FORM).with(SARAH)).andExpect(status().isNotFound());
        mvc.perform(get(FORM).with(NINA)).andExpect(status().isNotFound());
        mvc.perform(submit(NINA, "{\"creditDecision\": \"approve\"}")).andExpect(status().isNotFound());
        verify(process, never()).completeCreditCheck(any(), any(), any());
    }

    @Test
    void aKeyThatIsNoNumberNamesNoTask() throws Exception {
        mvc.perform(get("/api/tasks/abc/form").with(CARL))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("No open task -1 for your roles"));
    }

    @Test
    void withoutSessionEverythingIs401() throws Exception {
        mvc.perform(get("/api/tasks")).andExpect(status().isUnauthorized());
    }

    @Test
    void aValidDecisionCompletesTheTaskWithoutTheReadOnlyValues() throws Exception {
        mvc.perform(submit(CARL, "{\"creditDecision\": \"approve\", \"bikeModel\": \"Changed\", \"rejectionReason\": \"\"}"))
                .andExpect(status().isNoContent());

        verify(process).completeCreditCheck(KEY, new UserName("carl"), new CreditDecision.Approved());
    }

    @Test
    void aRejectionCarriesItsReason() throws Exception {
        mvc.perform(submit(CARL, "{\"creditDecision\": \"reject\", \"rejectionReason\": \"Too old\"}"))
                .andExpect(status().isNoContent());

        verify(process)
                .completeCreditCheck(
                        KEY, new UserName("carl"), new CreditDecision.Rejected(new RejectionReason("Too old")));
    }

    @Test
    void aRejectionWithoutReasonIsRejected() throws Exception {
        mvc.perform(submit(CARL, "{\"creditDecision\": \"reject\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value(CheckCreditRatingForm.REJECTION_REASON.value()))
                .andExpect(jsonPath("$.violations[0].code").value("required"));
        verify(process, never()).completeCreditCheck(any(), any(), any());
    }

    @Test
    void aValueTheFormDoesNotOfferIsRejected() throws Exception {
        mvc.perform(submit(CARL, "{\"creditDecision\": \"approved\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].code").value("invalidOption"))
                .andExpect(jsonPath("$.violations[0].params.allowed[0]").value("approve"));
    }

    @Test
    void aValueForAHiddenFieldIsRejected() throws Exception {
        mvc.perform(submit(CARL, "{\"creditDecision\": \"approve\", \"rejectionReason\": \"Sneaked in\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value(CheckCreditRatingForm.REJECTION_REASON.value()))
                .andExpect(jsonPath("$.violations[0].code").value("hidden"));
    }

    @Test
    void anUnknownKeyIsRejected() throws Exception {
        mvc.perform(submit(CARL, "{\"creditDecision\": \"approve\", \"discount\": 50}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.violations[0].field").value("discount"))
                .andExpect(jsonPath("$.violations[0].code").value("unknown"));
    }

    @Test
    void aSubmissionWithoutCsrfTokenIsForbidden() throws Exception {
        mvc.perform(post(FORM).with(CARL).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verify(process, never()).completeCreditCheck(eq(KEY), any(), any());
    }

    private static MockHttpServletRequestBuilder submit(final RequestPostProcessor user, final String body) {
        return post(FORM).with(user).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
    }
}

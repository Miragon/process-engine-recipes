package io.miragon.miravelo.damage.adapter.outbound.fake;

import io.miragon.miravelo.damage.domain.Remedy;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class FakeDamageTriageTest {

    private final FakeDamageTriage underTest = new FakeDamageTriage();

    @ParameterizedTest
    @CsvSource({
            "The rear brake is broken., REPAIR",
            "My chain fell off., REPAIR",
            "The FRAME is bent and the brake squeaks., REPLACEMENT_BIKE",
            "Please call me back., SERVICE_TEAM",
            "I am tired of the flight., SERVICE_TEAM",
    })
    void decidesByTheDamagedPart(String damageReport, Remedy expectedStep) {
        var decision = underTest.triage("Repairs are covered.", damageReport);

        assertThat(decision.remedy()).isEqualTo(expectedStep);
        assertThat(decision.reason()).startsWith("Fake triage:");
    }

    @Test
    void missingReportGoesToTheServiceTeam() {
        var decision = underTest.triage("Repairs are covered.", null);

        assertThat(decision.remedy()).isEqualTo(Remedy.SERVICE_TEAM);
    }
}

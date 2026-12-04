package io.miragon.miravelo.damage.adapter.outbound.fake;

import io.miragon.miravelo.damage.domain.NextStep;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class FakeNextStepAdvisorTest {

    private final FakeNextStepAdvisor underTest = new FakeNextStepAdvisor();

    @ParameterizedTest
    @CsvSource({
            "The rear brake is broken., BOOK_REPAIR",
            "My chain fell off., BOOK_REPAIR",
            "The FRAME is bent and the brake squeaks., ORDER_REPLACEMENT_BIKE",
            "Please call me back., ASK_SERVICE_TEAM",
            "I am tired of the flight., ASK_SERVICE_TEAM",
    })
    void decidesByTheDamagedPart(String damageReport, NextStep expectedStep) {
        var decision = underTest.chooseNextStep("Repairs are covered.", damageReport);

        assertThat(decision.nextStep()).isEqualTo(expectedStep);
        assertThat(decision.reason()).startsWith("Fake advisor:");
    }

    @Test
    void missingReportGoesToTheServiceTeam() {
        var decision = underTest.chooseNextStep("Repairs are covered.", null);

        assertThat(decision.nextStep()).isEqualTo(NextStep.ASK_SERVICE_TEAM);
    }
}

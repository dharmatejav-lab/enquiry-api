package com.dharmalabs.enquiry.drafting;

import static org.assertj.core.api.Assertions.assertThat;

import com.dharmalabs.enquiry.domain.Budget;
import com.dharmalabs.enquiry.domain.Enquiry;
import com.dharmalabs.enquiry.domain.LeadBand;
import com.dharmalabs.enquiry.domain.ServiceType;
import com.dharmalabs.enquiry.domain.Timeline;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class DraftReplyComposerTest {

    private final DraftReplyComposer composer = new DraftReplyComposer();

    @ParameterizedTest
    @CsvSource({"HOT,short call", "WARM,great result", "COLD,a little more about what you need"})
    void usesTheTemplateForTheBand(LeadBand band, String phrase) {
        assertThat(composer.compose(enquiry(band, Budget.OVER_75K, Timeline.ASAP, "Asha Bakes")))
                .startsWith("Hi Asha,").contains("an online store").contains(phrase).endsWith("Dharma Labs");
    }

    @Test
    void asksOnlyForWhatIsMissing() {
        assertThat(composer.compose(enquiry(LeadBand.WARM, Budget.NOT_STATED, Timeline.ASAP, "Asha Bakes")))
                .contains("budget range").doesNotContain("ready?").doesNotContain("business called");
        assertThat(composer.compose(enquiry(LeadBand.WARM, Budget.NOT_STATED, Timeline.NOT_STATED, null)))
                .contains("budget range", "ready?", "business called");
        assertThat(composer.compose(enquiry(LeadBand.WARM, Budget.OVER_75K, Timeline.ASAP, "Asha Bakes")))
                .doesNotContain("It would also help to know");
    }

    @ParameterizedTest
    @EnumSource(LeadBand.class)
    void neverStatesAPriceOrDate(LeadBand band) {
        assertThat(composer.compose(enquiry(band, Budget.NOT_STATED, Timeline.NOT_STATED, null)))
                .doesNotContain("₹").doesNotContainPattern("\\d");
    }

    private static Enquiry enquiry(LeadBand band, Budget budget, Timeline timeline, String businessName) {
        Enquiry enquiry = new Enquiry("Asha Rao", "asha@example.com", null, businessName, ServiceType.ONLINE_STORE,
                budget, timeline, "I would like to sell cakes online", null, "hash");
        enquiry.applyScore(50, band, List.of(), List.of());
        return enquiry;
    }
}

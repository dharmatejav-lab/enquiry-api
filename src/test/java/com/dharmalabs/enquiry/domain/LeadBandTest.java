package com.dharmalabs.enquiry.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LeadBandTest {

    @ParameterizedTest
    @CsvSource({"0,COLD", "39,COLD", "40,WARM", "69,WARM", "70,HOT", "100,HOT"})
    void picksTheBandAtEachBoundary(int score, LeadBand band) {
        assertThat(LeadBand.fromScore(score)).isEqualTo(band);
    }
}

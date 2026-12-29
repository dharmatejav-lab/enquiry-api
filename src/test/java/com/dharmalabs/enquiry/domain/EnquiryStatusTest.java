package com.dharmalabs.enquiry.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class EnquiryStatusTest {

    @Test
    void allowsExactlyTheDocumentedMoves() {
        Set<String> moves = new HashSet<>();
        for (EnquiryStatus from : EnquiryStatus.values()) {
            for (EnquiryStatus to : EnquiryStatus.values()) {
                if (from.canMoveTo(to)) {
                    moves.add(from + ">" + to);
                }
            }
        }

        assertThat(moves).containsExactlyInAnyOrder(
                "NEW>TRIAGED", "NEW>SPAM",
                "TRIAGED>DRAFTED", "TRIAGED>CLOSED", "TRIAGED>SPAM",
                "DRAFTED>CLOSED", "DRAFTED>SPAM");
    }
}

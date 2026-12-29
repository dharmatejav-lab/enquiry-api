package com.dharmalabs.enquiry.domain;

import java.util.Set;

/** NEW -> TRIAGED -> DRAFTED -> CLOSED, or SPAM. CLOSED and SPAM are final. */
public enum EnquiryStatus {
    NEW,
    TRIAGED,
    DRAFTED,
    CLOSED,
    SPAM;

    public Set<EnquiryStatus> nextStatuses() {
        return switch (this) {
            case NEW -> Set.of(TRIAGED, SPAM);
            case TRIAGED -> Set.of(DRAFTED, CLOSED, SPAM);
            case DRAFTED -> Set.of(CLOSED, SPAM);
            case CLOSED, SPAM -> Set.of();
        };
    }

    public boolean canMoveTo(EnquiryStatus target) {
        return nextStatuses().contains(target);
    }
}

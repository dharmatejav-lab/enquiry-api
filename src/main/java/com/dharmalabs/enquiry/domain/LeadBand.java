package com.dharmalabs.enquiry.domain;

public enum LeadBand {
    HOT,
    WARM,
    COLD;

    public static LeadBand fromScore(int score) {
        if (score >= 70) {
            return HOT;
        }
        return score >= 40 ? WARM : COLD;
    }
}

package com.dharmalabs.enquiry.domain;

/** One line of the score breakdown: which rule, how many points, and why. */
public record ScoreItem(String rule, int points, String reason) {
}

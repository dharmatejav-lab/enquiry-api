package com.dharmalabs.enquiry.scoring;

import com.dharmalabs.enquiry.domain.LeadBand;
import com.dharmalabs.enquiry.domain.ScoreItem;
import java.util.List;

/** The points in {@code breakdown} always add up to {@code score}. */
public record ScoreResult(int score, LeadBand band, List<ScoreItem> breakdown, List<String> flags) {
}

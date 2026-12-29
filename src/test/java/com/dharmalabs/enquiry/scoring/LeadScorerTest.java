package com.dharmalabs.enquiry.scoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.dharmalabs.enquiry.domain.Budget;
import com.dharmalabs.enquiry.domain.LeadBand;
import com.dharmalabs.enquiry.domain.ScoreItem;
import com.dharmalabs.enquiry.domain.ServiceType;
import com.dharmalabs.enquiry.domain.Timeline;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LeadScorerTest {

    private static final String SHORT_MESSAGE = "I need some help please";

    private final LeadScorer scorer = new LeadScorer();

    @Test
    void bestPossibleEnquiryScores100() {
        ScoreResult result = scorer.score(new ScoreInput(ServiceType.WEBSITE, Budget.OVER_75K,
                Timeline.WITHIN_1_MONTH, true, true, "a".repeat(200)));

        assertThat(result.score()).isEqualTo(100);
        assertThat(result.band()).isEqualTo(LeadBand.HOT);
        assertThat(result.flags()).isEmpty();
    }

    @Test
    void weakestPossibleEnquiryScores10() {
        ScoreResult result = scorer.score(minimal(SHORT_MESSAGE));

        assertThat(result.score()).isEqualTo(10);
        assertThat(result.band()).isEqualTo(LeadBand.COLD);
        assertThat(result.flags()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"WEBSITE,25", "AI_ASSISTANT,25", "AUTOMATION,25", "ONLINE_STORE,25", "OTHER,5"})
    void scoresServiceMatch(ServiceType service, int points) {
        assertThat(pointsFor("service_match", new ScoreInput(service, Budget.NOT_STATED, Timeline.NOT_STATED,
                false, false, SHORT_MESSAGE))).isEqualTo(points);
    }

    @ParameterizedTest
    @CsvSource({"OVER_75K,25", "BETWEEN_25K_AND_75K,20", "UNDER_25K,10", "NOT_STATED,0"})
    void scoresBudget(Budget budget, int points) {
        assertThat(pointsFor("budget", new ScoreInput(ServiceType.OTHER, budget, Timeline.NOT_STATED,
                false, false, SHORT_MESSAGE))).isEqualTo(points);
    }

    @ParameterizedTest
    @CsvSource({"WITHIN_1_MONTH,20", "ASAP,15", "ONE_TO_THREE_MONTHS,15", "LATER,5", "NOT_STATED,0"})
    void scoresTimeline(Timeline timeline, int points) {
        assertThat(pointsFor("timeline", new ScoreInput(ServiceType.OTHER, Budget.NOT_STATED, timeline,
                false, false, SHORT_MESSAGE))).isEqualTo(points);
    }

    @ParameterizedTest
    @CsvSource({"true,true,8,7", "true,false,8,0", "false,true,0,7", "false,false,0,0"})
    void scoresContactDetails(boolean business, boolean phone, int businessPoints, int phonePoints) {
        ScoreInput input = new ScoreInput(ServiceType.OTHER, Budget.NOT_STATED, Timeline.NOT_STATED,
                business, phone, SHORT_MESSAGE);

        assertThat(pointsFor("business_name", input)).isEqualTo(businessPoints);
        assertThat(pointsFor("phone", input)).isEqualTo(phonePoints);
    }

    @ParameterizedTest
    @CsvSource({"20,5", "49,5", "50,10", "199,10", "200,15", "2000,15"})
    void scoresMessageDetailAtTheBoundaries(int length, int points) {
        assertThat(pointsFor("message_detail", minimal("a".repeat(length)))).isEqualTo(points);
    }

    @Test
    void capsAndFlagsMessagesWithMoreThanThreeLinks() {
        ScoreResult result = scorer.score(strong(
                "See https://a.example http://b.example www.c.example and https://www.d.example for details"));

        assertThat(result.score()).isEqualTo(10);
        assertThat(result.band()).isEqualTo(LeadBand.COLD);
        assertThat(result.flags()).containsExactly(LeadScorer.SPAM_SUSPECT);
        assertBreakdownAddsUp(result);
    }

    @Test
    void allowsExactlyThreeLinksAndCountsHttpsWwwOnce() {
        ScoreResult result = scorer.score(strong(
                "Sites I like: https://www.a.example https://www.b.example https://www.c.example"));

        assertThat(result.flags()).isEmpty();
    }

    @Test
    void capsMessagesThatAreMostlyCapitals() {
        ScoreResult result = scorer.score(strong("BUY FOLLOWERS NOW BEST PRICE GUARANTEED for you"));

        assertThat(result.score()).isEqualTo(10);
        assertThat(result.flags()).containsExactly(LeadScorer.SPAM_SUSPECT);
    }

    @Test
    void doesNotFlagAFewCapitals() {
        assertThat(scorer.score(strong("We need an AI and CRM link for our shop, ASAP please")).flags()).isEmpty();
    }

    @Test
    void spamCapNeverRaisesALowScore() {
        ScoreResult result = scorer.score(minimal("BUY FOLLOWERS NOW BEST PRICE"));

        assertThat(result.score()).isEqualTo(10);
        assertBreakdownAddsUp(result);
    }

    @Test
    void breakdownAddsUpToTheScore() {
        assertBreakdownAddsUp(scorer.score(strong("A normal message about a new website for our bakery")));
    }

    private static ScoreInput minimal(String message) {
        return new ScoreInput(ServiceType.OTHER, Budget.NOT_STATED, Timeline.NOT_STATED, false, false, message);
    }

    private static ScoreInput strong(String message) {
        return new ScoreInput(ServiceType.WEBSITE, Budget.OVER_75K, Timeline.WITHIN_1_MONTH, true, true, message);
    }

    private int pointsFor(String rule, ScoreInput input) {
        return scorer.score(input).breakdown().stream()
                .filter(item -> item.rule().equals(rule)).findFirst().orElseThrow().points();
    }

    private static void assertBreakdownAddsUp(ScoreResult result) {
        assertThat(result.breakdown().stream().mapToInt(ScoreItem::points).sum()).isEqualTo(result.score());
    }
}

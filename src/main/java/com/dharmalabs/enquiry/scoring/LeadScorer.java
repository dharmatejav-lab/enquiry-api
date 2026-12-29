package com.dharmalabs.enquiry.scoring;

import com.dharmalabs.enquiry.domain.LeadBand;
import com.dharmalabs.enquiry.domain.ScoreItem;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Scores an enquiry from 0 to 100 with fixed rules. No I/O, so the same input always scores the same. */
@Component
public class LeadScorer {

    public static final String SPAM_SUSPECT = "SPAM_SUSPECT";

    static final int SPAM_CAP = 10;
    static final int MAX_LINKS = 3;
    static final int MIN_LETTERS_FOR_CAPS_CHECK = 20;

    private static final Pattern LINK = Pattern.compile("https?://|(?<!://)\\bwww\\.", Pattern.CASE_INSENSITIVE);

    public ScoreResult score(ScoreInput input) {
        List<ScoreItem> items = new ArrayList<>();
        items.add(service(input));
        items.add(budget(input));
        items.add(timeline(input));
        items.add(input.hasBusinessName()
                ? new ScoreItem("business_name", 8, "Business name given")
                : new ScoreItem("business_name", 0, "No business name"));
        items.add(input.hasPhone()
                ? new ScoreItem("phone", 7, "Phone number given")
                : new ScoreItem("phone", 0, "No phone number"));
        items.add(messageDetail(input.message()));

        int total = items.stream().mapToInt(ScoreItem::points).sum();
        List<String> flags = List.of();

        String spamReason = spamReason(input.message());
        if (spamReason != null) {
            flags = List.of(SPAM_SUSPECT);
            int capped = Math.min(total, SPAM_CAP);
            items.add(new ScoreItem("spam_check", capped - total, spamReason + ", so the score is capped at " + SPAM_CAP));
            total = capped;
        }
        return new ScoreResult(total, LeadBand.fromScore(total), List.copyOf(items), flags);
    }

    private static ScoreItem service(ScoreInput input) {
        return input.serviceType().isOffered()
                ? new ScoreItem("service_match", 25, "Asks for a service on offer")
                : new ScoreItem("service_match", 5, "Outside the four services on offer");
    }

    private static ScoreItem budget(ScoreInput input) {
        return switch (input.budget()) {
            case OVER_75K -> new ScoreItem("budget", 25, "Budget over ₹75k");
            case BETWEEN_25K_AND_75K -> new ScoreItem("budget", 20, "Budget ₹25k-75k");
            case UNDER_25K -> new ScoreItem("budget", 10, "Budget under ₹25k");
            case NOT_STATED -> new ScoreItem("budget", 0, "Budget not stated");
        };
    }

    private static ScoreItem timeline(ScoreInput input) {
        return switch (input.timeline()) {
            case WITHIN_1_MONTH -> new ScoreItem("timeline", 20, "Wants it within 1 month");
            case ASAP -> new ScoreItem("timeline", 15, "Wants it as soon as possible");
            case ONE_TO_THREE_MONTHS -> new ScoreItem("timeline", 15, "Wants it in 1-3 months");
            case LATER -> new ScoreItem("timeline", 5, "Wants it later");
            case NOT_STATED -> new ScoreItem("timeline", 0, "Timeline not stated");
        };
    }

    private static ScoreItem messageDetail(String message) {
        int length = message.length();
        if (length >= 200) {
            return new ScoreItem("message_detail", 15, "Detailed message (200+ characters)");
        }
        return length >= 50
                ? new ScoreItem("message_detail", 10, "Some detail (50-199 characters)")
                : new ScoreItem("message_detail", 5, "Short message (under 50 characters)");
    }

    private static String spamReason(String message) {
        long links = LINK.matcher(message).results().count();
        if (links > MAX_LINKS) {
            return "Message has " + links + " links";
        }
        long letters = message.chars().filter(Character::isLetter).count();
        long capitals = message.chars().filter(Character::isUpperCase).count();
        if (letters >= MIN_LETTERS_FOR_CAPS_CHECK && capitals * 2 > letters) {
            return "Message is mostly capital letters";
        }
        return null;
    }
}

package com.dharmalabs.enquiry.drafting;

import com.dharmalabs.enquiry.domain.Budget;
import com.dharmalabs.enquiry.domain.Enquiry;
import com.dharmalabs.enquiry.domain.Timeline;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Fills a fixed template for the enquiry's band. It never states a price, a date or availability. */
@Component
public class DraftReplyComposer {

    public String compose(Enquiry enquiry) {
        String service = enquiry.getServiceType().label();
        List<String> questions = missingDetails(enquiry);

        String opening = switch (enquiry.getBand()) {
            case HOT -> "Thanks for getting in touch about " + service + ". It sounds like a good fit for what I do.\n\n"
                    + "Could you suggest two times that suit you for a short call?";
            case WARM -> "Thanks for getting in touch about " + service + ".\n\n"
                    + "Before I suggest next steps, what would a great result look like for you?";
            case COLD -> "Thanks for getting in touch about " + service + ".\n\n"
                    + "Could you tell me a little more about what you need, so I can see whether I'm the right person to help?";
        };

        StringBuilder body = new StringBuilder("Hi ").append(firstName(enquiry.getName())).append(",\n\n").append(opening);
        if (!questions.isEmpty()) {
            body.append("\n\nIt would also help to know:\n- ").append(String.join("\n- ", questions));
        }
        return body.append("\n\nBest,\nDharma\nDharma Labs").toString();
    }

    private static List<String> missingDetails(Enquiry enquiry) {
        List<String> questions = new ArrayList<>();
        if (enquiry.getBudget() == Budget.NOT_STATED) {
            questions.add("What budget range do you have in mind?");
        }
        if (enquiry.getTimeline() == Timeline.NOT_STATED) {
            questions.add("When would you like this ready?");
        }
        if (enquiry.getBusinessName() == null) {
            questions.add("What is your business called?");
        }
        return questions;
    }

    private static String firstName(String name) {
        return name.split("\\s+")[0];
    }
}

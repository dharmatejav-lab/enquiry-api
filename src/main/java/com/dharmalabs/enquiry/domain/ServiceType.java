package com.dharmalabs.enquiry.domain;

public enum ServiceType {
    WEBSITE("a website", true),
    AI_ASSISTANT("an AI assistant", true),
    AUTOMATION("an automation", true),
    ONLINE_STORE("an online store", true),
    OTHER("your project", false);

    private final String label;
    private final boolean offered;

    ServiceType(String label, boolean offered) {
        this.label = label;
        this.offered = offered;
    }

    public String label() {
        return label;
    }

    /** True for the four services Dharma Labs offers. */
    public boolean isOffered() {
        return offered;
    }
}

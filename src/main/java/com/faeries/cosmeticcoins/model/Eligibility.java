package com.faeries.cosmeticcoins.model;

public record Eligibility(Status status, long unitValue, String matchedBy) {

    public enum Status {
        ELIGIBLE,
        BLOCKED,
        WRONG_MATERIAL,
        NO_VALUE
    }

    public static final Eligibility BLOCKED = new Eligibility(Status.BLOCKED, 0, "blocked");
    public static final Eligibility NO_VALUE = new Eligibility(Status.NO_VALUE, 0, "none");

    public static Eligibility eligible(long value, String matchedBy) {
        return new Eligibility(Status.ELIGIBLE, value, matchedBy);
    }

    public static Eligibility wrongMaterial(String material) {
        return new Eligibility(Status.WRONG_MATERIAL, 0, "material:" + material);
    }

    public boolean isEligible() {
        return status == Status.ELIGIBLE;
    }
}

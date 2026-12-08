package com.wiremit.transfers.common;

/** Phone numbers are stored in E.164 form: "+", country code, number, 8-15 digits in all. */
public final class PhoneNumbers {

    /** Same rule as the CHECK constraints in db/schema.sql. */
    public static final String E164 = "^\\+[1-9][0-9]{7,14}$";
    public static final String E164_MESSAGE = "Enter the number in international format, e.g. +263771234567";

    private PhoneNumbers() {}

    /** "+263 77 123-4567" -> "+263771234567". Blank -> null. People type numbers with spaces; we store them without. */
    public static String normalize(String phone) {
        if (phone == null) {
            return null;
        }
        String compact = phone.replaceAll("[\\s()\\-.]", "");
        return compact.isEmpty() ? null : compact;
    }

    /** "+263774000011" -> "•••• 0011": enough to recognise a number, not enough to use it. */
    public static String mask(String phone) {
        if (phone == null || phone.length() < 4) {
            return "••••";
        }
        return "•••• " + phone.substring(phone.length() - 4);
    }
}

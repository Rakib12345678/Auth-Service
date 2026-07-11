package com.rocky.auth.shared.domain.valueobject;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.Phonenumber;
import org.springframework.util.Assert;

import java.io.Serializable;

/**
 * Immutable Value Object representing a phone number in E.164 format.
 * Uses Google's libphonenumber for validation.
 */
public record PhoneNumber(String value) implements Serializable {

    private static final PhoneNumberUtil PHONE_UTIL = PhoneNumberUtil.getInstance();

    public PhoneNumber {
        Assert.hasText(value, "Phone number must not be empty");
        Assert.isTrue(isValid(value), () -> "Invalid phone number: " + maskPhone(value));
    }

    public static boolean isValid(String raw) {
        try {
            Phonenumber.PhoneNumber parsed = PHONE_UTIL.parse(raw, null);
            return PHONE_UTIL.isValidNumber(parsed);
        } catch (NumberParseException e) {
            return false;
        }
    }

    public static PhoneNumber of(String raw) {
        return new PhoneNumber(normalize(raw));
    }

    public static String normalize(String raw) {
        try {
            Phonenumber.PhoneNumber parsed = PHONE_UTIL.parse(raw, null);
            return PHONE_UTIL.format(parsed, PhoneNumberUtil.PhoneNumberFormat.E164);
        } catch (NumberParseException e) {
            throw new IllegalArgumentException("Cannot normalize phone number: " + maskPhone(raw));
        }
    }

    /**
     * Masks a phone number for logging purposes.
     * E.g. +911234567890 -> +91******7890
     */
    public static String maskPhone(String phone) {
        if (phone == null || phone.length() <= 6) return "****";
        return phone.substring(0, 3) + "******" + phone.substring(phone.length() - 4);
    }

    @Override
    public String toString() {
        return maskPhone(value);
    }
}
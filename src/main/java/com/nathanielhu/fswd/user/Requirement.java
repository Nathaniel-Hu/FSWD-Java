package com.nathanielhu.fswd.user;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.validation.Errors;

/**
 * One requirement for a username, email address or password, such as "At least 1 number".
 *
 * <p>The lists below are the only place the requirements are defined. The forms show them as a
 * checklist that js/requirements.js updates while typing, using the same patterns, and the
 * server checks them again here (since anyone can send a request without using the page).
 *
 * @param text what the page shows
 * @param pattern a regular expression that the whole value must match. It's used by both Java
 *         and JavaScript (with the "u" flag), so it may only use syntax they share.
 */
public record Requirement(String text, String pattern) {

    public static final List<Requirement> USERNAME = List.of(
            new Requirement("3 to 30 characters", "[\\s\\S]{3,30}"),
            new Requirement("Only letters (a-z), numbers, hyphens and underscores", "[A-Za-z0-9_\\-]+"));

    // Checks the format only; the confirmation link is what proves the address exists
    public static final List<Requirement> EMAIL = List.of(
            new Requirement("A valid address, like name@example.com", emailPattern()));

    // \p{Lu}, \p{Ll}, ... are "uppercase letter", "lowercase letter", ... in any language
    public static final List<Requirement> PASSWORD = List.of(
            new Requirement("8 to 72 characters", "[\\s\\S]{8,72}"),
            new Requirement("At least 1 uppercase letter", containing("\\p{Lu}")),
            new Requirement("At least 1 lowercase letter", containing("\\p{Ll}")),
            new Requirement("At least 1 number", containing("\\p{Nd}")),
            new Requirement("At least 1 special character, like ! ? # or -",
                    containing("[^\\p{L}\\p{M}\\p{N}\\p{Z}\\p{C}]")));

    // bcrypt only uses the first 72 bytes of a password. Accented letters and emoji take more
    // than one byte, so a password can be too long with fewer than 72 characters.
    private static final int PASSWORD_MAX_BYTES = 72;

    private static String containing(String character) {
        return "[\\s\\S]*" + character + "[\\s\\S]*";
    }

    private static String emailPattern() {
        String word = "[A-Za-z0-9!#$%&'*+/=?^_`{|}~\\-]+";
        String domainPart = "[A-Za-z0-9](?:[A-Za-z0-9\\-]*[A-Za-z0-9])?";
        String ending = "[A-Za-z](?:[A-Za-z0-9\\-]*[A-Za-z0-9])";
        return word + "(?:\\." + word + ")*@(?:" + domainPart + "\\.)+" + ending;
    }

    static void checkUsername(String username, Errors errors) {
        check("username", username, USERNAME, errors);
    }

    static void checkEmail(String email, Errors errors) {
        // Length first: the pattern is slow on extremely long input
        if (email != null && email.length() > UserAccount.EMAIL_MAX) {
            errors.rejectValue("email", "tooLong", "Use a shorter email address.");
        } else {
            check("email", email, EMAIL, errors);
        }
    }

    static void checkPassword(String password, String confirmPassword, Errors errors) {
        check("password", password, PASSWORD, errors);
        if (errors.hasFieldErrors("password")) {
            return;
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTES) {
            errors.rejectValue("password", "tooLong",
                    "Use a shorter password (accented letters and emoji count as more than 1 character).");
        } else if (!password.equals(confirmPassword)) {
            errors.rejectValue("confirmPassword", "mismatch", "The passwords don't match.");
        }
    }

    // Adds one error to the field, naming every requirement that isn't met
    private static void check(String field, String value, List<Requirement> requirements, Errors errors) {
        String unmet = requirements.stream()
                .filter(requirement -> value == null || !value.matches(requirement.pattern()))
                .map(Requirement::text)
                .collect(Collectors.joining("; "));
        if (!unmet.isEmpty()) {
            errors.rejectValue(field, "requirements", "Still needed: " + unmet + ".");
        }
    }
}

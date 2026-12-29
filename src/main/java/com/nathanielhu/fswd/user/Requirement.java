package com.nathanielhu.fswd.user;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.context.MessageSourceResolvable;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.validation.Errors;

/**
 * One requirement for a username, email address or password, such as "At least 1 number".
 *
 * <p>The lists below are the only place the requirements are defined. The forms show them as a
 * checklist that js/requirements.js updates while typing, using the same patterns, and the
 * server checks them again here (since anyone can send a request without using the page).
 *
 * @param text what the page shows in English, which is also what an error says when there's nothing
 *         to translate it with (see {@code messageKey})
 * @param messageKey the key of the text in the message files; pages show it in the visitor's language
 * @param pattern a regular expression that the whole value must match. It's used by both Java
 *         and JavaScript (with the "u" flag), so it may only use syntax they share.
 */
public record Requirement(String text, String messageKey, String pattern) {

    public static final List<Requirement> USERNAME = List.of(
            new Requirement("3 to 30 characters", "requirement.username.length", "[\\s\\S]{3,30}"),
            new Requirement("Only letters (a-z), numbers, hyphens and underscores", "requirement.username.chars",
                    "[A-Za-z0-9_\\-]+"));

    // Checks the format only; the confirmation link is what proves the address exists
    public static final List<Requirement> EMAIL = List.of(
            new Requirement("A valid address, like name@example.com", "requirement.email.valid", emailPattern()));

    // \p{Lu}, \p{Ll}, ... are "uppercase letter", "lowercase letter", ... in any language
    public static final List<Requirement> PASSWORD = List.of(
            new Requirement("8 to 72 characters", "requirement.password.length", "[\\s\\S]{8,72}"),
            new Requirement("At least 1 uppercase letter", "requirement.password.upper", containing("\\p{Lu}")),
            new Requirement("At least 1 lowercase letter", "requirement.password.lower", containing("\\p{Ll}")),
            new Requirement("At least 1 number", "requirement.password.number", containing("\\p{Nd}")),
            new Requirement("At least 1 special character, like ! ? # or -", "requirement.password.special",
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
            errors.rejectValue("email", "validation.email.tooLong", null, "Use a shorter email address.");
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
            errors.rejectValue("password", "validation.password.tooLong", null,
                    "Use a shorter password (accented letters and emoji count as more than 1 character).");
        } else if (!password.equals(confirmPassword)) {
            errors.rejectValue("confirmPassword", "validation.password.mismatch", null,
                    "The passwords don't match.");
        }
    }

    // Adds one error to the field, naming every requirement that isn't met. Its text (the default message) is
    // in English; pages show it in the visitor's language, from the message key and the unmet requirements.
    private static void check(String field, String value, List<Requirement> requirements, Errors errors) {
        List<Requirement> unmet = requirements.stream()
                .filter(requirement -> value == null || !value.matches(requirement.pattern()))
                .toList();
        if (!unmet.isEmpty()) {
            String english = unmet.stream().map(Requirement::text).collect(Collectors.joining("; "));
            errors.rejectValue(field, "validation.requirements", new Object[] { listOf(unmet) },
                    "Still needed: " + english + ".");
        }
    }

    // The unmet requirements as one text, in whatever language the page is in. A message can't take a
    // list, so this is a chain: "first; (the rest)", each part translated when the message is looked up.
    private static MessageSourceResolvable listOf(List<Requirement> requirements) {
        Requirement first = requirements.getFirst();
        if (requirements.size() == 1) {
            return first.asMessage();
        }
        List<Requirement> rest = requirements.subList(1, requirements.size());
        String english = requirements.stream().map(Requirement::text).collect(Collectors.joining("; "));
        return new DefaultMessageSourceResolvable(new String[] { "validation.list.more" },
                new Object[] { first.asMessage(), listOf(rest) }, english);
    }

    private MessageSourceResolvable asMessage() {
        return new DefaultMessageSourceResolvable(new String[] { messageKey }, null, text);
    }
}

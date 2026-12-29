package com.nathanielhu.fswd.user;

import java.security.Principal;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.nathanielhu.fswd.content.PagesProperties;
import com.nathanielhu.fswd.i18n.SupportedLocales;
import com.nathanielhu.fswd.limits.AttemptLimits;
import com.nathanielhu.fswd.user.UserAccountService.EmailChangeResult;
import com.nathanielhu.fswd.user.UserAccountService.TagResult;

/**
 * The logged-in user's My Account page (SecurityConfig requires a login for it): fill in the
 * optional profile, add, change and delete tags, add or change the email address, and get an
 * emailed link for changing the password. The heading and intro come from account.yml.
 */
@Controller
public class AccountController {

    private final PagesProperties pages;
    private final UserAccountService accounts;
    private final EmailConfirmationService confirmations;
    private final PasswordLinkService links;
    private final AccountMailer mailer;
    private final AttemptLimits limits;
    private final MessageSource messages;

    public AccountController(PagesProperties pages, UserAccountService accounts,
            EmailConfirmationService confirmations, PasswordLinkService links, AccountMailer mailer,
            AttemptLimits limits, MessageSource messages) {
        this.pages = pages;
        this.accounts = accounts;
        this.confirmations = confirmations;
        this.links = links;
        this.mailer = mailer;
        this.limits = limits;
        this.messages = messages;
    }

    @GetMapping("/account")
    public String account(Model model, Principal user) {
        return showPage(model, user);
    }

    @PostMapping("/account/profile")
    public String saveProfile(@Valid @ModelAttribute("profileForm") ProfileForm form, BindingResult errors,
            Model model, Principal user) {
        if (errors.hasErrors()) {
            return showPage(model, user);
        }
        accounts.updateProfile(user.getName(), form);
        return "redirect:/account?profileSaved";
    }

    @PostMapping("/account/tags")
    public String addTag(@Valid TagForm form, BindingResult errors, Model model, Principal user) {
        if (errors.hasErrors()) {
            return showTagMistake(model, user, null, form.tag(), firstError(errors));
        }
        TagResult result = accounts.addTag(user.getName(), form.tag());
        return afterTagChange(result, "tagAdded", model, user, null, form.tag());
    }

    // Each tag on the page is its own form, with the tag as it was in oldTag
    @PostMapping("/account/tags/edit")
    public String editTag(@RequestParam String oldTag, @Valid TagForm form, BindingResult errors,
            Model model, Principal user) {
        if (errors.hasErrors()) {
            return showTagMistake(model, user, oldTag, form.tag(), firstError(errors));
        }
        TagResult result = accounts.replaceTag(user.getName(), oldTag, form.tag());
        return afterTagChange(result, "tagSaved", model, user, oldTag, form.tag());
    }

    @PostMapping("/account/tags/delete")
    public String deleteTag(@RequestParam String oldTag, Principal user) {
        accounts.removeTag(user.getName(), oldTag);
        return "redirect:/account?tagDeleted#tags";
    }

    // Browsers only send a ticked checkbox, so a missing one means the user can be found that way
    @PostMapping("/account/search")
    public String saveSearchable(@RequestParam(defaultValue = "false") boolean hideUsernameFromSearch,
            @RequestParam(defaultValue = "false") boolean hideTagsFromSearch, Principal user) {
        accounts.updateSearchable(user.getName(), !hideUsernameFromSearch, !hideTagsFromSearch);
        return "redirect:/account?searchSaved#search";
    }

    // Browsers only send a ticked checkbox, so a missing tagsPrivate means the tags are public
    @PostMapping("/account/tags/privacy")
    public String saveTagsPrivacy(@RequestParam(defaultValue = "false") boolean tagsPrivate, Principal user) {
        accounts.updateTagsPrivate(user.getName(), tagsPrivate);
        return "redirect:/account?tagsPrivacySaved#tags";
    }

    private String afterTagChange(TagResult result, String doneParameter, Model model, Principal user,
            String oldTag, String tag) {
        return switch (result) {
            case SAVED -> "redirect:/account?" + doneParameter + "#tags";
            case DUPLICATE -> showTagMistake(model, user, oldTag, tag,
                    messages.getMessage("validation.tag.duplicate", null, LocaleContextHolder.getLocale()));
            // Only from a page shown before the tags changed, e.g. in another tab. Show them as they
            // are now: with the most tags, the page says so in place of the form for adding one.
            case TOO_MANY, NOT_FOUND -> "redirect:/account#tags";
        };
    }

    /**
     * A tag that couldn't be saved, shown again with what was typed and why. oldTag says which
     * tag's form it came from, or is null for the form that adds one.
     */
    record TagMistake(String oldTag, String tag, String message) {
    }

    private String showTagMistake(Model model, Principal user, String oldTag, String tag, String message) {
        model.addAttribute("tagMistake", new TagMistake(oldTag, tag, message));
        return showPage(model, user);
    }

    private static String firstError(BindingResult errors) {
        return errors.getFieldErrors().getFirst().getDefaultMessage();
    }

    @PostMapping("/account/password-link")
    public String sendPasswordLink(Principal user) {
        links.createForUsername(user.getName()).ifPresent(mailer::sendPasswordLink);
        return "redirect:/account?sent";
    }

    /**
     * Emails a confirmation link to the new address, which takes effect once confirmed.
     *
     * <p>Asks for the current password, because whoever controls the email address can set a new
     * password: without it, a computer left logged in would be enough to take over the account.
     */
    @PostMapping("/account/email")
    public String changeEmail(@ModelAttribute("form") EmailForm form, BindingResult errors,
            Model model, Principal user, HttpServletRequest request) {
        Requirement.checkEmail(form.email(), errors);
        if (!errors.hasErrors()) {
            changeEmail(form, errors, user.getName(), request.getRemoteAddr());
        }
        return errors.hasErrors() ? showPage(model, user) : "redirect:/account";
    }

    // Counts towards two limits: wrong passwords (like a login) and confirmation emails (like a sign-up)
    private void changeEmail(EmailForm form, BindingResult errors, String username, String ipAddress) {
        if (!limits.wrongPasswords().tryAttempt(ipAddress)) {
            Long minutes = limits.wrongPasswords().waitMinutes(ipAddress);
            errors.rejectValue("currentPassword", "validation.password.tooMany", new Object[] { minutes },
                    "Too many wrong passwords. Try again in " + minutes + " min.");
            return;
        }
        if (!limits.signups().tryAttempt(ipAddress)) {
            limits.wrongPasswords().giveBack(ipAddress);
            Long minutes = limits.signups().waitMinutes(ipAddress);
            errors.rejectValue("email", "validation.email.tooManyLinks", new Object[] { minutes },
                    "We've sent too many links. Try again in " + minutes + " min.");
            return;
        }

        var result = accounts.changeEmail(username, form.email(), form.currentPassword());
        if (result != EmailChangeResult.WRONG_PASSWORD) {
            limits.wrongPasswords().giveBack(ipAddress);
        }
        if (result != EmailChangeResult.CONFIRMATION_NEEDED) {
            limits.signups().giveBack(ipAddress);
        }
        switch (result) {
            case WRONG_PASSWORD -> errors.rejectValue("currentPassword", "validation.password.wrong", null,
                    "Wrong password.");
            case EMAIL_TAKEN -> errors.rejectValue("email", "validation.email.taken", null,
                    "There's already an account with that email.");
            case TOO_SOON -> errors.rejectValue("email", "validation.email.tooSoon", null,
                    "We just sent you a link. Wait a minute before asking for another.");
            case CONFIRMATION_NEEDED -> confirmations.createLink(username).ifPresent(mailer::sendConfirmationLink);
            // Only reached if a new EmailChangeResult is added without handling it here
            default -> throw new IllegalStateException("Unhandled email change result: " + result);
        }
    }

    private String showPage(Model model, Principal user) {
        UserAccount account = accounts.find(user.getName());
        // After a mistake, the submitted form is already in the model, with its errors: keep that one
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new EmailForm("", ""));
        }
        if (!model.containsAttribute("profileForm")) {
            model.addAttribute("profileForm", ProfileForm.of(account));
        }
        model.addAttribute("tags", accounts.tags(user.getName()));
        model.addAttribute("usernameSearchable", account.isUsernameSearchable());
        model.addAttribute("tagsSearchable", account.isTagsSearchable());
        model.addAttribute("tagsPrivate", account.isTagsPrivate());
        model.addAttribute("tagsMax", UserAccount.TAGS_MAX);
        model.addAttribute("tagMax", UserAccount.TAG_MAX);
        model.addAttribute("page", pages.account().in(SupportedLocales.current()));
        model.addAttribute("email", account.getEmail());
        model.addAttribute("pendingEmail", account.getPendingEmail());
        model.addAttribute("isAdmin", account.getRole() == Role.ADMIN);
        return "account";
    }
}

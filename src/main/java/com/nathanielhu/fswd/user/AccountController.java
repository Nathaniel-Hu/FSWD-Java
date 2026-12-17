package com.nathanielhu.fswd.user;

import java.security.Principal;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import com.nathanielhu.fswd.content.PagesProperties;
import com.nathanielhu.fswd.limits.AttemptLimits;
import com.nathanielhu.fswd.user.UserAccountService.EmailChangeResult;

/**
 * The logged-in user's My Account page (SecurityConfig requires a login for it): fill in the
 * optional profile, add or change the email address, and get an emailed link for changing the
 * password. The heading and intro come from account.yml.
 */
@Controller
public class AccountController {

    private final PagesProperties pages;
    private final UserAccountService accounts;
    private final EmailConfirmationService confirmations;
    private final PasswordLinkService links;
    private final AccountMailer mailer;
    private final AttemptLimits limits;

    public AccountController(PagesProperties pages, UserAccountService accounts,
            EmailConfirmationService confirmations, PasswordLinkService links, AccountMailer mailer,
            AttemptLimits limits) {
        this.pages = pages;
        this.accounts = accounts;
        this.confirmations = confirmations;
        this.links = links;
        this.mailer = mailer;
        this.limits = limits;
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
            errors.rejectValue("currentPassword", "tooMany", "Too many wrong passwords. Try again in "
                    + limits.wrongPasswords().waitMinutes(ipAddress) + " min.");
            return;
        }
        if (!limits.signups().tryAttempt(ipAddress)) {
            limits.wrongPasswords().giveBack(ipAddress);
            errors.rejectValue("email", "tooMany", "We've sent too many links. Try again in "
                    + limits.signups().waitMinutes(ipAddress) + " min.");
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
            case WRONG_PASSWORD -> errors.rejectValue("currentPassword", "wrong", "Wrong password.");
            case EMAIL_TAKEN -> errors.rejectValue("email", "taken", "There's already an account with that email.");
            case TOO_SOON -> errors.rejectValue("email", "tooSoon",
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
        model.addAttribute("page", pages.account());
        model.addAttribute("email", account.getEmail());
        model.addAttribute("pendingEmail", account.getPendingEmail());
        model.addAttribute("isAdmin", account.getRole() == Role.ADMIN);
        return "account";
    }
}

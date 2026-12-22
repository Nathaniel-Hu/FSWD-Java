package com.nathanielhu.fswd.user;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.nathanielhu.fswd.limits.AttemptLimits;

/**
 * The sign-up page. New accounts are regular users, who can comment on blog posts once they've
 * confirmed their email address (see ConfirmEmailController).
 */
@Controller
public class SignupController {

    private final UserAccountService accounts;
    private final EmailConfirmationService confirmations;
    private final AccountMailer mailer;
    private final AttemptLimits limits;

    public SignupController(UserAccountService accounts, EmailConfirmationService confirmations, AccountMailer mailer,
            AttemptLimits limits) {
        this.accounts = accounts;
        this.confirmations = confirmations;
        this.mailer = mailer;
        this.limits = limits;
    }

    @ModelAttribute("usernameRequirements")
    List<Requirement> usernameRequirements() {
        return Requirement.USERNAME;
    }

    @ModelAttribute("emailRequirements")
    List<Requirement> emailRequirements() {
        return Requirement.EMAIL;
    }

    @ModelAttribute("passwordRequirements")
    List<Requirement> passwordRequirements() {
        return Requirement.PASSWORD;
    }

    /** {@code from} is the page the user was on, for the "Log in" link. */
    @GetMapping("/signup")
    public String form(Model model, @RequestParam(required = false) String from) {
        model.addAttribute("form", new SignupForm("", "", "", ""));
        model.addAttribute("from", from);
        return "signup";
    }

    /**
     * Only a correctly filled-in form counts towards the limit, so people can correct mistakes
     * freely. Taken usernames and emails do count, which makes it slow to find out who has an account.
     */
    @PostMapping("/signup")
    public String signUp(@ModelAttribute("form") SignupForm form, BindingResult errors,
            @RequestParam(required = false) String from, Model model,
            HttpServletRequest request, HttpServletResponse response) {
        Requirement.checkUsername(form.username(), errors);
        Requirement.checkEmail(form.email(), errors);
        Requirement.checkPassword(form.password(), form.confirmPassword(), errors);
        if (!errors.hasErrors() && !limits.signups().tryAttempt(request.getRemoteAddr())) {
            model.addAttribute("waitMinutes", limits.signups().waitMinutes(request.getRemoteAddr()));
            model.addAttribute("from", from);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            return "signup";
        }
        if (!errors.hasErrors()) {
            var result = accounts.signUp(form.username(), form.email(), form.password());
            switch (result) {
                case USERNAME_TAKEN -> errors.rejectValue("username", "validation.username.taken", null,
                        "That username is taken.");
                case EMAIL_TAKEN -> errors.rejectValue("email", "validation.email.taken", null,
                        "There's already an account with that email.");
                case CREATED -> { }
                // Only reached if a new SignupResult is added without handling it here
                default -> throw new IllegalStateException("Unhandled signup result: " + result);
            }
        }
        if (errors.hasErrors()) {
            model.addAttribute("from", from);
            return "signup";
        }

        confirmations.createLink(form.username()).ifPresent(mailer::sendConfirmationLink);
        request.getSession().setAttribute(ConfirmEmailController.UNCONFIRMED_USERNAME, form.username());
        return "redirect:/check-email";
    }
}

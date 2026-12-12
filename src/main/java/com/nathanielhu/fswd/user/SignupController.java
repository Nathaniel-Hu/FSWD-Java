package com.nathanielhu.fswd.user;

import java.util.List;

import jakarta.servlet.http.HttpSession;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The sign-up page. New accounts are regular users, who can comment on blog posts once they've
 * confirmed their email address (see ConfirmEmailController).
 */
@Controller
public class SignupController {

    private final UserAccountService accounts;
    private final EmailConfirmationService confirmations;
    private final AccountMailer mailer;

    public SignupController(UserAccountService accounts, EmailConfirmationService confirmations, AccountMailer mailer) {
        this.accounts = accounts;
        this.confirmations = confirmations;
        this.mailer = mailer;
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

    @PostMapping("/signup")
    public String signUp(@ModelAttribute("form") SignupForm form, BindingResult errors,
            @RequestParam(required = false) String from, Model model, HttpSession session) {
        Requirement.checkUsername(form.username(), errors);
        Requirement.checkEmail(form.email(), errors);
        Requirement.checkPassword(form.password(), form.confirmPassword(), errors);
        if (!errors.hasErrors()) {
            switch (accounts.signUp(form.username(), form.email(), form.password())) {
                case USERNAME_TAKEN -> errors.rejectValue("username", "taken", "That username is taken.");
                case EMAIL_TAKEN -> errors.rejectValue("email", "taken", "There's already an account with that email.");
                case CREATED -> { }
            }
        }
        if (errors.hasErrors()) {
            model.addAttribute("from", from);
            return "signup";
        }

        confirmations.createLink(form.username()).ifPresent(mailer::sendConfirmationLink);
        session.setAttribute(ConfirmEmailController.UNCONFIRMED_USERNAME, form.username());
        return "redirect:/check-email";
    }
}

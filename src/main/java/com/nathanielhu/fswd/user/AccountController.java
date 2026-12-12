package com.nathanielhu.fswd.user;

import java.security.Principal;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

/**
 * The logged-in user's own account page (SecurityConfig requires a login for it): add or change
 * the email address, and get an emailed link for changing the password.
 */
@Controller
public class AccountController {

    private final UserAccountService accounts;
    private final PasswordLinkService links;
    private final PasswordLinkMailer mailer;

    public AccountController(UserAccountService accounts, PasswordLinkService links, PasswordLinkMailer mailer) {
        this.accounts = accounts;
        this.links = links;
        this.mailer = mailer;
    }

    @GetMapping("/account")
    public String account(Model model, Principal user) {
        model.addAttribute("form", new EmailForm("", ""));
        return showPage(model, user);
    }

    @PostMapping("/account/password-link")
    public String sendPasswordLink(Principal user) {
        links.createForUsername(user.getName()).ifPresent(mailer::send);
        return "redirect:/account?sent";
    }

    /**
     * Asks for the current password, because whoever controls the email address can set a new
     * password: without it, a computer left logged in would be enough to take over the account.
     */
    @PostMapping("/account/email")
    public String changeEmail(@Validated @ModelAttribute("form") EmailForm form, BindingResult errors,
            Model model, Principal user) {
        if (!errors.hasErrors()) {
            switch (accounts.changeEmail(user.getName(), form.email(), form.currentPassword())) {
                case WRONG_PASSWORD -> errors.rejectValue("currentPassword", "wrong", "Wrong password.");
                case EMAIL_TAKEN -> errors.rejectValue("email", "taken", "There's already an account with that email.");
                case CHANGED -> { }
            }
        }
        return errors.hasErrors() ? showPage(model, user) : "redirect:/account?emailChanged";
    }

    private String showPage(Model model, Principal user) {
        UserAccount account = accounts.find(user.getName());
        model.addAttribute("email", account.getEmail());
        model.addAttribute("isAdmin", account.getRole() == Role.ADMIN);
        return "account";
    }
}

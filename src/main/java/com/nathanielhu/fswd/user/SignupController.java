package com.nathanielhu.fswd.user;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The sign-up page. New accounts are regular users, who can comment on blog posts.
 * {@code from} is the page to go back to after logging in; it's passed along to the login page.
 */
@Controller
public class SignupController {

    private final UserAccountService accounts;

    public SignupController(UserAccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/signup")
    public String form(Model model, @RequestParam(required = false) String from) {
        model.addAttribute("form", new SignupForm("", "", "", ""));
        model.addAttribute("from", from);
        return "signup";
    }

    @PostMapping("/signup")
    public String signUp(@Validated @ModelAttribute("form") SignupForm form, BindingResult errors,
            @RequestParam(required = false) String from, Model model, RedirectAttributes redirect) {
        PasswordRules.check(form.password(), form.confirmPassword(), errors);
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

        redirect.addAttribute("registered", "");
        if (from != null) {
            redirect.addAttribute("from", from);
        }
        return "redirect:/login";
    }
}

package com.nathanielhu.fswd.user;

import java.util.List;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Setting a new password through an emailed link:
 *
 * <ol>
 *   <li>{@code /forgot-password} asks for an email address and sends the link. (Logged-in users
 *       ask for it on their account page instead; see AccountController.)</li>
 *   <li>The link opens {@code /new-password?token=...}, which has the form for the new password.</li>
 * </ol>
 */
@Controller
public class PasswordController {

    private final PasswordLinkService links;
    private final AccountMailer mailer;

    public PasswordController(PasswordLinkService links, AccountMailer mailer) {
        this.links = links;
        this.mailer = mailer;
    }

    @ModelAttribute("passwordRequirements")
    List<Requirement> passwordRequirements() {
        return Requirement.PASSWORD;
    }

    @GetMapping("/forgot-password")
    public String forgotPassword() {
        return "forgot-password";
    }

    /** Always gives the same answer, so it can't be used to find out who has an account. */
    @PostMapping("/forgot-password")
    public String sendLink(@RequestParam(defaultValue = "") String email) {
        links.createForEmail(email).ifPresent(mailer::sendPasswordLink);
        return "redirect:/forgot-password?sent";
    }

    @GetMapping("/new-password")
    public String newPassword(@RequestParam(required = false) String token, Model model, HttpServletResponse response) {
        model.addAttribute("form", new NewPasswordForm(token, "", ""));
        return showForm(token, model, response);
    }

    @PostMapping("/new-password")
    public String setPassword(@ModelAttribute("form") NewPasswordForm form, BindingResult errors, Model model,
            HttpServletRequest request, HttpServletResponse response) throws ServletException {
        Requirement.checkPassword(form.password(), form.confirmPassword(), errors);
        if (errors.hasErrors() || !links.setPassword(form.token(), form.password())) {
            return showForm(form.token(), model, response);
        }
        // This browser's session too, so the next page is the login form with a success message
        request.logout();
        return "redirect:/login?passwordChanged";
    }

    // The page shows an explanation instead of the form if the link doesn't work
    private String showForm(String token, Model model, HttpServletResponse response) {
        model.addAttribute("linkWorks", links.isValid(token));
        model.addAttribute("linkMinutes", PasswordLinkService.LIFETIME.toMinutes());
        // The address contains the secret token, so don't pass it on to sites linked from the page
        response.setHeader("Referrer-Policy", "no-referrer");
        return "new-password";
    }
}

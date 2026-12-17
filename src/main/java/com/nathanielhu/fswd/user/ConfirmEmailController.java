package com.nathanielhu.fswd.user;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.SessionAttribute;

import com.nathanielhu.fswd.limits.AttemptLimits;

/**
 * Confirming an email address:
 *
 * <ol>
 *   <li>{@code /check-email} tells a new user that a link has been sent, and can send it again.
 *       It's shown after signing up, and when logging in before the address is confirmed.</li>
 *   <li>The link opens {@code /confirm-email?token=...}, which has a button to confirm. Opening
 *       the link isn't enough, because some email apps open every link to scan it.</li>
 * </ol>
 */
@Controller
public class ConfirmEmailController {

    /**
     * Session attribute with the username of someone who still has to confirm their email. Only
     * set after they gave the right password, so others can't see the address or resend the link.
     */
    public static final String UNCONFIRMED_USERNAME = "unconfirmedUsername";

    private final EmailConfirmationService confirmations;
    private final AccountMailer mailer;
    private final AttemptLimits limits;

    public ConfirmEmailController(EmailConfirmationService confirmations, AccountMailer mailer,
            AttemptLimits limits) {
        this.confirmations = confirmations;
        this.mailer = mailer;
        this.limits = limits;
    }

    @GetMapping("/check-email")
    public String checkEmail(@SessionAttribute(name = UNCONFIRMED_USERNAME, required = false) String username,
            Model model) {
        String email = (username == null) ? null : confirmations.findPendingEmail(username).orElse(null);
        if (email == null) {
            return "redirect:/login"; // Nothing to confirm, or already done
        }
        model.addAttribute("email", email);
        return "check-email";
    }

    @PostMapping("/check-email")
    public String sendAgain(@SessionAttribute(name = UNCONFIRMED_USERNAME, required = false) String username,
            HttpServletRequest request) {
        if (username != null) {
            if (!limits.signups().tryAttempt(request.getRemoteAddr())) {
                return "redirect:/check-email?tooMany";
            }
            confirmations.createLink(username).ifPresentOrElse(mailer::sendConfirmationLink,
                    () -> limits.signups().giveBack(request.getRemoteAddr())); // Nothing was sent
        }
        return "redirect:/check-email?sent";
    }

    @GetMapping("/confirm-email")
    public String confirmEmail(@RequestParam(required = false) String token, Model model,
            HttpServletResponse response) {
        confirmations.find(token).ifPresent(account -> {
            model.addAttribute("token", token);
            model.addAttribute("accountName", account.getUsername());
            model.addAttribute("email", account.getPendingEmail());
        });
        // The address contains the secret token, so don't pass it on to sites linked from the page
        response.setHeader("Referrer-Policy", "no-referrer");
        return "confirm-email";
    }

    @PostMapping("/confirm-email")
    public String confirm(@RequestParam(defaultValue = "") String token, HttpServletRequest request) {
        String accountName = confirmations.find(token).map(UserAccount::getUsername).orElse(null);
        if (!confirmations.confirm(token)) {
            return "confirm-email"; // Without a token in the model, it explains that the link doesn't work
        }
        boolean isLoggedIn = accountName.equals(request.getRemoteUser());
        return isLoggedIn ? "redirect:/account?emailConfirmed" : "redirect:/login?emailConfirmed&from=/blog";
    }
}

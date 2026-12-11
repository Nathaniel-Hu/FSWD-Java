package com.nathanielhu.fswd.profile;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Makes the profile info available to every page as {@code ${profile}}, so shared
 * pieces like the contact footer work on all pages without each controller adding it.
 */
@ControllerAdvice
public class ProfileModelAdvice {

    private final ProfileProperties profile;

    public ProfileModelAdvice(ProfileProperties profile) {
        this.profile = profile;
    }

    @ModelAttribute("profile")
    public ProfileProperties profile() {
        return profile;
    }
}

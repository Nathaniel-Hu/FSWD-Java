package com.nathanielhu.fswd;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.nathanielhu.fswd.profile.ProfileProperties;

@Controller
public class HomeController {

    private final ProfileProperties profile;

    public HomeController(ProfileProperties profile) {
        this.profile = profile;
    }

    @GetMapping("/")
    public String home(Model model) {
        model.addAttribute("profile", profile);
        return "index";
    }
}

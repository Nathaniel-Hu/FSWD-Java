package com.nathanielhu.fswd;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.nathanielhu.fswd.content.PagesProperties;
import com.nathanielhu.fswd.scripture.ScriptureService;

/**
 * Serves the site's pages. Each method returns the name of a template in
 * {@code src/main/resources/templates}. The simple pages also get their content
 * (from projects.yml, blog.yml, resume.yml, scripture.yml) as {@code ${page}}.
 */
@Controller
public class PageController {

    private final PagesProperties pages;
    private final ScriptureService scriptures;

    public PageController(PagesProperties pages, ScriptureService scriptures) {
        this.pages = pages;
        this.scriptures = scriptures;
    }

    @GetMapping("/")
    public String home() {
        return "index";
    }

    @GetMapping("/projects")
    public String projects(Model model) {
        model.addAttribute("page", pages.projects());
        return "projects";
    }

    @GetMapping("/blog")
    public String blog(Model model) {
        model.addAttribute("page", pages.blog());
        return "blog";
    }

    @GetMapping("/resume")
    public String resume(Model model) {
        model.addAttribute("page", pages.resume());
        return "resume";
    }

    /**
     * The first scripture is picked here so the page works without JavaScript;
     * the "Show another" button then fetches more from the API. A logged-in admin
     * also gets the "Add a scripture" form.
     */
    @GetMapping("/scripture")
    public String scripture(Model model, HttpServletRequest request) {
        model.addAttribute("page", pages.scripture());
        model.addAttribute("scripture", scriptures.random().orElse(null));
        model.addAttribute("isAdmin", request.isUserInRole("ADMIN"));
        return "scripture";
    }

    /** Admin login form. Spring Security handles the form's POST (see SecurityConfig). */
    @GetMapping("/login")
    public String login() {
        return "login";
    }
}

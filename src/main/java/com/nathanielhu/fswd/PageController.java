package com.nathanielhu.fswd;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import com.nathanielhu.fswd.content.PagesProperties;

/**
 * Serves the site's pages. Each method returns the name of a template in
 * {@code src/main/resources/templates}. The simple pages also get their content
 * (from projects.yml, blog.yml, resume.yml) as {@code ${page}}.
 */
@Controller
public class PageController {

    private final PagesProperties pages;

    public PageController(PagesProperties pages) {
        this.pages = pages;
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
}

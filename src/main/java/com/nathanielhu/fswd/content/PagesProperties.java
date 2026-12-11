package com.nathanielhu.fswd.content;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Content for the site's simple pages, bound from the {@code pages.*} properties.
 * Each page's values live in its own file (projects.yml, blog.yml, resume.yml).
 */
@ConfigurationProperties(prefix = "pages")
public record PagesProperties(PageContent projects, PageContent blog, PageContent resume) {

    public PagesProperties {
        projects = orDefault(projects, "Projects");
        blog = orDefault(blog, "Blog");
        resume = orDefault(resume, "Resume");
    }

    // If a page's .yml file is missing, fall back to its name instead of failing.
    private static PageContent orDefault(PageContent page, String name) {
        return (page == null) ? new PageContent(name, name, null) : page;
    }
}

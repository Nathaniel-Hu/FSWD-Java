package com.nathanielhu.fswd.content;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Content for the site's simple pages, bound from the {@code pages.*} properties.
 * Each page's values live in its own file (projects.yml, blog.yml, resume.yml, scripture.yml,
 * discover.yml, account.yml), in English and Traditional Chinese: pages show {@code pages.blog().in(locale)}.
 */
@ConfigurationProperties(prefix = "pages")
public record PagesProperties(PageContent projects, PageContent blog, PageContent resume, PageContent scripture,
        PageContent discover, PageContent account) {

    public PagesProperties {
        projects = orDefault(projects, "Projects");
        blog = orDefault(blog, "Blog");
        resume = orDefault(resume, "Resume");
        scripture = orDefault(scripture, "Scripture");
        discover = orDefault(discover, "Discover");
        account = orDefault(account, "My Account");
    }

    // If a page's .yml file is missing, fall back to its name instead of failing.
    private static PageContent orDefault(PageContent page, String name) {
        return (page == null) ? new PageContent(name, name, null, null) : page;
    }
}

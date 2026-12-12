package com.nathanielhu.fswd.blog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

@DataJpaTest
@Import(BlogPostService.class)
class BlogPostServiceTests {

    @Autowired
    private BlogPostRepository repository;

    @Autowired
    private BlogPostService service;

    @Test
    void findAllReturnsNewestFirst() {
        service.add(new BlogPostRequest("First", "Text"));
        service.add(new BlogPostRequest("Second", "Text"));
        service.add(new BlogPostRequest("Third", "Text"));

        assertThat(service.findAll()).extracting(BlogPost::getTitle).containsExactly("Third", "Second", "First");
    }

    @Test
    void updateKeepsTheIdAndCreatedAt() {
        BlogPost original = service.add(new BlogPostRequest("Old", "Old text"));
        var createdAt = original.getCreatedAt();

        BlogPost updated = service.update(original.getId(), new BlogPostRequest(" New ", " New text ")).orElseThrow();
        repository.flush(); // Send the UPDATE to the database now, so a mistake in it would fail this test

        assertThat(updated.getId()).isEqualTo(original.getId());
        assertThat(updated.getCreatedAt()).isEqualTo(createdAt);
        assertThat(updated.getTitle()).isEqualTo("New");
        assertThat(updated.getBody()).isEqualTo("New text");
    }

    @Test
    void theLongestAllowedPostFitsInTheDatabase() {
        service.add(new BlogPostRequest("t".repeat(BlogPost.TITLE_MAX), "b".repeat(BlogPost.BODY_MAX)));
        repository.flush();

        assertThat(repository.count()).isEqualTo(1);
    }
}

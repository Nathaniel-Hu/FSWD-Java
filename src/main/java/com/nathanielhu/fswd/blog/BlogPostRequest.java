package com.nathanielhu.fswd.blog;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * The JSON body for creating a post ({@code POST /api/posts}) or replacing one
 * ({@code PUT /api/posts/{id}}). A failed check returns 400, with messages in the visitor's language (the
 * {@code validation.*} messages).
 *
 * <pre>
 * { "title": "Hello", "body": "My first post.\n\nWith a second paragraph." }
 * </pre>
 */
public record BlogPostRequest(
        @NotBlank(message = "{validation.blank}")
        @Size(max = BlogPost.TITLE_MAX, message = "{validation.maxLength}") String title,
        @NotBlank(message = "{validation.blank}")
        @Size(max = BlogPost.BODY_MAX, message = "{validation.maxLength}") String body) {

    BlogPost toEntity() {
        return new BlogPost(title.strip(), body.strip());
    }

    /** Copies these values onto an existing post, cleaned up the same way as toEntity(). */
    void applyTo(BlogPost post) {
        post.update(title.strip(), body.strip());
    }
}

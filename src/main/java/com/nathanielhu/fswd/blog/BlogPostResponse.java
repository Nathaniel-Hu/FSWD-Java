package com.nathanielhu.fswd.blog;

import java.time.Instant;

/**
 * The JSON the API sends back for a blog post. Kept separate from the {@link BlogPost}
 * entity so the database layout can change without changing the API.
 */
public record BlogPostResponse(long id, String title, String body, Instant createdAt) {

    static BlogPostResponse from(BlogPost post) {
        return new BlogPostResponse(post.getId(), post.getTitle(), post.getBody(), post.getCreatedAt());
    }
}

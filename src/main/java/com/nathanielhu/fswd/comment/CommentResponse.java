package com.nathanielhu.fswd.comment;

import java.time.Instant;

/** A comment as the API and the Blog page show it. Only the author's username is included. */
public record CommentResponse(long id, String author, String text, Instant createdAt) {

    static CommentResponse from(Comment comment) {
        return new CommentResponse(comment.getId(), comment.getAuthor().getUsername(),
                comment.getText(), comment.getCreatedAt());
    }
}

package com.nathanielhu.fswd.comment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * The JSON body for adding a comment: {@code { "text": "Nice post!" }}. The author isn't
 * part of it: that's always the logged-in user, so nobody can comment as someone else. A failed check returns 400,
 * with messages in the visitor's language (the {@code validation.*} messages).
 */
public record CommentRequest(
        @NotBlank(message = "{validation.blank}")
        @Size(max = Comment.TEXT_MAX, message = "{validation.maxLength}") String text) {
}

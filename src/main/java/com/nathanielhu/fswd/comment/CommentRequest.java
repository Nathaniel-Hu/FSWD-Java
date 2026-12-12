package com.nathanielhu.fswd.comment;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * The JSON body for adding a comment: {@code { "text": "Nice post!" }}. The author isn't
 * part of it: that's always the logged-in user, so nobody can comment as someone else.
 */
public record CommentRequest(@NotBlank @Size(max = Comment.TEXT_MAX) String text) {
}

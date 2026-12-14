package com.nathanielhu.fswd.comment;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nathanielhu.fswd.blog.BlogPostRepository;
import com.nathanielhu.fswd.user.UserAccount;
import com.nathanielhu.fswd.user.UserAccountRepository;

/**
 * Reads, adds and deletes comments. {@code SecurityConfig} requires a login for changes;
 * the rule that users can only delete their own comments is checked here, because it
 * depends on the comment.
 */
@Service
@Transactional(readOnly = true)
public class CommentService {

    private final CommentRepository comments;
    private final BlogPostRepository posts;
    private final UserAccountRepository users;

    public CommentService(CommentRepository comments, BlogPostRepository posts, UserAccountRepository users) {
        this.comments = comments;
        this.posts = posts;
        this.users = users;
    }

    /** All comments, oldest first, grouped by post id. Posts without comments aren't in the map. */
    public Map<Long, List<CommentResponse>> findAllByPost() {
        return comments.findAllByOrderByCreatedAtAscIdAsc().stream()
                .collect(groupingBy(comment -> comment.getPost().getId(),
                        mapping(CommentResponse::from, toList())));
    }

    /** One post's comments, oldest first, or empty if there's no such post. */
    public Optional<List<CommentResponse>> findByPost(long postId) {
        if (!posts.existsById(postId)) {
            return Optional.empty();
        }
        return Optional.of(comments.findByPostIdOrderByCreatedAtAscIdAsc(postId).stream()
                .map(CommentResponse::from)
                .toList());
    }

    /** Adds a comment by the given user, or returns empty if there's no such post. */
    @Transactional
    public Optional<CommentResponse> add(long postId, String username, CommentRequest request) {
        // Only missing if the account was deleted while its owner was still logged in
        UserAccount author = users.findByUsername(username)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return posts.findById(postId)
                .map(post -> comments.save(new Comment(post, author, request.text().strip())))
                .map(CommentResponse::from);
    }

    /**
     * Deletes a comment; returns false if the post has no such comment.
     *
     * @throws AccessDeniedException (a 403 response) if the user is neither its author nor the admin
     */
    @Transactional
    public boolean delete(long postId, long id, String username, boolean isAdmin) {
        Comment comment = comments.findByIdAndPostId(id, postId).orElse(null);
        if (comment == null) {
            return false;
        }
        if (!isAdmin && !comment.getAuthor().getUsername().equals(username)) {
            throw new AccessDeniedException("Only the author or the admin can delete a comment");
        }
        comments.delete(comment);
        return true;
    }
}

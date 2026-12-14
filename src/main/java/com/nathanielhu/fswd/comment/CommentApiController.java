package com.nathanielhu.fswd.comment;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API for the comments on a blog post.
 *
 * <ul>
 *   <li>{@code GET  /api/posts/{postId}/comments} - open to everyone; oldest first</li>
 *   <li>{@code POST /api/posts/{postId}/comments} - any logged-in user; returns 201</li>
 *   <li>{@code DELETE /api/posts/{postId}/comments/{id}} - the comment's author or the admin; returns 204</li>
 * </ul>
 * Each returns 404 if the post or comment doesn't exist.
 */
@RestController
@RequestMapping("/api/posts/{postId}/comments")
public class CommentApiController {

    private final CommentService service;

    public CommentApiController(CommentService service) {
        this.service = service;
    }

    @GetMapping
    public ResponseEntity<List<CommentResponse>> all(@PathVariable long postId) {
        return ResponseEntity.of(service.findByPost(postId));
    }

    @PostMapping
    public ResponseEntity<CommentResponse> add(@PathVariable long postId,
            @Validated @RequestBody CommentRequest comment, HttpServletRequest request) {
        return service.add(postId, request.getRemoteUser(), comment)
                .map(saved -> ResponseEntity.status(HttpStatus.CREATED).body(saved))
                .orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long postId, @PathVariable long id, HttpServletRequest request) {
        return service.delete(postId, id, request.getRemoteUser(), request.isUserInRole("ADMIN"))
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }
}

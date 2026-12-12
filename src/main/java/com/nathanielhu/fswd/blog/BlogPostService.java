package com.nathanielhu.fswd.blog;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads and changes blog posts. Used by both the Blog page and the REST API.
 * Who may change posts is decided in {@code SecurityConfig}, not here.
 */
@Service
@Transactional(readOnly = true)
public class BlogPostService {

    // The id breaks ties between posts created at the same instant
    private static final Sort NEWEST_FIRST = Sort.by("createdAt", "id").descending();

    private final BlogPostRepository repository;

    public BlogPostService(BlogPostRepository repository) {
        this.repository = repository;
    }

    /** All posts, newest first. */
    public List<BlogPost> findAll() {
        return repository.findAll(NEWEST_FIRST);
    }

    public Optional<BlogPost> findById(long id) {
        return repository.findById(id);
    }

    @Transactional
    public BlogPost add(BlogPostRequest request) {
        return repository.save(request.toEntity());
    }

    /**
     * Replaces the post's values, or returns empty if there's no post with that id.
     * Hibernate tracks the loaded post and writes the UPDATE, so no save() call is needed.
     */
    @Transactional
    public Optional<BlogPost> update(long id, BlogPostRequest request) {
        return repository.findById(id).map(post -> {
            request.applyTo(post);
            return post;
        });
    }

    /** Deletes the post; returns false if there was no post with that id. */
    @Transactional
    public boolean delete(long id) {
        if (!repository.existsById(id)) {
            return false;
        }
        repository.deleteById(id);
        return true;
    }
}

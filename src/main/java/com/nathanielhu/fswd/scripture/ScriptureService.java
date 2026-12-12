package com.nathanielhu.fswd.scripture;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Picks random scriptures and saves new ones. Used by both the Scripture page and
 * the REST API, so they behave the same way.
 */
@Service
@Transactional(readOnly = true)
public class ScriptureService {

    private static final Sort BY_ID = Sort.by("id");

    private final ScriptureRepository repository;

    public ScriptureService(ScriptureRepository repository) {
        this.repository = repository;
    }

    /** A random scripture, or empty if none have been added yet. */
    public Optional<Scripture> random() {
        return random(null);
    }

    /**
     * A random scripture other than {@code excludeId} (used by "Show another" so the
     * same one doesn't come up twice in a row). If that's the only one, it is returned.
     */
    public Optional<Scripture> random(Long excludeId) {
        if (excludeId != null) {
            long others = repository.countByIdNot(excludeId);
            if (others > 0) {
                return repository.findByIdNot(excludeId, randomRow(others)).stream().findFirst();
            }
        }
        long total = repository.count();
        if (total == 0) {
            return Optional.empty();
        }
        return repository.findAll(randomRow(total)).stream().findFirst();
    }

    // Counts the rows, then fetches the row at a random position as a one-item page.
    // Works on any database; MongoDB or PostgreSQL could do this in a single query.
    private static Pageable randomRow(long rowCount) {
        int index = (int) ThreadLocalRandom.current().nextLong(rowCount);
        return PageRequest.of(index, 1, BY_ID);
    }

    public Optional<Scripture> findById(long id) {
        return repository.findById(id);
    }

    public List<Scripture> findAll() {
        return repository.findAll(BY_ID);
    }

    @Transactional
    public Scripture add(ScriptureRequest request) {
        return repository.save(request.toEntity());
    }

    /**
     * Replaces the scripture's values, or returns empty if there's no scripture with that id.
     * No save() call is needed: the entity was loaded in this transaction, so Hibernate
     * tracks it and writes an UPDATE for the changed fields when the method returns.
     */
    @Transactional
    public Optional<Scripture> update(long id, ScriptureRequest request) {
        return repository.findById(id).map(scripture -> {
            request.applyTo(scripture);
            return scripture;
        });
    }

    /** Deletes the scripture; returns false if there was no scripture with that id. */
    @Transactional
    public boolean delete(long id) {
        if (!repository.existsById(id)) {
            return false;
        }
        repository.deleteById(id);
        return true;
    }
}

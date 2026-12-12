package com.nathanielhu.fswd.scripture;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;

/**
 * One favourite scripture, stored as a row in the {@code scripture} table.
 * Hibernate creates and updates the table from this class (see
 * {@code spring.jpa.hibernate.ddl-auto} in application.properties).
 */
@Entity
public class Scripture {

    // Column sizes, shared with ScriptureRequest's validation so the two can't drift apart
    static final int BOOK_MAX = 50;
    static final int TEXT_MAX = 2000;
    static final int TRANSLATION_MAX = 20;
    static final int NOTE_MAX = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = BOOK_MAX)
    private String book;

    @Column(nullable = false)
    private int chapter;

    @Column(nullable = false)
    private int verseStart;

    // Null for a single verse; set for a range such as John 3:16-17
    private Integer verseEnd;

    @Column(nullable = false, length = TEXT_MAX)
    private String text;

    @Column(length = TRANSLATION_MAX)
    private String translation;

    @Column(length = NOTE_MAX)
    private String note;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    // JPA needs a no-argument constructor to build objects from database rows
    protected Scripture() {
    }

    public Scripture(String book, int chapter, int verseStart, Integer verseEnd,
            String text, String translation, String note) {
        this.book = book;
        this.chapter = chapter;
        this.verseStart = verseStart;
        this.verseEnd = verseEnd;
        this.text = text;
        this.translation = translation;
        this.note = note;
    }

    /**
     * Replaces every editable value (the id and createdAt never change). There's no need to
     * call save() afterwards: inside a transaction, Hibernate notices the changed fields and
     * writes an UPDATE when the transaction commits.
     */
    public void update(String book, int chapter, int verseStart, Integer verseEnd,
            String text, String translation, String note) {
        this.book = book;
        this.chapter = chapter;
        this.verseStart = verseStart;
        this.verseEnd = verseEnd;
        this.text = text;
        this.translation = translation;
        this.note = note;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    /** The reference as it's usually written, e.g. "John 3:16" or "John 3:16-17". */
    public String reference() {
        String verses = (verseEnd == null || verseEnd == verseStart)
                ? String.valueOf(verseStart)
                : verseStart + "-" + verseEnd;
        return book + " " + chapter + ":" + verses;
    }

    public Long getId() {
        return id;
    }

    public String getBook() {
        return book;
    }

    public int getChapter() {
        return chapter;
    }

    public int getVerseStart() {
        return verseStart;
    }

    public Integer getVerseEnd() {
        return verseEnd;
    }

    public String getText() {
        return text;
    }

    public String getTranslation() {
        return translation;
    }

    public String getNote() {
        return note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

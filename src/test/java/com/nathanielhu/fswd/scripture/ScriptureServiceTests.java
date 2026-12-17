package com.nathanielhu.fswd.scripture;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

// @DataJpaTest starts only the database layer (no web server) and rolls back after each test
@DataJpaTest
@Import(ScriptureService.class)
class ScriptureServiceTests {

    @Autowired
    private ScriptureRepository repository;

    @Autowired
    private ScriptureService service;

    @Test
    void randomIsEmptyWhenThereAreNoScriptures() {
        assertThat(service.random()).isEmpty();
        assertThat(service.random(1L)).isEmpty();
    }

    @Test
    void randomEventuallyReturnsEveryScripture() {
        Scripture a = save("Genesis", 1, 1);
        Scripture b = save("Psalms", 23, 1);
        Scripture c = save("John", 3, 16);

        Set<Long> seen = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            seen.add(service.random().orElseThrow().getId());
        }
        assertThat(seen).containsExactlyInAnyOrder(a.getId(), b.getId(), c.getId());
    }

    @Test
    void randomNeverReturnsTheExcludedScriptureWhenThereAreOthers() {
        Scripture a = save("Genesis", 1, 1);
        save("Psalms", 23, 1);
        save("John", 3, 16);

        for (int i = 0; i < 100; i++) {
            assertThat(service.random(a.getId()).orElseThrow().getId()).isNotEqualTo(a.getId());
        }
    }

    @Test
    void randomReturnsTheExcludedScriptureWhenItIsTheOnlyOne() {
        Scripture only = save("John", 3, 16);

        assertThat(service.random(only.getId())).get().extracting(Scripture::getId).isEqualTo(only.getId());
    }

    @Test
    void addCleansUpTextAndSetsCreatedAt() {
        Scripture saved = service.add(new ScriptureRequest(
                "  John ", 3, 16, 17, "  For God so loved the world... ", " ", null));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getBook()).isEqualTo("John");
        assertThat(saved.getText()).isEqualTo("For God so loved the world...");
        assertThat(saved.getTranslation()).isNull();
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.reference()).isEqualTo("John 3:16-17");
    }

    @Test
    void updateReplacesTheValuesButKeepsTheIdAndCreatedAt() {
        Scripture original = service.add(new ScriptureRequest("Jon", 3, 16, null, "Typo", "KJV", "Old note"));
        var createdAt = original.getCreatedAt();

        var request = new ScriptureRequest(" John ", 3, 16, 17, " For God so loved the world... ", "NIV", null);
        Scripture updated = service.update(original.getId(), request).orElseThrow();
        repository.flush(); // Send the UPDATE to the database now, so a mistake in it would fail this test

        assertThat(updated.getId()).isEqualTo(original.getId());
        assertThat(updated.getCreatedAt()).isEqualTo(createdAt);
        assertThat(updated.reference()).isEqualTo("John 3:16-17");
        assertThat(updated.getText()).isEqualTo("For God so loved the world...");
        assertThat(updated.getTranslation()).isEqualTo("NIV");
        assertThat(updated.getNote()).isNull();
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void updateIsEmptyForAnUnknownId() {
        assertThat(service.update(999_999L, new ScriptureRequest("John", 3, 16, null, "Text", null, null))).isEmpty();
    }

    @Test
    void deleteRemovesTheScriptureAndReportsWhetherItExisted() {
        Scripture scripture = save("John", 3, 16);

        assertThat(service.delete(scripture.getId())).isTrue();
        assertThat(repository.existsById(scripture.getId())).isFalse();
        assertThat(service.delete(scripture.getId())).isFalse();
    }

    @Test
    void referenceShowsASingleVerseWithoutARange() {
        assertThat(new Scripture("Psalms", 23, 1, null, "text", null, null).reference()).isEqualTo("Psalms 23:1");
        assertThat(new Scripture("Psalms", 23, 1, 1, "text", null, null).reference()).isEqualTo("Psalms 23:1");
    }

    private Scripture save(String book, int chapter, int verse) {
        return repository.save(new Scripture(book, chapter, verse, null, "Text of " + book, "KJV", null));
    }
}

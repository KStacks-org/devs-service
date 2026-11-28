package org.kstacks.devs.media.application;

import jakarta.persistence.EntityManager;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kstacks.devs.content.domain.ContentKind;
import org.kstacks.devs.content.domain.ContentUnitEntity;
import org.kstacks.devs.content.domain.ContentVisibility;
import org.kstacks.devs.content.domain.LearningContentEntity;
import org.kstacks.devs.content.domain.LearningContentRepository;
import org.kstacks.devs.media.api.MediaDtos;
import org.kstacks.devs.media.domain.MediaAssetEntity;
import org.kstacks.devs.media.domain.MediaAssetRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Verifies media replacement and rollback against the real migrated schema. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MediaReplacementDatabaseTests {
    @Autowired private MediaReplacementService service;
    @Autowired private LearningContentRepository contents;
    @Autowired private MediaAssetRepository mediaRepository;
    @Autowired private EntityManager entityManager;

    private LearningContentEntity content;
    private MediaAssetEntity originalAsset;
    private MediaAssetEntity replacementAsset;
    private ContentUnitEntity unit;

    @BeforeEach
    void initializeEntities() {
        content = LearningContentEntity.draft(
                "media-versioning-" + UUID.randomUUID(),
                ContentKind.SERIES,
                ContentVisibility.PUBLIC,
                "Media versioning",
                "Media versioning test"
        );

        originalAsset = MediaAssetEntity.staticHls(
                "pilots/media-versioning/original/master.m3u8",
                60,
                null,
                "v1",
                List.of()
        );

        replacementAsset = MediaAssetEntity.staticHls(
                "pilots/media-versioning/replacement/master.m3u8",
                90,
                null,
                "v1",
                List.of()
        );

        unit = new ContentUnitEntity(
                "lesson",
                1,
                "Lesson",
                null,
                null,
                null,
                originalAsset
        );

        mediaRepository.save(originalAsset);
        mediaRepository.save(replacementAsset);
        content.addUnit(unit);

        content = contents.saveAndFlush(content);
        unit = content.getUnits().getFirst();
    }

    @Test
    void replacesAndRollsBackAReadyLessonMediaWithRetainedVersions() {
        var replaced = service.replace(
                content.getId(),
                unit.getId(),
                new MediaDtos.MediaReplacementRequest(replacementAsset.getId())
        );

        assertThat(replaced.mediaId()).isEqualTo(replacementAsset.getId());
        entityManager.clear();

        var currentAfterReplace = entityManager.find(ContentUnitEntity.class, unit.getId());
        assertThat(currentAfterReplace.getMedia().getId()).isEqualTo(replacementAsset.getId());

        var retained = mediaRepository.findByRetainedForUnitIdOrderByCreatedAtDesc(unit.getId());
        assertThat(retained).extracting(MediaAssetEntity::getId).containsExactly(originalAsset.getId());
        assertThat(retained.getFirst().getDeletedAt()).isNotNull();

        var versions = service.rollback(content.getId(), unit.getId(), originalAsset.getId());

        assertThat(versions).filteredOn(MediaDtos.MediaVersion::current)
            .extracting(MediaDtos.MediaVersion::mediaId).containsExactly(originalAsset.getId());
        entityManager.clear();

        var currentAfterRollback = entityManager.find(ContentUnitEntity.class, unit.getId());
        assertThat(currentAfterRollback.getMedia().getId()).isEqualTo(originalAsset.getId());
        assertThat(mediaRepository.findByRetainedForUnitIdOrderByCreatedAtDesc(unit.getId()))
            .extracting(MediaAssetEntity::getId).containsExactly(replacementAsset.getId());
    }

    @Test
    void rejectsReplacingAndRollingBackDeletedUnit() {
        assertReplacingAndRollingBackThrowsHttpConflict(() -> unit.softDelete(Duration.ofDays(7)));
    }

    @Test
    void rejectsReplacingAndRollingBackDeletedContent() {
        assertReplacingAndRollingBackThrowsHttpConflict(() -> content.softDelete(Duration.ofDays(7)));
    }

    @Test
    void rejectsReplacingAndRollingBackPurgedUnit() {
        assertReplacingAndRollingBackThrowsHttpConflict(() -> {
            unit.softDelete(Duration.ZERO);
            unit.claimForPurge(Instant.now());
        });
    }

    @Test
    void rejectsReplacingAndRollingBackPurgedContent() {
        assertReplacingAndRollingBackThrowsHttpConflict(() -> {
            content.softDelete(Duration.ZERO);
            content.claimForPurge(Instant.now());
        });
    }

    private void assertReplacingAndRollingBackThrowsHttpConflict(Runnable entityOperation) {
        entityOperation.run();
        entityManager.flush();
        entityManager.clear();

        assertConflict(() -> service.replace(
                content.getId(),
                unit.getId(),
                new MediaDtos.MediaReplacementRequest(replacementAsset.getId())
        ));
        assertConflict(() -> service.rollback(content.getId(), unit.getId(), originalAsset.getId()));
    }

    private void assertConflict(ThrowingCallable operation) {
        assertThatThrownBy(operation)
                .isInstanceOfSatisfying(
                ResponseStatusException.class,
                ex -> {
                    assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getReason()).contains("Trashed");
                }
                );
    }
}

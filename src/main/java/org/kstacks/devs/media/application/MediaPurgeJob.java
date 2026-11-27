package org.kstacks.devs.media.application;

import org.kstacks.devs.config.MediaProperties;
import org.kstacks.devs.media.domain.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;

@Component
public class MediaPurgeJob {
    private static final Logger log = LoggerFactory.getLogger(MediaPurgeJob.class);

    private final MediaAssetRepository repository;
    private final CaptionUploadRepository captionUploads;
    private final ObjectStorage storage;
    private final StaticHlsLocationResolver staticHlsLocations;
    private final MediaProperties properties;

    public MediaPurgeJob(
        MediaAssetRepository repository,
        CaptionUploadRepository captionUploads,
        ObjectStorage storage,
        StaticHlsLocationResolver staticHlsLocations,
        MediaProperties properties
    ) {
        this.repository = repository;
        this.captionUploads = captionUploads;
        this.storage = storage;
        this.staticHlsLocations = staticHlsLocations;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${devs.media.purge-delay:PT1H}")
    @Transactional
    public void purgeExpired() {
        for (MediaAssetEntity media : repository.findExpiredForPurge(Instant.now(), MediaStatus.DELETED)) {
            try {
                cleanupObjects(media);
                cleanupCaptionUploads(media);
                repository.delete(media);
            } catch (RuntimeException exception) {
                log.warn("Media purge failed for {} and will be retried", media.getId(), exception);
            }
        }

        Instant staleBefore = Instant.now().minus(properties.staleUploadAfter());
        for (CaptionUploadEntity upload : captionUploads.findByStatusInAndCreatedAtLessThanEqual(
                Set.of(CaptionUploadStatus.COMPLETED, CaptionUploadStatus.UPLOADING),
                staleBefore
        )) {
            try {
                String key = upload.getObjectKey();
                if (upload.getStatus() == CaptionUploadStatus.COMPLETED || storage.exists(key)) {
                    storage.delete(key);
                }
                captionUploads.delete(upload);
            } catch (RuntimeException exception) {
                log.warn("Stale caption cleanup failed for {} and will be retried", upload.getId(), exception);
            }
        }
    }

    private void cleanupObjects(MediaAssetEntity media) {
        if (media.getPlaybackPath() == null) {
            throw new IllegalStateException("Static HLS media has no playback manifest path");
        }
        storage.deletePrefix(staticHlsLocations.packagePrefix(media.getPlaybackPath()));
    }

    private void cleanupCaptionUploads(MediaAssetEntity media) {
        for (CaptionUploadEntity upload : captionUploads.findByMediaId(media.getId())) {
            storage.delete(upload.getObjectKey());
            captionUploads.delete(upload);
        }
    }
}

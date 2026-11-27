package org.kstacks.devs.media.infrastructure;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.kstacks.devs.config.MediaProperties;
import org.kstacks.devs.config.R2Properties;
import org.kstacks.devs.config.StaticHlsProperties;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class R2ConfigurationTests {
    @Mock private S3Client client;
    @Mock private S3Presigner presigner;

    private final R2Configuration configuration = new R2Configuration();
    private final MediaProperties mediaProperties = new MediaProperties(1_000, 20);
    private final StaticHlsProperties staticHlsProperties = new StaticHlsProperties(
        true, URI.create("https://video.example.test/"), "lessons", Duration.ofSeconds(10)
    );

    @Test
    void createsObjectStorageWhenBucketIsConfigured() {
        R2Properties r2 = new R2Properties(
                true,
                "https://r2.example.test",
                "auto",
                "devs-media",
                "key",
                "secret");

        var storage = configuration.r2ObjectStorage(client, presigner, r2, mediaProperties, staticHlsProperties);

        assertThat(storage).isNotNull();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void rejectsMissingBucketWhenCreatingObjectStorage(String bucket) {
        var r2 = new R2Properties(
                true,
                "https://r2.example.test",
                "auto",
                bucket,
                "key",
                "secret"
        );

        assertThatThrownBy(() -> configuration.r2ObjectStorage(
            client, presigner, r2, mediaProperties, staticHlsProperties
        ))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("R2 Bucket is required when R2 is enabled");
    }

    @Test
    void rejectsMissingClientConfiguration() {
        assertThatThrownBy(() -> configuration.r2Client(
            new R2Properties(
                    true,
                    " ",
                    "auto",
                    "devs-media",
                    "key",
                    "secret"
            )
        ))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("R2 endpoint");

        assertThatThrownBy(() -> configuration.r2Client(
            new R2Properties(
                    true,
                    "https://r2.example.test",
                    "",
                    "devs-media",
                    "key",
                    "secret"
            )
        ))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("R2 region");

        assertThatThrownBy(() -> configuration.r2Client(
            new R2Properties(
                    true,
                    "https://r2.example.test",
                    "auto",
                    "devs-media",
                    "",
                    "secret"
            )
        ))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("R2 access key");

        assertThatThrownBy(() -> configuration.r2Client(
            new R2Properties(
                    true,
                    "https://r2.example.test",
                    "auto",
                    "devs-media",
                    "key",
                    " "
            )
        ))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("R2 secret key");
    }
}

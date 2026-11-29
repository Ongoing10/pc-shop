package com.pcshop.media.domain;

import com.pcshop.kernel.DomainException;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Luật bucket và quyền trên file, kiểm tra thẳng trên domain. */
class MediaFileTest {

    private static final Actor CUSTOMER = new Actor(UUID.randomUUID(), Set.of("CUSTOMER"), Set.of());
    private static final Actor EDITOR = new Actor(UUID.randomUUID(), Set.of("STAFF"), Set.of("product:write", "knowledge:write"));

    @Test
    void mimeComesFromExtensionNotFromClient() {
        MediaFile f = MediaFile.accept("avatars", CUSTOMER, "me.PNG", 1000, 2);
        assertThat(f.mimeType()).isEqualTo("image/png");
        assertThat(f.objectKey()).endsWith(".png");
        assertThatThrownBy(() -> MediaFile.accept("avatars", CUSTOMER, "x.svg", 10, 2)).isInstanceOf(DomainException.class);
    }

    @Test
    void bucketRulesApply() {
        assertThatThrownBy(() -> MediaFile.accept("products", CUSTOMER, "a.png", 10, 2))
                .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.kind()).isEqualTo(DomainException.Kind.FORBIDDEN));
        assertThatThrownBy(() -> MediaFile.accept("avatars", CUSTOMER, "a.png", 3L * 1024 * 1024, 2))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> MediaFile.accept("nope", CUSTOMER, "a.png", 10, 2)).isInstanceOf(DomainException.class);
    }

    @Test
    void internalFilesNeedKnowledgePermission() {
        MediaFile doc = MediaFile.accept("knowledge-docs", EDITOR, "guide.pdf", 10, 2);
        assertThatThrownBy(() -> doc.requireReadableBy(null)).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> doc.requireReadableBy(CUSTOMER)).isInstanceOf(DomainException.class);
        doc.requireReadableBy(EDITOR);
        assertThatThrownBy(() -> doc.requireDeletableBy(CUSTOMER)).isInstanceOf(DomainException.class);
    }
}

package com.pcshop.ai.domain;

import com.pcshop.kernel.DomainException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class KnowledgeRulesTest {

    @Test
    void fingerprintChangesWithModelOrContent() {
        String a = KnowledgeRules.fingerprint("bge-m3", "CPU", "nội dung", Map.of("sku", "CPU-1"));
        assertThat(KnowledgeRules.fingerprint("bge-m3", "CPU", "nội dung", Map.of("sku", "CPU-1"))).isEqualTo(a);
        assertThat(KnowledgeRules.fingerprint("gemini", "CPU", "nội dung", Map.of("sku", "CPU-1"))).isNotEqualTo(a);
        assertThat(KnowledgeRules.fingerprint("bge-m3", "CPU", "khác", Map.of("sku", "CPU-1"))).isNotEqualTo(a);
    }

    @Test
    void hybridScoreWeighsVectorMore() {
        assertThat(KnowledgeRules.hybridScore(1, 0)).isEqualTo(0.7);
        assertThat(KnowledgeRules.hybridScore(0, 1)).isEqualTo(0.3);
    }

    /** Giá và tồn kho không bao giờ vào kho tri thức (luôn lấy realtime qua tool). */
    @Test
    void productTextHasNoPriceOrStock() {
        ProductKnowledge p = new ProductKnowledge("GPU-1", "RTX 4070", "GPU", "MSI", "Card đồ họa", null,
                Map.of("vram_gb", 12), Map.of("tdp_w", 200), List.of("gaming"), 36);
        assertThat(p.text()).contains("GPU-1").contains("Bảo hành: 36 tháng").doesNotContain("Giá").doesNotContain("Tồn");
        assertThat(p.metadata()).containsEntry("category", "GPU");
    }

    @Test
    void sessionIdAndFeedbackRules() {
        assertThat(ChatRules.sessionIdOrNew(null)).hasSize(36);
        assertThatThrownBy(() -> ChatRules.sessionIdOrNew("x y")).isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> ChatRules.checkFeedback(0)).isInstanceOf(DomainException.class);
    }
}

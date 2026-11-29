package com.pcshop.ai.application;

import com.pcshop.ai.application.port.out.AiPorts.ProductCatalogPort;
import com.pcshop.ai.application.port.out.KnowledgeStore;
import com.pcshop.ai.domain.ProductKnowledge;
import com.pcshop.ai.domain.SourceType;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Đưa sản phẩm của catalog vào kho tri thức: mỗi sản phẩm ACTIVE là MỘT đoạn (source PRODUCT, source_ref = SKU),
 * nội dung theo {@link ProductKnowledge} (không có giá / tồn kho).
 * Dùng chung cho API đồng bộ toàn bộ và consumer product.updated / product.hidden.
 */
@ApplicationScoped
public class ProductIndexer {

    private static final Logger LOG = Logger.getLogger(ProductIndexer.class);
    private static final int PAGE_SIZE = 100;

    public record SyncResult(int total, int indexed, int skipped, int removed) {
    }

    @Inject
    ProductCatalogPort catalog;

    @Inject
    IngestionService ingestion;

    @Inject
    KnowledgeStore store;

    /**
     * Đồng bộ toàn bộ: index mọi sản phẩm ACTIVE (bỏ qua cái không đổi nội dung) và gỡ sản phẩm không còn ACTIVE.
     * Dùng để nạp ban đầu, hoặc bù khi catalog gửi event không thành (catalog không có outbox).
     */
    public SyncResult syncAll(UUID by) throws Exception {
        Set<String> activeSkus = new HashSet<>();
        int indexed = 0;
        int skipped = 0;
        int page = 0;
        ProductCatalogPort.Page current;
        do {
            current = catalog.activePage(page++, PAGE_SIZE);
            for (ProductKnowledge p : current.items()) {
                activeSkus.add(p.sku());
                if (index(p, by).skipped()) {
                    skipped++;
                } else {
                    indexed++;
                }
            }
        } while (page < current.totalPages());

        int removed = 0;
        for (String sku : store.activeSourceRefs(SourceType.PRODUCT)) {
            if (!activeSkus.contains(sku) && store.archiveBySource(SourceType.PRODUCT, sku)) {
                removed++;
            }
        }
        return new SyncResult(activeSkus.size(), indexed, skipped, removed);
    }

    /**
     * Index lại một sản phẩm (event product.updated). Sản phẩm không còn đang bán thì gỡ khỏi kho tri thức, vì event
     * có thể đến trễ sau khi sản phẩm đã bị ẩn.
     */
    public void reindex(String sku) throws Exception {
        Optional<ProductKnowledge> product = catalog.active(sku);
        if (product.isEmpty()) {
            remove(sku);
            return;
        }
        IngestionService.IngestResult r = index(product.get(), null);
        LOG.infof("Sản phẩm %s: %s", sku, r.skipped() ? "nội dung không đổi, bỏ qua" : "đã index lại");
    }

    /** Gỡ sản phẩm khỏi kho tri thức (event product.hidden). Gọi lại nhiều lần vẫn an toàn. */
    public void remove(String sku) throws Exception {
        if (store.archiveBySource(SourceType.PRODUCT, sku)) {
            LOG.infof("Đã gỡ sản phẩm %s khỏi kho tri thức", sku);
        }
    }

    private IngestionService.IngestResult index(ProductKnowledge p, UUID by) throws Exception {
        return ingestion.ingest(p.name(), SourceType.PRODUCT, p.sku(), p.text(), p.metadata(), false, by);
    }
}

package com.pcshop.catalog.adapter.out.persistence;

import com.mongodb.ErrorCategory;
import com.mongodb.MongoWriteException;
import com.pcshop.catalog.application.port.out.ProcessedEvents;
import com.pcshop.catalog.application.port.out.ProductRepository;
import com.pcshop.catalog.domain.product.PriceChange;
import com.pcshop.catalog.domain.product.Product;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.bson.Document;

import java.time.Instant;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Aggregate Product trên collection products (+ price_histories, processed_events). */
@ApplicationScoped
public class MongoProductRepository implements ProductRepository, ProcessedEvents {

    @Inject
    MongoRepositories.ProductRepository products;

    @Inject
    MongoRepositories.PriceHistoryRepository priceHistories;

    @Override
    public Optional<Product> findBySku(String sku) {
        return products.findBySku(sku).map(DocumentMapper::toDomain);
    }

    @Override
    public List<Product> findBySkus(Collection<String> skus) {
        return products.findBySkus(skus).stream().map(DocumentMapper::toDomain).toList();
    }

    @Override
    public List<Product> findByCategory(String categoryCode, Integer status, int limit) {
        return products.findForExport(categoryCode, status, limit).stream().map(DocumentMapper::toDomain).toList();
    }

    @Override
    public boolean existsBySlugExcept(String slug, String exceptSku) {
        return products.existsBySlugExcept(slug, exceptSku);
    }

    @Override
    public Product insert(Product product) {
        ProductDocument doc = DocumentMapper.toDocument(product);
        products.persist(doc);
        return DocumentMapper.toDomain(doc);
    }

    @Override
    public List<Product> insertAll(List<Product> list) {
        List<ProductDocument> docs = list.stream().map(DocumentMapper::toDocument).toList();
        products.persist(docs);
        return docs.stream().map(DocumentMapper::toDomain).toList();
    }

    @Override
    public void saveEditable(Product product) {
        products.updateEditable(DocumentMapper.toDocument(product));
    }

    @Override
    public void recordPrice(PriceChange c) {
        PriceHistoryDocument h = new PriceHistoryDocument();
        h.productId = DocumentMapper.objectId(c.productId());
        h.sku = c.sku();
        h.oldPrice = c.oldPrice();
        h.newPrice = c.newPrice();
        h.reason = c.reason();
        h.changedBy = c.changedBy();
        h.changedAt = c.changedAt();
        priceHistories.persist(h);
    }

    @Override
    public void addSold(String sku, int delta) {
        products.incrementSoldCount(sku, delta);
    }

    @Override
    public boolean updateRating(String productId, double average, long count, Instant computedAt) {
        return products.updateRating(productId, average, count, Date.from(computedAt));
    }

    /** Collection processed_events, _id = eventId (insert trùng khóa = đã xử lý). */
    @Override
    public boolean markProcessed(UUID eventId) {
        try {
            products.mongoDatabase().getCollection("processed_events")
                    .insertOne(new Document("_id", eventId.toString())
                            .append("consumer", "catalog-service")
                            .append("processed_at", new Date()));
            return true;
        } catch (MongoWriteException e) {
            if (e.getError().getCategory() == ErrorCategory.DUPLICATE_KEY) {
                return false;
            }
            throw e;
        }
    }
}

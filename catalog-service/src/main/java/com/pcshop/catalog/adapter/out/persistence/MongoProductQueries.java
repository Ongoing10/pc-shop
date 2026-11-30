package com.pcshop.catalog.adapter.out.persistence;

import com.mongodb.client.MongoCollection;
import com.pcshop.catalog.application.port.out.ProductQueries;
import com.pcshop.catalog.application.view.Facets;
import com.pcshop.catalog.application.view.PriceHistoryView;
import com.pcshop.catalog.application.view.ProductFilter;
import com.pcshop.catalog.application.view.ProductView;
import com.pcshop.catalog.domain.product.ProductStatus;
import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.contracts.PageResponse;
import io.quarkus.mongodb.panache.PanacheQuery;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.bson.types.Decimal128;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Read model sản phẩm. Bộ lọc động dựng bằng Document của Mongo (tham số đều đi qua giá trị, không ghép chuỗi
 * query nên không bị chèn toán tử).
 */
@ApplicationScoped
public class MongoProductQueries implements ProductQueries {

    private static final int ACTIVE = ProductStatus.ACTIVE.code();

    @Inject
    MongoRepositories.ProductRepository products;

    @Inject
    MongoRepositories.PriceHistoryRepository priceHistories;

    @Override
    public PageResponse<ProductView> searchActive(ProductFilter f, int page, int size) {
        Document query = new Document("status", ACTIVE);
        putIfPresent(query, "category_code", f.category());
        putIfPresent(query, "brand_code", f.brand());
        Document price = new Document();
        if (f.minPrice() != null) {
            price.append("$gte", new Decimal128(f.minPrice()));
        }
        if (f.maxPrice() != null) {
            price.append("$lte", new Decimal128(f.maxPrice()));
        }
        if (!price.isEmpty()) {
            query.append("price", price);
        }
        List<Document> and = new ArrayList<>();
        if (notBlank(f.socket())) {
            and.add(anyOf("compat.socket", "compat.supported_sockets", f.socket()));
        }
        if (notBlank(f.memoryType())) {
            // CPU khai danh sách memory_types, mainboard/RAM khai một memory_type
            and.add(anyOf("compat.memory_type", "compat.memory_types", f.memoryType()));
        }
        if (notBlank(f.formFactor())) {
            // mainboard/PSU khai form_factor, case khai danh sách supported_form_factors
            and.add(anyOf("compat.form_factor", "compat.supported_form_factors", f.formFactor()));
        }
        if (!and.isEmpty()) {
            query.append("$and", and);
        }
        return page(products.find(query, sortOf(f.sort())), page, size);
    }

    @Override
    public PageResponse<ProductView> fullText(String q, int page, int size) {
        Document query = new Document("$text", new Document("$search", q)).append("status", ACTIVE);
        Document sort = new Document("score", new Document("$meta", "textScore"));
        return page(products.find(query, sort), page, size);
    }

    @Override
    public Facets facets(String category) {
        Document filter = new Document("status", ACTIVE);
        putIfPresent(filter, "category_code", category);
        MongoCollection<ProductDocument> col = products.mongoCollection();

        List<String> brandCodes = col.distinct("brand_code", filter, String.class).into(new ArrayList<>());
        brandCodes.removeIf(b -> b == null);
        brandCodes.sort(String::compareTo);

        ProductDocument cheapest = products.find(filter, new Document("price", 1)).firstResult();
        ProductDocument priciest = products.find(filter, new Document("price", -1)).firstResult();
        Facets.PriceRange range = new Facets.PriceRange(cheapest == null ? null : cheapest.price,
                priciest == null ? null : priciest.price);

        Map<String, List<String>> compat = new LinkedHashMap<>();
        putFacet(compat, "socket", col, filter, "compat.socket", "compat.supported_sockets");
        putFacet(compat, "memoryType", col, filter, "compat.memory_type", "compat.memory_types");
        putFacet(compat, "formFactor", col, filter, "compat.form_factor", "compat.supported_form_factors");
        return new Facets(brandCodes, range, compat);
    }

    @Override
    public PageResponse<ProductView> adminSearch(Integer status, String category, String q, int page, int size) {
        Document query = new Document();
        if (status != null) {
            query.append("status", status);
        }
        putIfPresent(query, "category_code", category);
        if (notBlank(q)) {
            Document regex = new Document("$regex", Pattern.quote(q.trim())).append("$options", "i");
            query.append("$or", List.of(new Document("name", regex), new Document("sku", regex)));
        }
        return page(products.find(query, new Document("updated_at", -1).append("sku", 1)), page, size);
    }

    @Override
    public Optional<ProductView> activeBySku(String sku) {
        return products.findActiveBySku(sku).map(d -> ProductView.of(DocumentMapper.toDomain(d)));
    }

    @Override
    public List<PriceHistoryView> priceHistory(String sku, int limit) {
        return priceHistories.listBySku(sku, limit).stream()
                .map(h -> new PriceHistoryView(DocumentMapper.hex(h.id), DocumentMapper.hex(h.productId), h.sku,
                        h.oldPrice, h.newPrice, h.reason, h.changedBy, h.changedAt))
                .toList();
    }

    // ------------------------------------------------------------------

    private static Document sortOf(String sort) {
        if (!notBlank(sort)) {
            return new Document("price", 1);
        }
        String[] parts = sort.split(",");
        String field = switch (parts[0].trim()) {
            case "price" -> "price";
            case "name" -> "name";
            case "newest", "createdAt", "created_at" -> "created_at";
            case "sold", "soldCount", "sold_count" -> "sold_count";
            case "rating", "ratingAvg", "rating_avg" -> "rating_avg";
            default -> throw new BusinessException(ErrorCode.BAD_REQUEST,
                    "sort không hợp lệ: " + sort + " (price|name|newest|sold|rating, asc|desc)");
        };
        boolean desc = parts.length > 1 ? "desc".equalsIgnoreCase(parts[1].trim())
                : !field.equals("price") && !field.equals("name");
        return new Document(field, desc ? -1 : 1).append("sku", 1);
    }

    private static PageResponse<ProductView> page(PanacheQuery<ProductDocument> query, int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        List<ProductView> content = query.page(Page.of(safePage, safeSize)).list().stream()
                .map(d -> ProductView.of(DocumentMapper.toDomain(d))).toList();
        return PageResponse.of(content, safePage, safeSize, query.count());
    }

    private static Document anyOf(String singleField, String listField, String value) {
        // field mảng so sánh bằng với một phần tử là khớp nếu mảng chứa phần tử đó
        return new Document("$or", List.of(new Document(singleField, value), new Document(listField, value)));
    }

    private static void putFacet(Map<String, List<String>> facets, String name, MongoCollection<ProductDocument> col,
                                 Bson filter, String... fields) {
        TreeSet<String> values = new TreeSet<>();
        for (String field : fields) {
            col.distinct(field, filter, String.class).forEach(v -> {
                if (v != null) {
                    values.add(v);
                }
            });
        }
        if (!values.isEmpty()) {
            facets.put(name, List.copyOf(values));
        }
    }

    private static void putIfPresent(Document query, String field, String value) {
        if (notBlank(value)) {
            query.append(field, value);
        }
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}

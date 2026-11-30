package com.pcshop.catalog.adapter.out.persistence;

import com.pcshop.catalog.domain.build.PcBuild;
import com.pcshop.catalog.domain.category.Brand;
import com.pcshop.catalog.domain.category.Category;
import com.pcshop.catalog.domain.category.SpecField;
import com.pcshop.catalog.domain.compatibility.CompatibilityReport;
import com.pcshop.catalog.domain.compatibility.CompatibilityRule;
import com.pcshop.catalog.domain.compatibility.RuleDefinition;
import com.pcshop.catalog.domain.compatibility.RuleType;
import com.pcshop.catalog.domain.product.Product;
import com.pcshop.catalog.domain.product.ProductDetails;
import com.pcshop.catalog.domain.product.ProductImage;
import com.pcshop.catalog.domain.product.ProductStatus;
import org.bson.Document;
import org.bson.types.ObjectId;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Chuyển đổi giữa document Mongo và aggregate của domain. specs / compat là {@link Document} ở Mongo, {@link Map}
 * ở domain (Document vốn là một Map nên chép thẳng).
 */
final class DocumentMapper {

    private DocumentMapper() {
    }

    static String hex(ObjectId id) {
        return id == null ? null : id.toHexString();
    }

    static ObjectId objectId(String hex) {
        return hex == null ? null : new ObjectId(hex);
    }

    // ------------------------------------------------------------------ product

    static Product toDomain(ProductDocument d) {
        List<ProductImage> images = d.images == null ? null
                : d.images.stream().map(i -> new ProductImage(i.fileId, i.url, i.isPrimary)).toList();
        ProductDetails details = new ProductDetails(d.name, d.slug, d.categoryCode, d.brandCode, d.shortDescription,
                d.description, d.originalPrice, images, map(d.specs), map(d.compat), d.tags, d.warrantyMonths);
        return Product.restore(hex(d.id), d.sku, details, d.price,
                d.status == null ? ProductStatus.DRAFT : ProductStatus.of(d.status), d.ratingAvg, d.ratingCount,
                d.soldCount, d.createdBy, d.createdAt, d.updatedBy, d.updatedAt);
    }

    /** Document đầy đủ (dùng khi thêm mới, và để mã hóa các trường sửa được khi cập nhật). */
    static ProductDocument toDocument(Product p) {
        ProductDetails d = p.details();
        ProductDocument doc = new ProductDocument();
        doc.id = objectId(p.id());
        doc.sku = p.sku();
        doc.name = d.name();
        doc.slug = d.slug();
        doc.categoryCode = d.categoryCode();
        doc.brandCode = d.brandCode();
        doc.shortDescription = d.shortDescription();
        doc.description = d.description();
        doc.price = p.price();
        doc.originalPrice = d.originalPrice();
        doc.images = d.images() == null ? null : d.images().stream().map(i -> {
            ProductDocument.Image image = new ProductDocument.Image();
            image.fileId = i.fileId();
            image.url = i.url();
            image.isPrimary = i.isPrimary();
            return image;
        }).toList();
        doc.specs = d.specs() == null ? null : new Document(d.specs());
        doc.compat = d.compat() == null ? null : new Document(d.compat());
        doc.tags = d.tags();
        doc.warrantyMonths = d.warrantyMonths();
        doc.status = p.status().code();
        doc.ratingAvg = p.ratingAvg();
        doc.ratingCount = p.ratingCount();
        doc.soldCount = p.soldCount();
        doc.createdBy = p.createdBy();
        doc.createdAt = p.createdAt();
        doc.updatedBy = p.updatedBy();
        doc.updatedAt = p.updatedAt();
        return doc;
    }

    private static Map<String, Object> map(Document d) {
        return d == null ? null : new LinkedHashMap<>(d);
    }

    // ------------------------------------------------------------------ danh mục, thương hiệu

    static Category toDomain(CategoryDocument d) {
        List<SpecField> schema = d.specSchema == null ? null : d.specSchema.stream()
                .map(f -> new SpecField(f.key, f.label, f.group, f.type, f.required, f.unit, f.options)).toList();
        return Category.restore(hex(d.id), d.code, d.name, d.slug, d.pcSlot, d.sortOrder,
                Integer.valueOf(1).equals(d.isActive), schema, d.createdBy, d.createdAt, d.updatedBy, d.updatedAt);
    }

    static CategoryDocument toDocument(Category c) {
        CategoryDocument d = new CategoryDocument();
        d.id = objectId(c.id());
        d.code = c.code();
        d.name = c.name();
        d.slug = c.slug();
        d.pcSlot = c.pcSlot();
        d.sortOrder = c.sortOrder();
        d.isActive = c.isActive() ? 1 : 0;
        d.specSchema = c.specSchema() == null ? null : c.specSchema().stream().map(f -> {
            CategoryDocument.SpecField field = new CategoryDocument.SpecField();
            field.key = f.key();
            field.label = f.label();
            field.group = f.group();
            field.type = f.type();
            field.required = f.required();
            field.unit = f.unit();
            field.options = f.options();
            return field;
        }).toList();
        d.createdBy = c.createdBy();
        d.createdAt = c.createdAt();
        d.updatedBy = c.updatedBy();
        d.updatedAt = c.updatedAt();
        return d;
    }

    static Brand toDomain(BrandDocument d) {
        return Brand.restore(hex(d.id), d.code, d.name, d.slug, d.logoUrl, Integer.valueOf(1).equals(d.isActive),
                d.createdAt, d.updatedAt);
    }

    static BrandDocument toDocument(Brand b) {
        BrandDocument d = new BrandDocument();
        d.id = objectId(b.id());
        d.code = b.code();
        d.name = b.name();
        d.slug = b.slug();
        d.logoUrl = b.logoUrl();
        d.isActive = b.isActive() ? 1 : 0;
        d.createdAt = b.createdAt();
        d.updatedAt = b.updatedAt();
        return d;
    }

    // ------------------------------------------------------------------ luật tương thích

    static CompatibilityRule toDomain(CompatibilityRuleDocument d) {
        RuleDefinition def = new RuleDefinition(d.name, d.sourceCategory, d.targetCategory, RuleType.parse(d.ruleType),
                d.sourceField, d.targetField, d.margin, d.maxCount, d.severity, d.messageTemplate);
        return CompatibilityRule.restore(hex(d.id), d.code, def, Integer.valueOf(1).equals(d.isActive), d.createdAt,
                d.updatedAt);
    }

    static CompatibilityRuleDocument toDocument(CompatibilityRule r) {
        RuleDefinition def = r.definition();
        CompatibilityRuleDocument d = new CompatibilityRuleDocument();
        d.id = objectId(r.id());
        d.code = r.code();
        d.name = def.name();
        d.sourceCategory = def.sourceCategory();
        d.targetCategory = def.targetCategory();
        d.ruleType = def.ruleType().name();
        d.sourceField = def.sourceField();
        d.targetField = def.targetField();
        d.margin = def.margin();
        d.maxCount = def.maxCount();
        d.severity = def.severity();
        d.messageTemplate = def.messageTemplate();
        d.isActive = r.isActive() ? 1 : 0;
        d.createdAt = r.createdAt();
        d.updatedAt = r.updatedAt();
        return d;
    }

    // ------------------------------------------------------------------ cấu hình PC

    static PcBuild toDomain(PcBuildDocument d) {
        List<PcBuild.Item> items = d.items == null ? List.of() : d.items.stream()
                .map(i -> new PcBuild.Item(i.slot, i.productId, i.sku, i.name, i.quantity, i.priceAtTime)).toList();
        PcBuild.Compatibility compat = d.compatibilityResult == null ? null : new PcBuild.Compatibility(
                d.compatibilityResult.isCompatible, d.compatibilityResult.checkedAt,
                d.compatibilityResult.issues == null ? List.of() : d.compatibilityResult.issues.stream()
                        .map(i -> new CompatibilityReport.Issue(i.ruleCode, i.severity == null ? 1 : i.severity,
                                i.message))
                        .toList());
        return PcBuild.restore(hex(d.id), d.code, d.userId, d.name, d.purpose, d.budget, items, d.totalPrice,
                d.estimatedWattage, d.requiredWattage, compat, d.isAiGenerated, d.isPublic, d.createdAt, d.updatedAt);
    }

    static PcBuildDocument toDocument(PcBuild b) {
        PcBuildDocument d = new PcBuildDocument();
        d.id = objectId(b.id());
        d.code = b.code();
        d.userId = b.userId();
        d.name = b.name();
        d.purpose = b.purpose();
        d.budget = b.budget();
        d.items = b.items().stream().map(i -> {
            PcBuildDocument.Item item = new PcBuildDocument.Item();
            item.slot = i.slot();
            item.productId = i.productId();
            item.sku = i.sku();
            item.name = i.name();
            item.quantity = i.quantity();
            item.priceAtTime = i.priceAtTime();
            return item;
        }).toList();
        d.totalPrice = b.totalPrice();
        d.estimatedWattage = b.estimatedWattage();
        d.requiredWattage = b.requiredWattage();
        if (b.compatibility() != null) {
            PcBuildDocument.CompatibilityResult result = new PcBuildDocument.CompatibilityResult();
            result.isCompatible = b.compatibility().isCompatible();
            result.checkedAt = b.compatibility().checkedAt();
            result.issues = b.compatibility().issues().stream().map(i -> {
                PcBuildDocument.Issue issue = new PcBuildDocument.Issue();
                issue.ruleCode = i.ruleCode();
                issue.severity = i.severity();
                issue.message = i.message();
                return issue;
            }).toList();
            d.compatibilityResult = result;
        }
        d.isAiGenerated = b.aiGenerated();
        d.isPublic = b.isPublic();
        d.createdAt = b.createdAt();
        d.updatedAt = b.updatedAt();
        return d;
    }
}

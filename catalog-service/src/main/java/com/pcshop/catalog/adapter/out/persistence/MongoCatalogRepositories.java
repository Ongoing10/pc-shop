package com.pcshop.catalog.adapter.out.persistence;

import com.pcshop.catalog.application.port.out.BrandRepository;
import com.pcshop.catalog.application.port.out.CategoryRepository;
import com.pcshop.catalog.application.port.out.CompatibilityRuleRepository;
import com.pcshop.catalog.application.port.out.PcBuildRepository;
import com.pcshop.catalog.domain.build.PcBuild;
import com.pcshop.catalog.domain.category.Brand;
import com.pcshop.catalog.domain.category.Category;
import com.pcshop.catalog.domain.compatibility.CompatibilityRule;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.bson.Document;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Aggregate Category / Brand / CompatibilityRule / PcBuild trên Mongo (ghi = thay nguyên document). */
public final class MongoCatalogRepositories {

    private MongoCatalogRepositories() {
    }

    @ApplicationScoped
    public static class Categories implements CategoryRepository {

        @Inject
        MongoRepositories.CategoryRepository rows;

        @Override
        public Optional<Category> findByCode(String code) {
            return rows.findByCode(code).map(DocumentMapper::toDomain);
        }

        @Override
        public Optional<Category> findActiveByCode(String code) {
            return rows.findActiveByCode(code).map(DocumentMapper::toDomain);
        }

        @Override
        public List<Category> findByCodes(Collection<String> codes) {
            return rows.findByCodes(codes).stream().map(DocumentMapper::toDomain).toList();
        }

        @Override
        public List<Category> listAll() {
            return rows.listAllSorted().stream().map(DocumentMapper::toDomain).toList();
        }

        @Override
        public List<Category> listActive() {
            return rows.listActive().stream().map(DocumentMapper::toDomain).toList();
        }

        @Override
        public boolean existsBySlugExcept(String slug, String exceptCode) {
            return rows.existsBySlugExcept(slug, exceptCode);
        }

        @Override
        public Category insert(Category category) {
            CategoryDocument doc = DocumentMapper.toDocument(category);
            rows.persist(doc);
            return DocumentMapper.toDomain(doc);
        }

        @Override
        public void update(Category category) {
            rows.update(DocumentMapper.toDocument(category));
        }
    }

    @ApplicationScoped
    public static class Brands implements BrandRepository {

        @Inject
        MongoRepositories.BrandRepository rows;

        @Override
        public Optional<Brand> findByCode(String code) {
            return rows.findByCode(code).map(DocumentMapper::toDomain);
        }

        @Override
        public Optional<Brand> findActiveByCode(String code) {
            return rows.findActiveByCode(code).map(DocumentMapper::toDomain);
        }

        @Override
        public List<Brand> findByCodes(Collection<String> codes) {
            return rows.findByCodes(codes).stream().map(DocumentMapper::toDomain).toList();
        }

        @Override
        public List<Brand> listAll() {
            return rows.listAllSorted().stream().map(DocumentMapper::toDomain).toList();
        }

        @Override
        public List<Brand> listActive() {
            return rows.listActive().stream().map(DocumentMapper::toDomain).toList();
        }

        @Override
        public boolean existsBySlugExcept(String slug, String exceptCode) {
            return rows.existsBySlugExcept(slug, exceptCode);
        }

        @Override
        public Brand insert(Brand brand) {
            BrandDocument doc = DocumentMapper.toDocument(brand);
            rows.persist(doc);
            return DocumentMapper.toDomain(doc);
        }

        @Override
        public void update(Brand brand) {
            rows.update(DocumentMapper.toDocument(brand));
        }
    }

    @ApplicationScoped
    public static class Rules implements CompatibilityRuleRepository {

        @Inject
        MongoRepositories.CompatibilityRuleRepository rows;

        @Override
        public Optional<CompatibilityRule> findByCode(String code) {
            return rows.findByCode(code).map(DocumentMapper::toDomain);
        }

        @Override
        public List<CompatibilityRule> findByCodes(Collection<String> codes) {
            return rows.findByCodes(codes).stream().map(DocumentMapper::toDomain).toList();
        }

        @Override
        public List<CompatibilityRule> listAll() {
            return rows.listAllSorted().stream().map(DocumentMapper::toDomain).toList();
        }

        @Override
        public List<CompatibilityRule> listActive() {
            return rows.listActive().stream().map(DocumentMapper::toDomain).toList();
        }

        @Override
        public CompatibilityRule insert(CompatibilityRule rule) {
            CompatibilityRuleDocument doc = DocumentMapper.toDocument(rule);
            rows.persist(doc);
            return DocumentMapper.toDomain(doc);
        }

        @Override
        public void update(CompatibilityRule rule) {
            rows.update(DocumentMapper.toDocument(rule));
        }
    }

    @ApplicationScoped
    public static class Builds implements PcBuildRepository {

        @Inject
        MongoRepositories.PcBuildRepository rows;

        @Override
        public Optional<PcBuild> findByCode(String code) {
            return rows.findByCode(code).map(DocumentMapper::toDomain);
        }

        @Override
        public List<PcBuild> findByCodes(Collection<String> codes) {
            return rows.findByCodes(codes).stream().map(DocumentMapper::toDomain).toList();
        }

        @Override
        public List<PcBuild> listByUser(String userId) {
            return rows.listByUser(userId).stream().map(DocumentMapper::toDomain).toList();
        }

        @Override
        public PcBuild insert(PcBuild build) {
            PcBuildDocument doc = DocumentMapper.toDocument(build);
            rows.persist(doc);
            return DocumentMapper.toDomain(doc);
        }

        @Override
        public void update(PcBuild build) {
            rows.update(DocumentMapper.toDocument(build));
        }

        @Override
        public void delete(PcBuild build) {
            rows.deleteById(DocumentMapper.objectId(build.id()));
        }

        @Override
        public long deleteOwned(Collection<String> codes, String userId) {
            return rows.delete(new Document("code", new Document("$in", List.copyOf(codes))).append("user_id", userId));
        }
    }
}

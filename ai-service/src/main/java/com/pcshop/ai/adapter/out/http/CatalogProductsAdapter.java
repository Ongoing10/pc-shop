package com.pcshop.ai.adapter.out.http;

import com.pcshop.ai.adapter.out.http.ShopClients.CatalogClient;
import com.pcshop.ai.adapter.out.http.ShopClients.ProductView;
import com.pcshop.ai.application.port.out.AiPorts.ProductCatalogPort;
import com.pcshop.ai.domain.ProductKnowledge;
import com.pcshop.contracts.PageResponse;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;
import org.eclipse.microprofile.rest.client.inject.RestClient;

import java.util.Optional;

/** ACL tới API công khai của catalog (chỉ sản phẩm ACTIVE): dịch sản phẩm sang {@link ProductKnowledge}. */
@ApplicationScoped
public class CatalogProductsAdapter implements ProductCatalogPort {

    @Inject
    @RestClient
    CatalogClient catalog;

    @Override
    public Page activePage(int page, int size) {
        PageResponse<ProductView> current = catalog.page(page, size).data();
        return new Page(current.content().stream().map(CatalogProductsAdapter::knowledge).toList(),
                current.page().totalPages());
    }

    /** API công khai trả 404 khi sản phẩm không còn ACTIVE. */
    @Override
    public Optional<ProductKnowledge> active(String sku) {
        try {
            return Optional.ofNullable(catalog.bySku(sku).data()).map(CatalogProductsAdapter::knowledge);
        } catch (WebApplicationException e) {
            if (e.getResponse() != null && e.getResponse().getStatus() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }

    private static ProductKnowledge knowledge(ProductView p) {
        return new ProductKnowledge(p.sku(), p.name(), p.categoryCode(), p.brandCode(), p.shortDescription(),
                p.description(), p.specs(), p.compat(), p.tags(), p.warrantyMonths());
    }
}

package com.pcshop.inventory.adapter.out.http;

import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.contracts.ResponseData;
import com.pcshop.inventory.application.port.out.ProductCatalogPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.jboss.logging.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** ACL tới catalog-service: gọi POST /products/batch theo lô 100 SKU, dịch sang {@link ProductCatalogPort.ProductRef}. */
@ApplicationScoped
public class CatalogProductAdapter implements ProductCatalogPort {

    private static final Logger LOG = Logger.getLogger(CatalogProductAdapter.class);

    @Inject
    @RestClient
    CatalogClient catalog;

    @Override
    public Map<String, ProductRef> publishedBySku(Collection<String> skus) {
        Map<String, ProductRef> result = new HashMap<>();
        List<String> all = new ArrayList<>(skus);
        for (int from = 0; from < all.size(); from += CatalogClient.BATCH_SIZE) {
            List<String> chunk = all.subList(from, Math.min(from + CatalogClient.BATCH_SIZE, all.size()));
            ResponseData<List<CatalogClient.ProductSummary>> response;
            try {
                response = catalog.batch(new CatalogClient.BatchRequest(List.copyOf(chunk)));
            } catch (RuntimeException e) {
                LOG.errorf(e, "Gọi catalog-service /products/batch lỗi");
                throw new BusinessException(ErrorCode.EXTERNAL_SERVICE_ERROR,
                        "Không kiểm tra được SKU với catalog-service, hãy thử lại sau");
            }
            if (response != null && response.data() != null) {
                response.data().forEach(p -> result.put(p.sku(), new ProductRef(p.productId(), p.sku(), p.name())));
            }
        }
        return result;
    }
}

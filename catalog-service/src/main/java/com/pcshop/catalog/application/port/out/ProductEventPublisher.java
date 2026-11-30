package com.pcshop.catalog.application.port.out;

import com.pcshop.catalog.domain.product.Product;

/**
 * Báo cho context khác (ai-service) khi sản phẩm đổi nội dung hoặc bị rút khỏi cửa hàng.
 * Gửi best-effort: lỗi chỉ ghi log, không làm hỏng thao tác của admin (ai-service có API đồng bộ bù).
 */
public interface ProductEventPublisher {

    /** Nội dung đổi (chỉ gửi cho sản phẩm đang bán: sản phẩm khác không có trong kho tri thức). */
    void contentChanged(Product product);

    /** Ẩn / ngừng bán: ai-service xóa thật chunk của sản phẩm khỏi pgvector. */
    void withdrawn(Product product);
}

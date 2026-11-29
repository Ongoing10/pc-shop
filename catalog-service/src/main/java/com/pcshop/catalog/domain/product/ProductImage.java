package com.pcshop.catalog.domain.product;

/** Ảnh sản phẩm (value object): file nằm ở media-service, ở đây chỉ giữ id và URL. */
public record ProductImage(Long fileId, String url, Boolean isPrimary) {
}

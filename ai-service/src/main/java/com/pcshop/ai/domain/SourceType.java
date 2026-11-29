package com.pcshop.ai.domain;

/** Nguồn của một tài liệu tri thức; mã lưu cột ai.knowledge_documents.source_type. */
public final class SourceType {

    /** Sản phẩm của catalog: mỗi sản phẩm một chunk, source_ref = SKU. */
    public static final int PRODUCT = 1;
    public static final int GUIDE = 2;
    public static final int POLICY = 3;
    public static final int FAQ = 4;

    private SourceType() {
    }
}

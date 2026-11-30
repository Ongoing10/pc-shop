package com.pcshop.inventory.application.port.out;

/** Ranh giới transaction cho các use case không chạy trong request (consumer Kafka). */
public interface UnitOfWork {

    /** Chạy trong transaction MỚI; xung đột ghi đồng thời (version) thì làm lại từ đầu vài lần. */
    void runWithRetry(Runnable work);

    void runInNewTransaction(Runnable work);

    /** Lỗi do người khác vừa sửa cùng dữ liệu (optimistic lock). */
    boolean isConcurrentModification(Throwable error);
}

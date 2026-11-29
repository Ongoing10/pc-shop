package com.pcshop.ordering.application.view;

import java.time.LocalDate;

/**
 * Bộ lọc đơn của trang admin; trường nào null thì bỏ qua.
 *
 * @param q tìm theo mã đơn, SĐT hoặc tên người nhận
 * @param from / to theo ngày tạo đơn, gồm cả ngày {@code to}
 */
public record OrderFilter(Integer status, LocalDate from, LocalDate to, String q) {
}

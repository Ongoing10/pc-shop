package com.pcshop.catalog.domain.category;

import java.util.List;

/**
 * Một thông số của danh mục (value object): sinh cột động trong file Excel sản phẩm, form nhập của admin.
 *
 * @param group   {@link #GROUP_COMPAT} = trường rule engine dùng (lưu ở products.compat), {@link #GROUP_SPECS} = hiển thị
 * @param type    string | integer | decimal | boolean | string_list (nhiều giá trị, cách nhau dấu phẩy)
 * @param unit    đơn vị hiển thị cạnh tên cột (mm, W, GB...), có thể rỗng
 * @param options giá trị cho phép (dropdown); rỗng = nhập tự do
 */
public record SpecField(String key, String label, String group, String type, Boolean required, String unit,
                        List<String> options) {

    public static final String GROUP_SPECS = "specs";
    public static final String GROUP_COMPAT = "compat";

    /** Không đặt tên isXxx/getXxx: record này được trả thẳng ra JSON, Jackson sẽ coi là thêm một trường. */
    public boolean belongsToCompat() {
        return GROUP_COMPAT.equals(group);
    }
}

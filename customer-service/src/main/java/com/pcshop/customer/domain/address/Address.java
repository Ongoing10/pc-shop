package com.pcshop.customer.domain.address;

/**
 * Một địa chỉ trong sổ (entity con của {@link AddressBook}). Tên tỉnh/phường lấy từ danh mục hành chính,
 * không tin tên client gửi lên. {@code id} null khi chưa lưu (repository gán sau khi ghi).
 */
public final class Address {

    private Long id;
    private Recipient recipient;
    private Location location;
    private String addressDetail;
    private boolean isDefault;

    /** Người nhận (value object). */
    public record Recipient(String name, String phone) {
    }

    /** Tỉnh/thành và phường/xã đã tra trong danh mục (value object). */
    public record Location(String provinceCode, String provinceName, String wardCode, String wardName) {
    }

    Address(Long id, Recipient recipient, Location location, String addressDetail, boolean isDefault) {
        this.id = id;
        this.recipient = recipient;
        this.location = location;
        this.addressDetail = addressDetail;
        this.isDefault = isDefault;
    }

    public static Address restore(Long id, Recipient recipient, Location location, String addressDetail,
                                  boolean isDefault) {
        return new Address(id, recipient, location, addressDetail, isDefault);
    }

    void change(Recipient recipient, Location location, String addressDetail) {
        this.recipient = recipient;
        this.location = location;
        this.addressDetail = addressDetail;
    }

    void setDefault(boolean isDefault) {
        this.isDefault = isDefault;
    }

    /** Repository gọi sau khi ghi địa chỉ mới. */
    public void assignId(long id) {
        if (this.id != null) {
            throw new IllegalStateException("Địa chỉ đã có id " + this.id);
        }
        this.id = id;
    }

    public Long id() { return id; }
    public Recipient recipient() { return recipient; }
    public Location location() { return location; }
    public String addressDetail() { return addressDetail; }
    public boolean isDefault() { return isDefault; }
}

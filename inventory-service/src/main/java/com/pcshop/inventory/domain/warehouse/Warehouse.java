package com.pcshop.inventory.domain.warehouse;

import com.pcshop.kernel.DomainException;

/** Aggregate kho hàng. Không xóa vì tồn kho / phiếu kho tham chiếu: ngừng dùng = {@link #deactivate}. */
public final class Warehouse {

    private final Long id;
    private final String code;
    private String name;
    private String address;
    private boolean active;

    private Warehouse(Long id, String code, String name, String address, boolean active) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.address = address;
        this.active = active;
    }

    public static Warehouse open(String code, String name, String address) {
        return new Warehouse(null, code, name, address, true);
    }

    public static Warehouse restore(Long id, String code, String name, String address, boolean active) {
        return new Warehouse(id, code, name, address, active);
    }

    public void rename(String name, String address) {
        this.name = name;
        this.address = address;
    }

    public void activate() {
        active = true;
    }

    public void deactivate() {
        active = false;
    }

    /** Nhập / điều chỉnh hàng chỉ ở kho đang hoạt động. */
    public void requireActive() {
        if (!active) {
            throw DomainException.rule("Kho " + code + " đã ngừng hoạt động");
        }
    }

    public Long id() { return id; }
    public String code() { return code; }
    public String name() { return name; }
    public String address() { return address; }
    public boolean isActive() { return active; }
}

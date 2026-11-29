package com.pcshop.customer.domain.address;

import com.pcshop.kernel.DomainException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Aggregate sổ địa chỉ của một khách. Quy tắc: tối đa {@link #MAX_ADDRESSES} địa chỉ; có địa chỉ thì luôn đúng một
 * địa chỉ mặc định (địa chỉ đầu tiên tự thành mặc định; xóa địa chỉ mặc định thì địa chỉ mới nhất còn lại thay).
 * Xóa thật: đơn hàng đã lưu snapshot địa chỉ.
 */
public final class AddressBook {

    public static final int MAX_ADDRESSES = 10;

    private final UUID userId;
    private final List<Address> addresses;
    private final List<Address> removed = new ArrayList<>();

    private AddressBook(UUID userId, List<Address> addresses) {
        this.userId = userId;
        this.addresses = new ArrayList<>(addresses);
    }

    public static AddressBook restore(UUID userId, List<Address> addresses) {
        return new AddressBook(userId, addresses);
    }

    /** Thêm địa chỉ; trả địa chỉ mới (chưa có id). */
    public Address add(Address.Recipient recipient, Address.Location location, String detail, boolean makeDefault) {
        if (addresses.size() >= MAX_ADDRESSES) {
            throw DomainException.rule("Tối đa " + MAX_ADDRESSES + " địa chỉ");
        }
        Address a = new Address(null, recipient, location, detail, false);
        if (addresses.isEmpty() || makeDefault) {
            clearDefault();
            a.setDefault(true);
        }
        addresses.add(a);
        return a;
    }

    /** Sửa địa chỉ; {@code makeDefault} true thì thành mặc định (false không bỏ cờ mặc định). */
    public Address update(long id, Address.Recipient recipient, Address.Location location, String detail,
                          boolean makeDefault) {
        Address a = find(id);
        a.change(recipient, location, detail);
        if (makeDefault && !a.isDefault()) {
            clearDefault();
            a.setDefault(true);
        }
        return a;
    }

    public Address makeDefault(long id) {
        Address a = find(id);
        clearDefault();
        a.setDefault(true);
        return a;
    }

    public void remove(long id) {
        Address a = find(id);
        addresses.remove(a);
        removed.add(a);
        if (a.isDefault()) {
            addresses.stream().filter(x -> x.id() != null).max(Comparator.comparing(Address::id))
                    .ifPresent(next -> next.setDefault(true));
        }
    }

    /** Chỉ thấy địa chỉ của chính mình: id của người khác cũng là "không tìm thấy". */
    public Address find(long id) {
        return addresses.stream().filter(a -> a.id() != null && a.id() == id).findFirst()
                .orElseThrow(() -> DomainException.notFound("địa chỉ", id));
    }

    private void clearDefault() {
        addresses.forEach(a -> a.setDefault(false));
    }

    public UUID userId() { return userId; }
    public List<Address> addresses() { return List.copyOf(addresses); }
    /** Địa chỉ đã xóa khỏi sổ, repository xóa thật khi lưu. */
    public List<Address> removed() { return List.copyOf(removed); }
}

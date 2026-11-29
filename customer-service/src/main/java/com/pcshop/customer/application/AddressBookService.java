package com.pcshop.customer.application;

import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.customer.application.port.out.CustomerPorts.AddressBookRepository;
import com.pcshop.customer.application.port.out.CustomerPorts.CustomerQueries;
import com.pcshop.customer.application.port.out.LocationDirectory;
import com.pcshop.customer.application.view.AddressView;
import com.pcshop.customer.domain.address.Address;
import com.pcshop.customer.domain.address.AddressBook;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Use case sổ địa chỉ của chính người đang đăng nhập (không có API xem địa chỉ của người khác).
 * Quy tắc mặc định / số lượng nằm trong aggregate {@link AddressBook}.
 */
@ApplicationScoped
public class AddressBookService {

    /** Nội dung form địa chỉ; tên tỉnh/phường tra từ danh mục theo mã. */
    public record AddressInput(String receiverName, String receiverPhone, String provinceCode, String wardCode,
                               String addressDetail, Boolean isDefault) {
    }

    @Inject
    AddressBookRepository books;

    @Inject
    CustomerQueries queries;

    @Inject
    LocationDirectory locations;

    public List<AddressView> list(UUID userId) {
        return queries.addresses(userId);
    }

    public AddressView detail(UUID userId, long id) {
        return view(id, userId);
    }

    @Transactional
    public AddressView create(UUID userId, AddressInput in) {
        AddressBook book = books.load(userId);
        Address a = book.add(recipient(in), location(in), in.addressDetail(), Boolean.TRUE.equals(in.isDefault()));
        books.save(book);
        return view(a.id(), userId);
    }

    @Transactional
    public AddressView update(UUID userId, long id, AddressInput in) {
        AddressBook book = books.load(userId);
        book.update(id, recipient(in), location(in), in.addressDetail(), Boolean.TRUE.equals(in.isDefault()));
        books.save(book);
        return view(id, userId);
    }

    /** Xóa thật. Xóa địa chỉ mặc định thì địa chỉ mới nhất còn lại thành mặc định. */
    @Transactional
    public void delete(UUID userId, long id) {
        AddressBook book = books.load(userId);
        book.remove(id);
        books.save(book);
    }

    @Transactional
    public AddressView makeDefault(UUID userId, long id) {
        AddressBook book = books.load(userId);
        book.makeDefault(id);
        books.save(book);
        return view(id, userId);
    }

    private static Address.Recipient recipient(AddressInput in) {
        return new Address.Recipient(in.receiverName(), in.receiverPhone());
    }

    /** Tên tỉnh/phường lấy từ danh mục (không tin tên client gửi lên). */
    private Address.Location location(AddressInput in) {
        LocationDirectory.Province province = locations.province(in.provinceCode())
                .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST, "Mã tỉnh/thành không hợp lệ: " + in.provinceCode()));
        LocationDirectory.Ward ward = locations.ward(in.provinceCode(), in.wardCode())
                .orElseThrow(() -> new BusinessException(ErrorCode.BAD_REQUEST,
                        "Mã phường/xã không thuộc " + province.name() + ": " + in.wardCode()));
        return new Address.Location(province.code(), province.name(), ward.code(), ward.name());
    }

    private AddressView view(long id, UUID userId) {
        return queries.address(id, userId).orElseThrow(() -> BusinessException.notFound("địa chỉ", id));
    }
}

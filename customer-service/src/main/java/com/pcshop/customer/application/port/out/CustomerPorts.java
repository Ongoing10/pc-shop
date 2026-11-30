package com.pcshop.customer.application.port.out;

import com.pcshop.customer.application.view.AddressView;
import com.pcshop.customer.application.view.ProfileView;
import com.pcshop.customer.domain.address.AddressBook;
import com.pcshop.customer.domain.profile.CustomerProfile;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Port lưu trữ của customer: hồ sơ, sổ địa chỉ và read model cho API. Gọi trong transaction của use case. */
public final class CustomerPorts {

    private CustomerPorts() {
    }

    public interface ProfileRepository {

        Optional<CustomerProfile> findById(UUID id);

        /**
         * Tạo hồ sơ nếu chưa có rồi trả về. Frontend thường gọi nhiều API cùng lúc ở lần đầu đăng nhập: hai request
         * cùng tạo không được lỗi trùng khóa.
         */
        CustomerProfile findOrCreate(UUID id, String email, String displayName);

        void save(CustomerProfile profile);

        /** Số điện thoại theo id (user chưa có hồ sơ thì không có trong map). */
        Map<UUID, String> phonesOf(Collection<UUID> ids);
    }

    public interface AddressBookRepository {

        AddressBook load(UUID userId);

        /** Ghi thay đổi của sổ (thêm / sửa / xóa) và gán id cho địa chỉ mới; ghi xuống DB ngay. */
        void save(AddressBook book);
    }

    public interface CustomerQueries {

        Optional<ProfileView> profile(UUID id);

        /** Địa chỉ mặc định lên đầu, sau đó mới nhất trước. */
        List<AddressView> addresses(UUID userId);

        Optional<AddressView> address(long id, UUID userId);
    }
}

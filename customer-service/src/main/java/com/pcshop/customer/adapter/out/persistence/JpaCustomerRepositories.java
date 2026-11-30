package com.pcshop.customer.adapter.out.persistence;

import com.pcshop.customer.application.port.out.CustomerPorts.AddressBookRepository;
import com.pcshop.customer.application.port.out.CustomerPorts.CustomerQueries;
import com.pcshop.customer.application.port.out.CustomerPorts.ProfileRepository;
import com.pcshop.customer.application.view.AddressView;
import com.pcshop.customer.application.view.ProfileView;
import com.pcshop.customer.domain.address.Address;
import com.pcshop.customer.domain.address.AddressBook;
import com.pcshop.customer.domain.profile.CustomerProfile;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Hồ sơ và sổ địa chỉ trên Hibernate Panache, kèm read model. Gọi trong transaction của use case. */
public final class JpaCustomerRepositories {

    private JpaCustomerRepositories() {
    }

    @ApplicationScoped
    public static class Profiles implements ProfileRepository {

        @Inject
        CustomerProfileEntityRepository rows;

        @Override
        public Optional<CustomerProfile> findById(UUID id) {
            return rows.findByIdOptional(id).map(Profiles::toDomain);
        }

        @Override
        public CustomerProfile findOrCreate(UUID id, String email, String displayName) {
            return toDomain(rows.findOrCreate(id, email, displayName));
        }

        @Override
        public void save(CustomerProfile p) {
            CustomerProfileEntity e = rows.findById(p.id());
            e.phoneNumber = p.phoneNumber();
            e.gender = p.gender();
            e.birthDate = p.birthDate();
            rows.flush();
        }

        @Override
        public Map<UUID, String> phonesOf(Collection<UUID> ids) {
            return rows.phonesOf(ids);
        }

        static CustomerProfile toDomain(CustomerProfileEntity e) {
            return CustomerProfile.restore(e.id, e.displayName, e.email, e.phoneNumber, e.avatarFileId, e.gender,
                    e.birthDate);
        }
    }

    /**
     * Sổ địa chỉ = các dòng user_addresses của user. Lưu theo thứ tự xóa → bỏ cờ mặc định → còn lại, mỗi bước flush,
     * để unique index "một địa chỉ mặc định / user" không bị vi phạm giữa chừng.
     */
    @ApplicationScoped
    public static class AddressBooks implements AddressBookRepository {

        @Inject
        UserAddressEntityRepository rows;

        @Override
        public AddressBook load(UUID userId) {
            return AddressBook.restore(userId, rows.listByUser(userId).stream().map(e -> Address.restore(e.id,
                    new Address.Recipient(e.receiverName, e.receiverPhone),
                    new Address.Location(e.provinceCode, e.provinceName, e.wardCode, e.wardName),
                    e.addressDetail, e.isDefault)).toList());
        }

        @Override
        public void save(AddressBook book) {
            book.removed().forEach(a -> rows.deleteById(a.id()));
            rows.flush();

            Map<Long, UserAddressEntity> existing = new HashMap<>();
            rows.listByUser(book.userId()).forEach(e -> existing.put(e.id, e));
            book.addresses().stream().filter(a -> a.id() != null && !a.isDefault())
                    .forEach(a -> existing.get(a.id()).isDefault = false);
            rows.flush();

            for (Address a : book.addresses()) {
                UserAddressEntity e = a.id() == null ? new UserAddressEntity() : existing.get(a.id());
                e.userId = book.userId();
                e.receiverName = a.recipient().name();
                e.receiverPhone = a.recipient().phone();
                e.provinceCode = a.location().provinceCode();
                e.provinceName = a.location().provinceName();
                e.wardCode = a.location().wardCode();
                e.wardName = a.location().wardName();
                e.addressDetail = a.addressDetail();
                e.isDefault = a.isDefault();
                if (a.id() == null) {
                    rows.persist(e);
                    a.assignId(e.id);
                }
            }
            rows.flush();
        }
    }

    @ApplicationScoped
    public static class Queries implements CustomerQueries {

        @Inject
        CustomerProfileEntityRepository profiles;

        @Inject
        UserAddressEntityRepository addresses;

        @Override
        public Optional<ProfileView> profile(UUID id) {
            return profiles.findByIdOptional(id).map(e -> new ProfileView(e.createdBy, e.createdAt, e.updatedBy,
                    e.updatedAt, e.id, e.displayName, e.email, e.phoneNumber, e.avatarFileId, e.gender, e.birthDate));
        }

        @Override
        public List<AddressView> addresses(UUID userId) {
            return addresses.listByUser(userId).stream().map(Queries::view).toList();
        }

        @Override
        public Optional<AddressView> address(long id, UUID userId) {
            return addresses.findOwned(id, userId).map(Queries::view);
        }

        static AddressView view(UserAddressEntity e) {
            return new AddressView(e.createdBy, e.createdAt, e.updatedBy, e.updatedAt, e.id, e.userId, e.receiverName,
                    e.receiverPhone, e.provinceCode, e.provinceName, e.wardCode, e.wardName, e.addressDetail,
                    e.isDefault);
        }
    }
}

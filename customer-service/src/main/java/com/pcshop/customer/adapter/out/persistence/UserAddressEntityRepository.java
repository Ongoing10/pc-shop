package com.pcshop.customer.adapter.out.persistence;

import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@ApplicationScoped
public class UserAddressEntityRepository implements PanacheRepository<UserAddressEntity> {

    /** Địa chỉ mặc định lên đầu, sau đó mới nhất trước. */
    public List<UserAddressEntity> listByUser(UUID userId) {
        return list("userId", Sort.descending("isDefault", "id"), userId);
    }

    public Optional<UserAddressEntity> findOwned(long id, UUID userId) {
        return find("id = ?1 and userId = ?2", id, userId).firstResultOptional();
    }
}

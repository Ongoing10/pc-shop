package com.pcshop.inventory.adapter.out.persistence;

import com.pcshop.inventory.domain.reservation.StockReservation;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;

import java.util.List;

@ApplicationScoped
public class StockReservationEntityRepository implements PanacheRepository<StockReservationEntity> {

    public boolean existsForOrder(String orderCode) {
        return count("orderCode", orderCode) > 0;
    }

    public List<StockReservationEntity> findHeld(String orderCode) {
        return list("orderCode = ?1 and status = ?2", Sort.ascending("id"), orderCode,
                StockReservation.Status.HOLD.code());
    }
}

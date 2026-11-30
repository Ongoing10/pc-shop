package com.pcshop.ordering.application.port.out;

import reactor.core.publisher.Mono;

/** Sổ địa chỉ của user (customer-service), gọi thay mặt user bằng access token của request. */
public interface AddressBookPort {

    record Address(Long id, String receiverName, String receiverPhone, String provinceCode, String provinceName,
                   String wardCode, String wardName, String addressDetail, boolean isDefault) {

        public String fullAddress() {
            return addressDetail + ", " + wardName + ", " + provinceName;
        }
    }

    /** Địa chỉ của chính user theo id; không có (hoặc của người khác) thì lỗi 400. */
    Mono<Address> address(String token, long addressId);
}

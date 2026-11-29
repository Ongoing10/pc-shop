package com.pcshop.ordering.domain.order;

/** Người nhận + địa chỉ giao (value object): chép từ sổ địa chỉ lúc đặt, không đổi theo sổ địa chỉ về sau. */
public record ShippingInfo(String receiverName, String receiverPhone, String address) {
}

package com.pcshop.ordering.domain.order;

import com.pcshop.kernel.DomainException;
import com.pcshop.kernel.Money;
import com.pcshop.ordering.domain.order.event.CancellationReasserted;
import com.pcshop.ordering.domain.order.event.OrderPlaced;
import com.pcshop.ordering.domain.order.event.OrderStatusChanged;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Quy tắc vòng đời đơn hàng, kiểm tra thẳng trên aggregate (không cần DB, Kafka). */
class OrderTransitionTest {

    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID STAFF = UUID.randomUUID();
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 26, 10, 0);

    private static Order order(OrderStatus status, PaymentMethod method, PaymentStatus paymentStatus) {
        OrderLine line = new OrderLine(1L, "p1", "CPU-1", "CPU", null, "CPU", Money.of(1000), 2, Money.ZERO,
                Money.of(2000), 36, NOW);
        return Order.restore(1L, "DH1", OWNER, "a@b.c", new ShippingInfo("A", "090", "HN"), method,
                OrderPricing.of(Money.of(2000), Money.ZERO, Money.of(30)), null, null, null, null, NOW,
                List.of(line), status, paymentStatus, null, null, 0L);
    }

    private static Order order(OrderStatus status) {
        return order(status, PaymentMethod.COD, PaymentStatus.UNPAID);
    }

    @Test
    void allowsNormalStaffFlow() {
        assertThatCode(() -> order(OrderStatus.PAID).checkStaffTransition(OrderStatus.CONFIRMED, null))
                .doesNotThrowAnyException();
        assertThatCode(() -> order(OrderStatus.CONFIRMED).checkStaffTransition(OrderStatus.SHIPPING, null))
                .doesNotThrowAnyException();
        assertThatCode(() -> order(OrderStatus.SHIPPING).checkStaffTransition(OrderStatus.COMPLETED, null))
                .doesNotThrowAnyException();
        assertThatCode(() -> order(OrderStatus.AWAITING_PAYMENT).checkStaffTransition(OrderStatus.PAID, null))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsSkippingOrGoingBack() {
        assertThatThrownBy(() -> order(OrderStatus.PENDING).checkStaffTransition(OrderStatus.COMPLETED, null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> order(OrderStatus.SHIPPING).checkStaffTransition(OrderStatus.CONFIRMED, null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> order(OrderStatus.SHIPPING).checkStaffTransition(OrderStatus.CANCELLED, "x"))
                .isInstanceOf(DomainException.class);
    }

    /** PENDING = Saga đang giữ hàng: nhân viên chỉ được hủy, không xác nhận tay. */
    @Test
    void pendingIsOnlyCancellableByStaff() {
        assertThatThrownBy(() -> order(OrderStatus.PENDING).checkStaffTransition(OrderStatus.CONFIRMED, null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> order(OrderStatus.PENDING).checkStaffTransition(OrderStatus.AWAITING_PAYMENT, null))
                .isInstanceOf(DomainException.class);
        assertThatCode(() -> order(OrderStatus.PENDING).checkStaffTransition(OrderStatus.CANCELLED, "Khách gọi hủy"))
                .doesNotThrowAnyException();
    }

    @Test
    void finalStatesCannotChange() {
        assertThatThrownBy(() -> order(OrderStatus.CANCELLED).checkStaffTransition(OrderStatus.PENDING, null))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> order(OrderStatus.RETURNED).checkStaffTransition(OrderStatus.COMPLETED, null))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void cancelAndReturnNeedReason() {
        assertThatThrownBy(() -> order(OrderStatus.PENDING).checkStaffTransition(OrderStatus.CANCELLED, " "))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> order(OrderStatus.COMPLETED).checkStaffTransition(OrderStatus.RETURNED, null))
                .isInstanceOf(DomainException.class);
        assertThatCode(() -> order(OrderStatus.COMPLETED).checkStaffTransition(OrderStatus.RETURNED, "Lỗi phần cứng"))
                .doesNotThrowAnyException();
    }

    @Test
    void placeStartsPendingAndRecordsEvent() {
        OrderLine line = OrderLine.snapshot("p1", "CPU-1", "CPU", null, "CPU", Money.of(1000), 2, Money.of(2000), 36, NOW);
        Order o = Order.place("DH1", OWNER, null, new ShippingInfo("A", "090", "HN"), PaymentMethod.VNPAY,
                List.of(line), OrderPricing.of(Money.of(2000), Money.of(500), Money.of(30)), "SALE", "  ", null, NOW);

        assertThat(o.status()).isEqualTo(OrderStatus.PENDING);
        assertThat(o.total()).isEqualTo(Money.of(1530));
        assertThat(o.note()).isNull();
        assertThat(o.newStatusChanges()).singleElement().satisfies(c -> assertThat(c.from()).isNull());
        assertThat(o.pullEvents()).singleElement().isInstanceOf(OrderPlaced.class);
    }

    @Test
    void placeRejectsSubtotalNotMatchingLines() {
        OrderLine line = OrderLine.snapshot("p1", "CPU-1", "CPU", null, "CPU", Money.of(1000), 2, Money.of(2000), 36, NOW);
        assertThatThrownBy(() -> Order.place("DH1", OWNER, null, new ShippingInfo("A", "090", "HN"), PaymentMethod.COD,
                List.of(line), OrderPricing.of(Money.of(1999), Money.ZERO, Money.ZERO), null, null, null, NOW))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void stockReservedConfirmsCodAndAwaitsPaymentOnline() {
        Order cod = order(OrderStatus.PENDING, PaymentMethod.COD, PaymentStatus.UNPAID);
        Order online = order(OrderStatus.PENDING, PaymentMethod.VNPAY, PaymentStatus.UNPAID);

        assertThat(cod.stockReserved(NOW)).isTrue();
        assertThat(online.stockReserved(NOW)).isTrue();

        assertThat(cod.status()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(online.status()).isEqualTo(OrderStatus.AWAITING_PAYMENT);
    }

    /** Hàng được giữ sau khi đơn đã hủy: báo hủy lại (bù trừ), không đổi trạng thái. */
    @Test
    void stockReservedAfterCancelReassertsCancellation() {
        Order o = order(OrderStatus.CANCELLED);

        assertThat(o.stockReserved(NOW)).isTrue();
        assertThat(o.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(o.newStatusChanges()).isEmpty();
        assertThat(o.pullEvents()).singleElement().isInstanceOf(CancellationReasserted.class);
    }

    @Test
    void customerCannotCancelPaidOrOthersOrders() {
        assertThatThrownBy(() -> order(OrderStatus.CONFIRMED).cancelByCustomer(STAFF, "x", NOW))
                .isInstanceOf(DomainException.class)
                .extracting(e -> ((DomainException) e).kind()).isEqualTo(DomainException.Kind.FORBIDDEN);
        assertThatThrownBy(() -> order(OrderStatus.PAID, PaymentMethod.VNPAY, PaymentStatus.PAID)
                .cancelByCustomer(OWNER, "x", NOW))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> order(OrderStatus.SHIPPING).cancelByCustomer(OWNER, "x", NOW))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void codIsPaidWhenCompletedAndEventCarriesLines() {
        Order o = order(OrderStatus.SHIPPING);
        o.changeStatusByStaff(OrderStatus.COMPLETED, null, STAFF, NOW);

        assertThat(o.paymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(o.completedAt()).isEqualTo(NOW);
        assertThat(o.pullEvents()).singleElement().isInstanceOfSatisfying(OrderStatusChanged.class, e -> {
            assertThat(e.paid()).isTrue();
            assertThat(e.actor()).isEqualTo(STAFF);
            assertThat(e.lines()).hasSize(1);
        });
    }

    @Test
    void onlinePaymentMustBeWithinDeadline() {
        Order o = order(OrderStatus.AWAITING_PAYMENT, PaymentMethod.VNPAY, PaymentStatus.UNPAID);

        assertThat(o.checkPayableBy(OWNER, NOW.plusMinutes(10), Duration.ofMinutes(15))).isEqualTo(NOW.plusMinutes(15));
        assertThatThrownBy(() -> o.checkPayableBy(OWNER, NOW.plusMinutes(16), Duration.ofMinutes(15)))
                .isInstanceOf(DomainException.class);
        assertThatThrownBy(() -> order(OrderStatus.CONFIRMED).checkPayableBy(OWNER, NOW, Duration.ofMinutes(15)))
                .isInstanceOf(DomainException.class);
    }
}

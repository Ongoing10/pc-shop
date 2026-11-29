package com.pcshop.notification.domain;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.Optional;

/** Nội dung thông báo theo sự kiện (domain service, thuần). Trạng thái đơn theo mã của ordering (1–8). */
public final class NotificationTemplates {

    /** Đơn chờ thanh toán: email kèm nút thanh toán. */
    public static final int AWAITING_PAYMENT = 2;
    private static final int PAID = 3;
    private static final int MAX_REPLY_PREVIEW = 200;

    public record Message(String type, String title, String content) {
    }

    private NotificationTemplates() {
    }

    /** Rỗng = không báo (1 "đang giữ hàng" chỉ tồn tại vài giây, ngay sau đó có thông báo 2/4/7). */
    public static Optional<Message> orderStatus(String code, int toStatus, String reason, BigDecimal total) {
        String[] text = switch (toStatus) {
            case AWAITING_PAYMENT -> new String[]{"Chờ thanh toán", "Đơn " + code + " đã được giữ hàng. Vui lòng thanh toán "
                    + money(total) + " trong 15 phút."};
            case PAID -> new String[]{"Thanh toán thành công", "Đã nhận " + money(total) + " cho đơn " + code + "."};
            case 4 -> new String[]{"Đơn hàng đã được xác nhận", "Đơn " + code + " đã được xác nhận và đang chuẩn bị hàng."};
            case 5 -> new String[]{"Đơn hàng đang được giao", "Đơn " + code + " đã bàn giao cho đơn vị vận chuyển."};
            case 6 -> new String[]{"Giao hàng thành công", "Đơn " + code + " đã giao xong. Hãy đánh giá sản phẩm bạn đã mua nhé!"};
            case 7 -> new String[]{"Đơn hàng đã bị hủy", "Đơn " + code + " đã bị hủy" + suffix(reason)};
            case 8 -> new String[]{"Đơn hàng đã được trả", "Đơn " + code + " đã được ghi nhận trả hàng" + suffix(reason)};
            default -> null;
        };
        return text == null ? Optional.empty()
                : Optional.of(new Message(toStatus == PAID ? "PAYMENT" : "ORDER_STATUS", text[0], text[1]));
    }

    /** Câu trả lời của cửa hàng, rút gọn còn 200 ký tự. */
    public static Message reviewReply(String reply) {
        String preview = reply == null ? ""
                : reply.length() > MAX_REPLY_PREVIEW ? reply.substring(0, MAX_REPLY_PREVIEW) + "…" : reply;
        return new Message("REVIEW_REPLY", "Cửa hàng đã trả lời đánh giá của bạn", preview);
    }

    private static String suffix(String reason) {
        return reason == null || reason.isBlank() ? "." : ": " + reason;
    }

    private static String money(BigDecimal amount) {
        if (amount == null) {
            return "";
        }
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(amount) + "đ";
    }
}

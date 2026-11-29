package com.pcshop.ordering.adapter.in.web;

import com.pcshop.contracts.BusinessException;
import com.pcshop.contracts.ErrorCode;
import com.pcshop.excel.ExcelMessages;
import com.pcshop.excel.engine.ColumnDef;
import com.pcshop.excel.engine.ColumnType;
import com.pcshop.excel.engine.ExcelFileException;
import com.pcshop.excel.engine.ExcelSheetSpec;
import com.pcshop.excel.engine.ExcelStreamWriter;
import com.pcshop.ordering.application.order.OrderQueryService;
import com.pcshop.ordering.application.view.OrderFilter;
import com.pcshop.ordering.application.view.OrderItemView;
import com.pcshop.ordering.application.view.OrderView;
import com.pcshop.ordering.domain.order.OrderStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * EXP-1: export đơn hàng ra Excel 2 sheet (Đơn hàng, Chi tiết), cùng bộ lọc với GET /admin/orders.
 * Excel là định dạng trình bày nên nằm ở adapter web; dữ liệu lấy qua OrderQueryService.
 * Ghi file (POI là thư viện chặn) bằng SXSSF trên boundedElastic.
 */
@Component
public class OrderExportService {

    /** Số đơn hỏi DB mỗi lần khi lấy dòng chi tiết (giới hạn số tham số của câu IN). */
    private static final int ITEM_QUERY_CHUNK = 1000;
    /** Giới hạn số dòng của sheet Chi tiết (sheet Excel tối đa ~1 triệu dòng). */
    private static final int MAX_ITEM_ROWS = 1_000_000;

    private static final Map<Integer, String> STATUS_TEXT = Map.of(
            OrderStatus.PENDING.code(), "Chờ xác nhận",
            OrderStatus.AWAITING_PAYMENT.code(), "Chờ thanh toán",
            OrderStatus.PAID.code(), "Đã thanh toán",
            OrderStatus.CONFIRMED.code(), "Đã xác nhận",
            OrderStatus.SHIPPING.code(), "Đang giao",
            OrderStatus.COMPLETED.code(), "Hoàn thành",
            OrderStatus.CANCELLED.code(), "Đã hủy",
            OrderStatus.RETURNED.code(), "Trả hàng");
    private static final Map<Integer, String> PAYMENT_METHOD_TEXT = Map.of(1, "COD", 2, "VNPay", 3, "MoMo");
    private static final Map<Integer, String> PAYMENT_STATUS_TEXT = Map.of(
            1, "Chưa thanh toán", 2, "Đã thanh toán", 3, "Đã hoàn tiền");

    private static final List<ColumnDef> ORDER_COLUMNS = List.of(
            ColumnDef.text("code", "Mã đơn").asText().width(20),
            ColumnDef.of("placedAt", "Ngày đặt", ColumnType.DATE_TIME).width(18),
            ColumnDef.text("userId", "Mã khách").width(38),
            ColumnDef.text("receiverName", "Người nhận").width(24),
            ColumnDef.text("receiverPhone", "SĐT").asText().width(14),
            ColumnDef.text("shippingAddress", "Địa chỉ").width(50),
            ColumnDef.text("status", "Trạng thái").width(16),
            ColumnDef.text("payment", "Thanh toán").width(24),
            ColumnDef.text("voucherCode", "Voucher").width(14),
            ColumnDef.decimal("subtotal", "Tạm tính").asCurrency(),
            ColumnDef.decimal("discount", "Giảm giá").asCurrency(),
            ColumnDef.decimal("shippingFee", "Phí ship").asCurrency(),
            ColumnDef.decimal("total", "Tổng").asCurrency());

    private static final ExcelSheetSpec ITEM_SPEC = ExcelSheetSpec.of("Chi tiết", List.of(
            ColumnDef.text("code", "Mã đơn").asText().width(20),
            ColumnDef.text("sku", "SKU").asText().width(24),
            ColumnDef.text("productName", "Tên sản phẩm").width(50),
            ColumnDef.decimal("unitPrice", "Đơn giá").asCurrency(),
            ColumnDef.integer("quantity", "Số lượng"),
            ColumnDef.decimal("discount", "Giảm giá").asCurrency(),
            ColumnDef.decimal("lineTotal", "Thành tiền").asCurrency())).withMaxRows(MAX_ITEM_ROWS);

    public record ExcelFile(String filename, byte[] content) {
    }

    private final OrderQueryService orders;
    private final int maxExportRows;

    public OrderExportService(OrderQueryService orders,
                              @Value("${pcshop.excel.max-export-rows:10000}") int maxExportRows) {
        this.orders = orders;
        this.maxExportRows = maxExportRows;
    }

    public Mono<ExcelFile> export(OrderFilter filter) {
        return orders.countForAdmin(filter)
                .flatMap(count -> count > maxExportRows
                        ? Mono.error(new BusinessException(ErrorCode.BAD_REQUEST, "Có " + count + " đơn, vượt giới hạn "
                                + maxExportRows + " đơn mỗi lần export: hãy thu hẹp bộ lọc (trạng thái, khoảng ngày)"))
                        : orders.listForAdmin(filter, maxExportRows).collectList())
                .flatMap(found -> loadItems(found).flatMap(lines ->
                        Mono.fromCallable(() -> write(found, lines)).subscribeOn(Schedulers.boundedElastic())));
    }

    private Mono<List<OrderItemView>> loadItems(List<OrderView> found) {
        List<Long> ids = found.stream().map(OrderView::id).toList();
        return Flux.fromIterable(ids)
                .buffer(ITEM_QUERY_CHUNK)
                .concatMap(orders::itemsOf)
                .collectList();
    }

    /** Ghi file (chặn, gọi trên boundedElastic): đơn theo thứ tự danh sách, chi tiết theo thứ tự đơn. */
    private ExcelFile write(List<OrderView> found, List<OrderItemView> lines) throws IOException {
        Map<Long, List<OrderItemView>> byOrder = new HashMap<>();
        lines.forEach(i -> byOrder.computeIfAbsent(i.orderId(), k -> new ArrayList<>()).add(i));

        List<Map<String, Object>> orderRows = new ArrayList<>(found.size());
        List<Map<String, Object>> itemRows = new ArrayList<>(lines.size());
        for (OrderView o : found) {
            orderRows.add(orderRow(o));
            for (OrderItemView i : byOrder.getOrDefault(o.id(), List.of())) {
                itemRows.add(itemRow(o, i));
            }
        }
        ExcelSheetSpec orderSpec = ExcelSheetSpec.of("Đơn hàng", ORDER_COLUMNS).withMaxRows(maxExportRows);
        try (ExcelStreamWriter writer = new ExcelStreamWriter(ExcelMessages.VI)) {
            byte[] content = writer.sheet(orderSpec, orderRows).sheet(ITEM_SPEC, itemRows).toBytes();
            return new ExcelFile("Đơn hàng " + LocalDate.now() + ".xlsx", content);
        } catch (ExcelFileException e) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, e.getMessage());
        }
    }

    private static Map<String, Object> orderRow(OrderView o) {
        Map<String, Object> row = new HashMap<>();
        row.put("code", o.code());
        row.put("placedAt", o.placedAt() != null ? o.placedAt() : o.createdAt());
        row.put("userId", o.userId() == null ? null : o.userId().toString());
        row.put("receiverName", o.receiverName());
        row.put("receiverPhone", o.receiverPhone());
        row.put("shippingAddress", o.shippingAddress());
        row.put("status", STATUS_TEXT.getOrDefault(o.status(), String.valueOf(o.status())));
        row.put("payment", paymentText(o));
        row.put("voucherCode", o.voucherCode());
        row.put("subtotal", o.subtotalAmount());
        row.put("discount", o.discountAmount());
        row.put("shippingFee", o.shippingFee());
        row.put("total", o.totalAmount());
        return row;
    }

    private static Map<String, Object> itemRow(OrderView o, OrderItemView i) {
        Map<String, Object> row = new HashMap<>();
        row.put("code", o.code());
        row.put("sku", i.sku());
        row.put("productName", i.productName());
        row.put("unitPrice", i.unitPrice());
        row.put("quantity", i.quantity());
        row.put("discount", i.discountAmount());
        row.put("lineTotal", i.lineTotal());
        return row;
    }

    private static String paymentText(OrderView o) {
        String method = o.paymentMethod() == null ? null : PAYMENT_METHOD_TEXT.getOrDefault(o.paymentMethod(),
                String.valueOf(o.paymentMethod()));
        String status = o.paymentStatus() == null ? null : PAYMENT_STATUS_TEXT.getOrDefault(o.paymentStatus(),
                String.valueOf(o.paymentStatus()));
        if (method == null) {
            return status;
        }
        return status == null ? method : method + " - " + status;
    }
}

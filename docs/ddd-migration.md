# PC Shop theo DDD: cấu trúc dự án nếu chuyển hoàn toàn

Tài liệu mô tả hệ thống sẽ trông thế nào nếu áp dụng DDD đầy đủ (cả chiến lược lẫn chiến thuật), so với hiện trạng.
Mục 1–11 là thiết kế đề xuất ban đầu; **mục 12 ghi lại bản đã triển khai trên nhánh `feature/ddd-migration`**
(chỗ nào khác đề xuất thì theo mục 12).

Mục lục:

1. [Tóm tắt thay đổi](#1-tóm-tắt-thay-đổi)
2. [Cái gì giữ nguyên](#2-cái-gì-giữ-nguyên)
3. [DDD chiến lược: subdomain và context map](#3-ddd-chiến-lược-subdomain-và-context-map)
4. [Ngôn ngữ chung (ubiquitous language)](#4-ngôn-ngữ-chung-ubiquitous-language)
5. [Cấu trúc chuẩn bên trong một service](#5-cấu-trúc-chuẩn-bên-trong-một-service)
6. [Mô hình từng bounded context](#6-mô-hình-từng-bounded-context)
7. [Ví dụ chi tiết: ordering-service](#7-ví-dụ-chi-tiết-ordering-service)
8. [Domain event và integration event](#8-domain-event-và-integration-event)
9. [Thay đổi ở common/*](#9-thay-đổi-ở-common)
10. [Lộ trình chuyển đổi](#10-lộ-trình-chuyển-đổi)
11. [Đánh đổi](#11-đánh-đổi)

---

## 1. Tóm tắt thay đổi

Hệ thống hiện tại **đã đúng DDD ở mức chiến lược**: mỗi service là một bounded context, database-per-service, tham chiếu
bằng ID, domain event qua Kafka + outbox. Phần thay đổi chủ yếu nằm **bên trong** từng service (DDD chiến thuật + kiến trúc hexagonal).

| Khía cạnh | Hiện tại | Sau khi chuyển DDD |
|---|---|---|
| Chia service | Theo vùng nghiệp vụ | Giữ nguyên, bổ sung phân loại core / supporting / generic |
| Package trong service | Theo tính năng, phẳng (`order/`, `payment/`; inventory để hết ở 1 package) | Theo lớp: `domain` / `application` / `adapter` / `config` |
| Entity | Gắn annotation framework (`@Table`, `@Entity`, `@MongoEntity`), nhiều setter | Domain model Java thuần; lớp persistence riêng ở adapter |
| Logic nghiệp vụ | Trong `*Service` (ví dụ `OrderService.TRANSITIONS`, `setStatus`) | Trong aggregate (`order.cancel(...)`, `order.ship()`) |
| Trạng thái | Hằng `int` (`Order.PENDING = 1`) | `enum` có mã số (`OrderStatus.PENDING(1)`), DB vẫn lưu số |
| Tiền, SKU, địa chỉ | `BigDecimal`, `String` | Value object `Money`, `Sku`, `ShippingAddress`… |
| Repository | Mỗi bảng một repository (`OrderItemRepository` riêng) | Mỗi **aggregate** một repository (port), OrderItem đi kèm Order |
| Gọi service khác | `WebClient` / REST client gọi thẳng trong service | Port ra (`StockPort`, `CatalogPort`) + adapter dịch mô hình (ACL) |
| Event | Service tự ghi outbox với payload `shared-events` | Aggregate sinh domain event → application dịch sang integration event → outbox |
| Kiểm tra ranh giới | Theo quy ước | Test kiến trúc tự động (ArchUnit) |

---

## 2. Cái gì giữ nguyên

- 10 service, cổng, gateway, route admin trong `GatewayConfig`.
- Schema Postgres / database Mongo, migration Flyway/Liquibase hiện có. **Chuyển DDD không bắt buộc đổi bảng**: lớp persistence ánh xạ
  vào đúng bảng cũ.
- Hợp đồng API (`ResponseData`, `PageResponse`, `BulkErrors`), đường dẫn REST, topic Kafka và payload trong `shared-events`.
  Frontend `nexus-pc` không phải sửa.
- Keycloak, `CurrentUser` / `AuthUser`, profile `local` / `dev`.
- Quy ước "không làm base CRUD generic": DDD càng không dùng CRUD generic, mỗi aggregate có hành vi riêng.

---

## 3. DDD chiến lược: subdomain và context map

### 3.1 Phân loại subdomain

| Loại | Bounded context (service) | Lý do |
|---|---|---|
| **Core**: điểm khác biệt của đề tài, đầu tư thiết kế kỹ nhất | **Catalog** (sản phẩm, rule tương thích, PC Builder), **Advisory** (ai-service: tư vấn RAG), **Ordering** (đặt hàng, thanh toán, voucher) | Rule engine tương thích và AI tư vấn là thứ đề tài muốn chứng minh; ordering chứa saga phức tạp nhất |
| **Supporting**: cần cho nghiệp vụ, tự viết nhưng đơn giản hơn | **Inventory**, **Cart**, **Review**, **Customer** (hồ sơ, địa chỉ) | Nghiệp vụ riêng của shop nhưng không phải điểm nhấn |
| **Generic**: bài toán phổ biến, dùng sẵn hoặc viết mỏng | **Identity** (Keycloak), **Media** (lưu file), **Notification** (in-app + email) | Không cần mô hình domain phong phú |

Gateway không phải bounded context, chỉ là hạ tầng.

### 3.2 Context map

```
                        ┌──────────────┐
                        │   Identity   │ (Keycloak, generic)
                        │   OHS / PL   │ JWT chuẩn OIDC
                        └──────┬───────┘
                               │ conformist: mọi context dùng `sub` làm UserId
        ┌──────────────────────┼──────────────────────────────────────────┐
        ▼                      ▼                                          ▼
┌──────────────┐  REST batch  ┌──────────────┐   Kafka order.*    ┌──────────────┐
│   Catalog    │◄─────ACL─────│   Ordering   │───────────────────►│  Inventory   │
│  (core, U)   │              │  (core)      │◄───────────────────│ (supporting) │
└──┬───────┬───┘              └──┬────┬──────┘   Kafka stock.*    └──────▲───────┘
   │       │ Kafka product.*     │    │ REST (token relay, ACL)          │
   │       ▼                     │    ▼                                  │
   │  ┌──────────────┐           │  ┌──────────────┐  ┌──────────────┐   │
   │  │  Advisory    │──ACL──────┼─►│     Cart     │  │   Customer   │   │
   │  │  (ai, core)  │ tools     │  │ (supporting) │  │ (supporting) │   │
   │  └──────────────┘ getPrice/ │  └──────────────┘  └──────────────┘   │
   │                   checkStock└──────────────────────────────────────►│ REST batch
   │ Kafka order.completed/returned, review.stats-changed (Catalog là downstream)
   ▼
┌──────────────┐  Kafka review.replied   ┌────────────────┐
│    Review    │────────────────────────►│  Notification  │◄── Kafka order.status-changed
│ (supporting) │                         │   (generic)    │
└──────────────┘                         └────────────────┘
```

Quan hệ giữa các context:

| Upstream → Downstream | Kiểu quan hệ DDD | Cách hiện thực |
|---|---|---|
| Catalog → Ordering, Cart, Review, Advisory | **Open Host Service + Published Language** | API batch `/products/batch` + DTO trong `shared-contracts`; downstream có **ACL** dịch sang mô hình riêng (ví dụ Ordering chỉ cần `ProductSnapshot{sku, name, price}`) |
| Inventory → Ordering, Cart, Advisory | OHS + PL | `/inventory/batch`, event `stock.*` |
| Ordering ↔ Inventory | **Partnership** (saga 2 chiều, đổi hợp đồng phải bàn cùng nhau) | Kafka `order.created/cancelled/shipped` ↔ `stock.reserved/reserve-failed` |
| Ordering, Review → Catalog | Catalog là downstream, nhận event | `order.completed/returned`, `review.stats-changed` |
| Catalog → Advisory | PL qua event | `product.updated/hidden` |
| Ordering, Review → Notification | PL qua event | `order.status-changed`, `review.replied` |
| Identity → tất cả | **Conformist** | Mọi context dùng nguyên `sub` (UUID) và role của Keycloak |

`shared-events` và `shared-contracts` chính là **Published Language**: hợp đồng công khai giữa các context, không phải mô hình domain.
Không context nào được dùng lại lớp domain của context khác.

---

## 4. Ngôn ngữ chung (ubiquitous language)

Thuật ngữ dùng thống nhất trong code, tài liệu và lúc trao đổi. Tên lớp/method đặt theo cột "Trong code".

| Thuật ngữ | Trong code | Nghĩa | Context |
|---|---|---|---|
| Sản phẩm | `Product` | Một mặt hàng bán, định danh bằng SKU | Catalog |
| SKU | `Sku` | Mã duy nhất của sản phẩm, dùng làm tham chiếu ở mọi context | Shared kernel |
| Rule tương thích | `CompatibilityRule` | Ràng buộc giữa hai loại linh kiện (socket, DDR, TDP…) | Catalog |
| Cấu hình PC | `PcBuild` | Bộ linh kiện khách tự lắp | Catalog |
| Giỏ hàng | `Cart` | Danh sách SKU + số lượng khách định mua, chưa giữ hàng | Cart |
| Đặt hàng | `Order.place(...)` | Tạo đơn từ giỏ, khóa giá tại thời điểm đặt | Ordering |
| Giữ hàng | `StockReservation` / `reserve` | Tạm trừ số lượng khả dụng cho một đơn, có hạn | Inventory |
| Nhả hàng | `release` | Hủy giữ hàng khi đơn hủy / quá hạn | Inventory |
| Xuất kho | `commit` / `StockMovement(OUT)` | Trừ tồn thật khi đơn chuyển sang giao | Inventory |
| Thanh toán | `Payment` | Một lần thử trả tiền qua cổng (VNPay…) | Ordering |
| Hoàn tiền | `Refund` | Trả lại tiền cho đơn đã thanh toán | Ordering |
| Mã giảm giá | `Voucher` / `VoucherUsage` | Khuyến mãi và lượt đã dùng | Ordering |
| Đánh giá | `Review` | Nhận xét + số sao của khách đã mua hàng | Review |
| Tài liệu tri thức | `KnowledgeDocument` | Tài liệu admin nạp cho RAG | Advisory |
| Phiên tư vấn | `ChatSession` | Một cuộc hội thoại với trợ lý AI | Advisory |

Lưu ý: cùng chữ "sản phẩm" nhưng ở Inventory chỉ là `Sku` + số lượng, ở Ordering là `OrderLine` với giá đã khóa.
Mỗi context có mô hình riêng là điều DDD **mong muốn**, không phải trùng lặp.

---

## 5. Cấu trúc chuẩn bên trong một service

Mỗi service theo kiến trúc **hexagonal (ports & adapters)**, domain ở lõi:

```
<service>/src/main/java/com/pcshop/<context>/
├── domain/                     Java thuần: KHÔNG import Spring, Quarkus, Reactor, Mutiny, Jackson, R2DBC, Panache
│   ├── <aggregate>/            mỗi aggregate một package: aggregate root, entity con, value object, enum, domain event
│   ├── service/                domain service (logic nhiều aggregate, ví dụ CompatibilityChecker)
│   └── DomainException.java    lỗi vi phạm quy tắc nghiệp vụ (application đổi sang BusinessException)
├── application/                use case: điều phối domain + port, quản lý transaction
│   ├── port/in/                interface use case (PlaceOrderUseCase…), command/query record
│   ├── port/out/               interface cần hạ tầng cung cấp (OrderRepository, StockPort, EventPublisher…)
│   └── <UseCase>Service.java   hiện thực port/in
├── adapter/
│   ├── in/web/                 REST controller / JAX-RS resource, DTO request/response, mapper DTO ↔ command
│   ├── in/messaging/           Kafka consumer → gọi use case
│   ├── in/scheduler/           job định kỳ (timeout, dọn outbox)
│   ├── out/persistence/        entity DB (@Table/@Entity/@MongoEntity), repository Spring Data/Panache, mapper domain ↔ entity
│   ├── out/http/               client gọi service khác, ACL dịch DTO của họ sang mô hình mình
│   └── out/messaging/          outbox + relay, dịch domain event → integration event (shared-events)
└── config/                     wiring bean, properties
```

### Quy tắc phụ thuộc

```
adapter ──► application ──► domain
   └───────────────────────────▲  (adapter được dùng domain để map, domain không biết ai cả)
```

- `domain` không phụ thuộc gì ngoài JDK (và `shared-kernel`).
- `application` chỉ phụ thuộc `domain`, `shared-kernel`, Reactor/Mutiny (port trả `Mono`/`Uni`), và `common-*` phần `CurrentUser`.
- `adapter` phụ thuộc tất cả; **không** adapter nào gọi adapter khác trực tiếp.
- Kiểm tra bằng ArchUnit (test trong mỗi service), build fail nếu vi phạm.

### Spring WebFlux và Quarkus

| | WebFlux + R2DBC (ordering) / Mongo reactive (review) | Quarkus + Panache (customer, inventory, media) / Mongo Panache (catalog, notification) |
|---|---|---|
| Domain | Đồng bộ, Java thuần | Đồng bộ, Java thuần |
| Port ra | Trả `Mono`/`Flux` | Imperative (`Optional<T>`, `List<T>`) hoặc `Uni` nếu service reactive |
| Persistence | `OrderRow` (`@Table`) + `OrderRowRepository extends ReactiveCrudRepository`, adapter `R2dbcOrderRepository implements OrderRepository` | `InventoryEntity` (`@Entity`) + `PanacheRepository`, adapter `PanacheInventoryRepository implements InventoryRepository` |
| Transaction | `TransactionalOperator` ở application | `@Transactional` ở application |

Panache **repository pattern** (quy ước hiện tại) vẫn giữ, chỉ chuyển vào `adapter/out/persistence`.
Domain method nên đồng bộ: load aggregate (async) → gọi hành vi (sync) → save (async). Không để `Mono` lọt vào domain.

### Audit và optimistic lock

- 4 cột `created_by/at`, `updated_by/at` là chuyện hạ tầng: nằm ở entity persistence (`AuditableRow`), không ở domain.
- `version` (optimistic lock) mang theo trong aggregate dưới dạng trường chỉ đọc để adapter ghi đúng bản; xung đột vẫn ra 409 như hiện tại.

---

## 6. Mô hình từng bounded context

Ký hiệu: **AR** = aggregate root, VO = value object, DE = domain event.

### 6.1 Catalog (core)

| Aggregate | Thành phần | Quy tắc bất biến chính |
|---|---|---|
| **Product** (AR) | `Sku`, `Slug`, `Money price`, `ProductStatus`, `Specs` (VO: thông số theo danh mục), `CompatAttributes` (VO), danh sách `PriceChange` | Vòng đời DRAFT → ACTIVE ↔ HIDDEN → DISCONTINUED, DISCONTINUED là cuối; giá > 0; đổi giá thì ghi `PriceChange` |
| **Category** (AR) | `CategoryCode`, bộ thuộc tính bắt buộc | Không xóa danh mục còn sản phẩm |
| **Brand** (AR) | tên, slug, `active` | |
| **CompatibilityRule** (AR) | cặp danh mục, loại rule, tham số | |
| **PcBuild** (AR) | owner `UserId`, danh sách `BuildSlot{category, sku}` | Mỗi slot một linh kiện (trừ RAM/ổ cứng cho nhiều) |

- Domain service: **`CompatibilityChecker`**: nhận danh sách linh kiện + rule, trả `CompatibilityReport`. Thuần, tất định, dễ unit test.
- DE: `ProductPublished`, `ProductPriceChanged`, `ProductHidden`, `ProductDiscontinued` → dịch thành `product.updated` / `product.hidden`.
- Nhận event: `order.completed/returned` → `product.recordSale(qty)` / `recordReturn`; `review.stats-changed` → `product.updateRating(avg, count)`.
- Excel import/export (`shared-excel`) là adapter vào (`adapter/in/excel`), gọi cùng use case như API.

### 6.2 Ordering (core)

| Aggregate | Thành phần | Quy tắc bất biến chính |
|---|---|---|
| **Order** (AR) | `OrderCode`, `UserId`, `OrderStatus`, danh sách `OrderLine` (entity con: `Sku`, tên, `Money unitPrice`, `Quantity`), `ShippingAddress` (VO), `PricingSummary` (VO: subtotal, discount, shipping, total), `PaymentMethod`, `PaymentStatus`, `List<StatusChange>` | Có ít nhất 1 dòng; total = subtotal − discount + shipping ≥ 0; chuyển trạng thái theo bảng hợp lệ; khách chỉ hủy khi PENDING / AWAITING_PAYMENT / CONFIRMED |
| **Payment** (AR) | `orderId`, `Money amount`, `PaymentStatus`, mã giao dịch cổng | Chỉ PENDING mới thành SUCCESS / FAILED / EXPIRED; số tiền khớp đơn |
| **Refund** (AR) | `paymentId`, `Money amount`, trạng thái | Tổng hoàn ≤ số đã trả |
| **Voucher** (AR) | `VoucherCode`, `DiscountPolicy` (VO: % hoặc số tiền, trần, đơn tối thiểu), thời hạn, lượt tối đa | Không áp khi hết hạn / hết lượt / đơn chưa đủ tối thiểu |

- `OrderStatusHistory` trở thành `StatusChange` **bên trong** aggregate Order (lưu bảng riêng ở adapter như cũ).
- `VoucherUsage` là bản ghi của Voucher (hoặc tách aggregate riêng nếu cần khóa đồng thời theo lượt).
- Checkout là **application service** (`PlaceOrderService`), không phải aggregate: nó lấy giỏ (CartPort), sản phẩm (CatalogPort),
  địa chỉ (CustomerPort), áp voucher rồi gọi `Order.place(...)`.
- Thống kê (`StatsController`) là **read model** (query thẳng DB ở adapter), không đi qua aggregate (CQRS mức nhẹ).

### 6.3 Inventory (supporting)

| Aggregate | Thành phần | Quy tắc bất biến chính |
|---|---|---|
| **StockItem** (AR, thay `Inventory`) | `Sku`, `WarehouseId`, `onHand`, `reserved` | `0 ≤ reserved ≤ onHand`; khả dụng = onHand − reserved |
| **StockReservation** (AR) | `orderCode`, danh sách dòng `{sku, warehouseId, qty}`, `ReservationStatus` (HOLD/CONFIRMED/RELEASED/EXPIRED), hạn giữ | Chỉ HOLD mới confirm / release / expire |
| **Warehouse** (AR) | mã, tên, `active` | |

- Domain service: **`ReservationAllocator`**: chia số lượng một dòng đơn vào nhiều kho theo thứ tự ưu tiên ("đủ hết hoặc không giữ gì").
- `StockMovement` là bản ghi bất biến do `StockItem` sinh ra mỗi lần nhập/xuất/điều chỉnh.
- DE: `StockReserved`, `StockReservationFailed` → `stock.reserved` / `stock.reserve-failed`.

### 6.4 Cart (supporting)

- **Cart** (AR, lưu Redis): `UserId`, danh sách `CartItem` (VO: `Sku`, `Quantity`). Quy tắc: số lượng 1..99, tối đa N dòng, gộp dòng trùng SKU.
- Giá và tồn **không** lưu trong Cart; khi hiển thị, application ghép dữ liệu từ `CatalogPort` + `InventoryPort` (read model).

### 6.5 Review (supporting)

- **Review** (AR): `Sku`, `UserId`, `Rating` (VO 1..5), nội dung, `ShopReply` (VO), trạng thái hiển thị.
  Quy tắc: chỉ khách đã mua (kiểm qua `PurchaseVerificationPort` → ordering) mới được viết; mỗi khách một review cho một SKU; chỉ trả lời một lần.
- DE: `ReviewPublished`, `ReviewHidden` → tính lại `RatingSummary` → `review.stats-changed`; `ReviewReplied` → `review.replied`.

### 6.6 Customer (supporting)

- **CustomerProfile** (AR): `UserId` (= `sub`), họ tên, SĐT, danh sách `Address` (entity con), địa chỉ mặc định.
  Quy tắc: tối đa N địa chỉ, luôn đúng một địa chỉ mặc định nếu có địa chỉ.
- `UserAddressRepository` riêng bị bỏ, địa chỉ lưu/nạp cùng profile.
- Quản lý tài khoản (khóa, đổi role) đi qua port `IdentityPort` → adapter `KeycloakAdminApi`.
- `LocationCatalog` (tỉnh/huyện/xã) là dữ liệu tham chiếu, đặt ở adapter, không phải domain.

### 6.7 Advisory (ai-service, core)

ai-service ít luật nghiệp vụ dạng CRUD, mô hình domain xoay quanh tri thức và hội thoại:

| Aggregate | Thành phần |
|---|---|
| **KnowledgeDocument** (AR) | nguồn (sản phẩm / tài liệu admin), `ContentHash`, danh sách `Chunk` (entity con); quy tắc: hash không đổi thì không re-embed, chunk ~2000 ký tự overlap 200 |
| **ChatSession** (AR) | `UserId`, danh sách `ChatMessage`, giới hạn độ dài bộ nhớ |
| **AiRequestLog** (AR) | yêu cầu, thời gian, phản hồi người dùng (like/dislike) |

- Domain service: `Chunker`, `HybridRanker` (0.7 vector + 0.3 full-text: công thức thuần, test được).
- Port ra: `EmbeddingPort`, `ChatModelPort` (adapter Ollama/LangChain4j), `VectorStorePort` (pgvector), `PricePort` + `StockPort`
  (ACL tới catalog/inventory, là nguồn cho tool `getPrice` / `checkStock`), `CompatibilityPort` (gọi rule engine của catalog).
- `ShopAssistant` / `ShopTools` (LangChain4j) là **adapter**: đổi thư viện LLM không ảnh hưởng domain.

### 6.8 Notification, Media (generic)

Giữ mô hình mỏng, chỉ tách port/adapter:

- Notification: **Notification** (AR: người nhận, loại, nội dung, `read`), port `MailSender` (Mailpit), `NotificationPush` (SSE).
- Media: **MediaFile** (AR) + `BucketPolicy` (domain policy), port `FileStorage` (đã có sẵn: `LocalDiskFileStorage`, sau thêm `SupabaseFileStorage`).
  Media hiện tại đã gần đúng hexagonal nhất.

---

## 7. Ví dụ chi tiết: ordering-service

### 7.1 Cây thư mục

```
ordering-service/src/main/java/com/pcshop/ordering/
├── domain/
│   ├── order/
│   │   ├── Order.java                  AR: place, markAwaitingPayment, confirm, markPaid, ship, complete, cancel, markReturned
│   │   ├── OrderLine.java              entity con
│   │   ├── OrderCode.java              VO
│   │   ├── OrderStatus.java            enum + bảng chuyển trạng thái (thay OrderService.TRANSITIONS)
│   │   ├── PricingSummary.java         VO
│   │   ├── ShippingAddress.java        VO
│   │   ├── PaymentMethod.java / PaymentStatus.java
│   │   ├── StatusChange.java           VO (thay OrderStatusHistory)
│   │   └── event/                      OrderPlaced, OrderConfirmed, OrderCancelled, OrderShipped, OrderCompleted, OrderReturned
│   ├── payment/                        Payment, Refund, PaymentLedger (domain service), event/PaymentSucceeded…
│   ├── voucher/                        Voucher, DiscountPolicy, VoucherUsage
│   └── DomainException.java
├── application/
│   ├── port/in/
│   │   ├── PlaceOrderUseCase.java      + PlaceOrderCommand
│   │   ├── ChangeOrderStatusUseCase.java
│   │   ├── CancelOrderUseCase.java
│   │   ├── HandleStockResultUseCase.java
│   │   ├── PayOrderUseCase.java / HandlePaymentCallbackUseCase.java / RefundUseCase.java
│   │   ├── ApplyVoucherUseCase.java
│   │   └── OrderQueries.java           đọc danh sách/chi tiết (read model)
│   ├── port/out/
│   │   ├── OrderRepository.java        Mono<Order> findByCode, Mono<Order> save(Order)
│   │   ├── PaymentRepository.java / RefundRepository.java / VoucherRepository.java
│   │   ├── CartPort.java / CatalogPort.java / CustomerPort.java
│   │   ├── PaymentGatewayPort.java     VNPay, cổng giả lập, sau này MoMo
│   │   └── EventPublisher.java         nhận domain event, ghi outbox
│   └── service/
│       ├── PlaceOrderService.java      (thay CheckoutService + OrderPlacementService)
│       ├── OrderLifecycleService.java  (thay phần transition của OrderService)
│       ├── OrderSagaService.java       (thay OrderSagaHandler)
│       ├── PaymentAppService.java / RefundAppService.java / VoucherAppService.java
│       └── OrderQueryService.java
├── adapter/
│   ├── in/web/                         OrderController, AdminOrderController, CheckoutController, PaymentController,
│   │                                   AdminRefundController, VoucherController, AdminVoucherController, StatsController, dto/
│   ├── in/messaging/StockEventListener.java
│   ├── in/scheduler/                   OrderTimeoutJob, MessagingCleanupJob
│   ├── in/excel/OrderExportService.java
│   ├── out/persistence/                OrderRow, OrderItemRow, OrderStatusHistoryRow, PaymentRow…, *RowRepository,
│   │                                   R2dbcOrderRepository (implements OrderRepository), OrderMapper, AuditableRow
│   ├── out/http/                       CartClient, CatalogClient, CustomerClient (ACL), VnpayClient (implements PaymentGatewayPort)
│   └── out/messaging/                  OutboxEventPublisher (implements EventPublisher), OutboxRelay, IntegrationEventMapper
└── config/                             AuditingConfig, MessagingConfig, ShippingProperties, PaymentProperties
```

Tương ứng file cũ → mới:

| Hiện tại | Sau |
|---|---|
| `order/Order.java` (entity + setter + hằng int) | `domain/order/Order.java` (hành vi) + `adapter/out/persistence/OrderRow.java` (`@Table("orders")`) |
| `order/OrderService.java` (`TRANSITIONS`, `transition`, `setStatus`) | `domain/order/OrderStatus.java` + `Order.changeStatus` + `application/service/OrderLifecycleService.java` |
| `order/OrderItemRepository.java` | Bỏ khỏi application; chỉ còn dùng nội bộ trong `R2dbcOrderRepository` |
| `checkout/CheckoutClients.java` | `adapter/out/http/{Cart,Catalog,Customer}Client` + port tương ứng |
| `messaging/Outbox.java` | `adapter/out/messaging/OutboxEventPublisher.java` |
| `order/OrderSagaHandler.java` | `application/service/OrderSagaService.java` (logic) + `adapter/in/messaging/StockEventListener.java` (nhận Kafka) |

### 7.2 Aggregate Order (rút gọn)

```java
package com.pcshop.ordering.domain.order;

public final class Order {
    private final Long id;
    private final OrderCode code;
    private final UUID userId;
    private final List<OrderLine> lines;
    private final PricingSummary pricing;
    private final ShippingAddress shippingAddress;
    private final PaymentMethod paymentMethod;
    private OrderStatus status;
    private PaymentStatus paymentStatus;
    private final List<StatusChange> history;
    private final List<DomainEvent> events = new ArrayList<>();
    private final long version;

    /** Tạo đơn mới: kiểm bất biến rồi phát OrderPlaced (inventory sẽ giữ hàng). */
    public static Order place(OrderCode code, UUID userId, List<OrderLine> lines, PricingSummary pricing,
                              ShippingAddress address, PaymentMethod method, Instant now) {
        if (lines.isEmpty()) throw new DomainException("ORDER_EMPTY", "Đơn hàng phải có ít nhất 1 sản phẩm");
        if (!pricing.matches(lines)) throw new DomainException("ORDER_PRICING_MISMATCH", "Tổng tiền không khớp");
        Order o = new Order(null, code, userId, lines, pricing, address, method,
                OrderStatus.PENDING, PaymentStatus.UNPAID, new ArrayList<>(), 0);
        o.events.add(new OrderPlaced(code, userId, lines, now));
        return o;
    }

    /** Saga: inventory đã giữ đủ hàng. */
    public void stockReserved(Instant now) {
        changeStatus(paymentMethod.isOnline() ? OrderStatus.AWAITING_PAYMENT : OrderStatus.CONFIRMED, "Đã giữ hàng", null, now);
    }

    public void cancelByCustomer(UUID actor, String reason, Instant now) {
        if (!userId.equals(actor)) throw new DomainException("FORBIDDEN", "Không phải đơn của bạn");
        if (!status.customerCancellable()) throw new DomainException("ORDER_NOT_CANCELLABLE", "Đơn không thể tự hủy");
        changeStatus(OrderStatus.CANCELLED, reason, actor, now);
    }

    public void ship(UUID actor, Instant now) { changeStatus(OrderStatus.SHIPPING, "Giao hàng", actor, now); }

    private void changeStatus(OrderStatus to, String reason, UUID actor, Instant now) {
        if (!status.canTransitionTo(to)) throw new DomainException("INVALID_TRANSITION", status + " → " + to);
        history.add(new StatusChange(status, to, reason, actor, now));
        status = to;
        events.add(OrderEvents.of(this, to, reason, now));   // OrderCancelled, OrderShipped…
    }

    public List<DomainEvent> pullEvents() { var e = List.copyOf(events); events.clear(); return e; }
    // getter chỉ đọc, KHÔNG có setter
}
```

```java
public enum OrderStatus {
    PENDING(1), AWAITING_PAYMENT(2), PAID(3), CONFIRMED(4), SHIPPING(5), COMPLETED(6), CANCELLED(7), RETURNED(8);

    private final int code;   // giá trị lưu DB, giữ nguyên như hiện tại

    public boolean canTransitionTo(OrderStatus to) {
        return switch (this) {
            case PENDING -> to == CONFIRMED || to == AWAITING_PAYMENT || to == CANCELLED;
            case AWAITING_PAYMENT -> to == PAID || to == CANCELLED;
            case PAID -> to == CONFIRMED || to == CANCELLED;
            case CONFIRMED -> to == SHIPPING || to == CANCELLED;
            case SHIPPING -> to == COMPLETED || to == RETURNED;
            case COMPLETED -> to == RETURNED;
            case CANCELLED, RETURNED -> false;
        };
    }

    public boolean customerCancellable() { return this == PENDING || this == AWAITING_PAYMENT || this == CONFIRMED; }
}
```

Hiện tại "nhân viên chỉ được hủy đơn PENDING, Saga tự chuyển" nằm trong `OrderService.TRANSITIONS`. Sau khi chuyển, phân biệt
"ai được chuyển" (nhân viên hay saga) nằm ở application (`OrderLifecycleService` chỉ cho nhân viên các đích hợp lệ),
còn "chuyển có hợp lệ không" nằm ở domain.

### 7.3 Application service (WebFlux)

```java
@Service
class OrderLifecycleService implements ChangeOrderStatusUseCase {
    private final OrderRepository orders;          // port ra
    private final EventPublisher events;           // port ra, ghi outbox
    private final TransactionalOperator tx;
    private final Clock clock;

    public Mono<Order> ship(String code, AuthUser staff) {
        return orders.findByCode(new OrderCode(code))
                .switchIfEmpty(Mono.error(new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy đơn")))
                .doOnNext(o -> o.ship(staff.id(), clock.instant()))     // domain: đồng bộ
                .flatMap(o -> orders.save(o)
                        .flatMap(saved -> events.publish(o.pullEvents()).thenReturn(saved)))
                .as(tx::transactional);                                   // lưu đơn + outbox cùng transaction
    }
}
```

`DomainException` được đổi sang `BusinessException(ErrorCode, msg)` ở application (hoặc mapper chung), nên envelope `ResponseData` trả về không đổi.

---

## 8. Domain event và integration event

DDD tách hai loại event:

| | Domain event | Integration event |
|---|---|---|
| Nơi định nghĩa | `domain/<aggregate>/event/` của từng service | `common/shared-events` (Published Language) |
| Phạm vi | Trong một bounded context | Giữa các context, qua Kafka |
| Ví dụ | `OrderShipped(orderCode, lines, at)` | Topic `order.shipped`, payload `OrderShippedEvent` |
| Đổi được tự do? | Có | Không: phải giữ tương thích, đổi thì bàn với context nhận |

Luồng:

```
Aggregate.method() → ghi domain event vào danh sách nội bộ
Application: save(aggregate) + EventPublisher.publish(pullEvents())  ── cùng transaction
OutboxEventPublisher: IntegrationEventMapper dịch domain → integration event, ghi bảng outbox
OutboxRelay (giữ nguyên): đọc outbox → gửi Kafka
Phía nhận: adapter/in/messaging kiểm ProcessedEvent (idempotent) → gọi use case của context mình
```

Outbox, idempotent consumer, dead-letter topic giữ nguyên như hiện tại, chỉ đổi chỗ đặt (vào `adapter/out/messaging` và `adapter/in/messaging`).

---

## 9. Thay đổi ở common/*

| Module | Hiện tại | Sau |
|---|---|---|
| `shared-kernel` (**mới**) | | VO dùng chung, tối thiểu: `Money` (VND, `BigDecimal`, không âm), `Sku`, `Quantity`. Java thuần, không phụ thuộc gì. Đổi phải cả nhóm đồng ý |
| `shared-contracts` | Envelope, PageResponse, ErrorCode, BusinessException, DTO batch | Giữ nguyên, xác định rõ là **Published Language** cho REST, chỉ dùng ở `adapter` và `application` |
| `shared-events` | Topic + payload | Giữ nguyên, là Published Language cho Kafka, chỉ dùng ở `adapter/*/messaging` |
| `common-webflux` / `common-quarkus` | CurrentUser, exception handler, Swagger, request-id | Giữ nguyên; thêm mapper `DomainException → envelope 400/409`; thêm rule ArchUnit dùng chung |
| `shared-excel` | Import/export Excel | Giữ nguyên, chỉ dùng ở `adapter/in/excel` |

Nguyên tắc: `domain` của service chỉ được import `shared-kernel`. Không đưa entity hay aggregate vào `common/*`.

---

## 10. Lộ trình chuyển đổi

Chuyển dần từng service, mỗi bước build + chạy được, API không đổi:

1. **Chuẩn bị**: tạo `common/shared-kernel` (`Money`, `Sku`, `Quantity`), thêm `DomainException` + mapper vào `common-*`, thêm ArchUnit (ban đầu chỉ cảnh báo).
2. **ordering-service trước** (core, nhiều logic nhất, có saga): tách `domain/order` + `OrderStatus`, chuyển `TRANSITIONS` vào enum,
   thêm `OrderRow` + mapper, rồi lần lượt `payment`, `voucher`. Viết unit test cho `Order` / `OrderStatus` (không cần DB, Kafka).
3. **inventory-service** (đối tác saga): `StockItem`, `StockReservation`, `ReservationAllocator`; chạy lại saga đầu-cuối.
4. **catalog-service**: `Product` + `CompatibilityChecker` (làm cùng việc "Rule engine tương thích + PC Builder" trong kế hoạch).
5. **ai-service**: tách port `EmbeddingPort` / `ChatModelPort` / `VectorStorePort`, đưa LangChain4j vào adapter.
6. **cart, review, customer**: aggregate đơn giản, làm nhanh.
7. **notification, media**: chỉ sắp lại package theo `domain` / `application` / `adapter`.
8. Bật ArchUnit chế độ **fail build**. Cập nhật CLAUDE.md (quy ước package mới) và chương "Phân tích và thiết kế" của báo cáo (context map, aggregate).

Kiểm tra sau mỗi bước: `mvn clean install`, các API mẫu README mục 6, luồng đặt hàng COD + VNPay giả lập, hủy đơn, hoàn tiền.

---

## 11. Đánh đổi

**Được:**

- Quy tắc nghiệp vụ nằm một chỗ (aggregate), đọc `Order.java` là hiểu vòng đời đơn hàng.
- Unit test domain không cần Docker, chạy vài mili giây.
- Đổi hạ tầng (MoMo, Supabase Storage, LLM khác, R2DBC → JPA) chỉ đụng adapter.
- Báo cáo đồ án có thêm nội dung: context map, phân loại subdomain, aggregate, ArchUnit.

**Mất:**

- Số file tăng khoảng 2–3 lần (domain + row + mapper + port + adapter cho mỗi aggregate).
- Mapping domain ↔ persistence viết tay, dễ sai khi thêm cột (cần test mapper).
- Reactive làm code application dài hơn (load → hành vi → save → publish).
- Với context generic (media, notification) gần như chỉ có chi phí, không có lợi.
- Tốn thời gian trong lộ trình 16 tuần, cạnh tranh với việc còn lại (rule engine, frontend, CI).

**Khuyến nghị:** nếu không đủ thời gian chuyển hết, làm **ordering + inventory + catalog** (core và saga) theo DDD đầy đủ,
các service còn lại giữ cấu trúc hiện tại. Báo cáo ghi rõ "DDD chiến lược toàn hệ thống, DDD chiến thuật cho core domain":
đây cũng là cách DDD khuyên (đầu tư thiết kế vào core, generic thì làm mỏng).

---

## 12. Bản đã triển khai (nhánh `feature/ddd-migration`)

Cả 9 service nghiệp vụ đã chuyển sang cấu trúc `domain` / `application` / `adapter` / `config`. Gateway giữ nguyên.
API REST, JSON trả về (tên và thứ tự trường), topic Kafka, bảng / collection đều **không đổi**.

### 12.1 Khác với đề xuất

| Đề xuất | Đã làm | Lý do |
|---|---|---|
| `application/port/in` (interface use case) | Không có: application service chính là cổng vào | Mỗi use case chỉ có một hiện thực, interface thêm chỉ là thủ tục |
| `Money` dùng khắp domain | Dùng ở ordering (đơn, thanh toán, voucher); catalog giữ `BigDecimal` | Giá catalog đi thẳng ra JSON và Mongo `Decimal128`, đổi qua lại không thêm quy tắc nào |
| `OrderStatus.canTransitionTo` gộp quyền | Tách `canTransitionTo` (mọi bước hợp lệ) và `staffCanTransitionTo` (nhân viên: PENDING chỉ được hủy) | Giữ đúng quy tắc cũ của `OrderService.TRANSITIONS` |
| Cart là aggregate nạp / lưu cả giỏ | `CartRules` (domain service thuần) + port `CartStore` | Giữ lệnh nguyên tử `HINCRBY` của Redis, không mất cộng dồn khi hai request cùng lúc |
| Address là entity con của CustomerProfile | Aggregate `AddressBook` riêng (theo user) | Khách có thể có địa chỉ trước khi có hồ sơ; hai bảng độc lập |
| Domain event cho mọi context | Ordering: domain event (`OrderPlaced`, `OrderStatusChanged`, `CancellationReasserted`) → outbox. Context khác: port gửi event có kiểu (`SagaMessaging`, `ReviewEvents`, `ProductEventPublisher`) | Ordering có nhiều tác dụng phụ theo event; context khác chỉ báo ra ngoài |
| Read model tách hẳn | Có port `*Queries` trả view; ghi xong đọc lại view để JSON giữ cột audit | Audit (`created_*`, `updated_*`) là việc của hạ tầng, không nằm trong aggregate |

### 12.2 Bản đồ theo service

| Service | Domain (Java thuần) | Port chính | Adapter |
|---|---|---|---|
| ordering | `Order` (+ `OrderLine`, `OrderStatus`, `OrderPricing`, event), `Payment`, `Refund`, `Voucher`, `ShippingFeePolicy` | `OrderRepository`, `OrderQueries`, `PaymentRepository`, `VoucherRepository`, `CartPort`, `AddressBookPort`, `EventPublisher`, `PaymentGatewayPort` | R2DBC row + mapper, outbox, WebClient, VNPay |
| inventory | `StockItem`, `StockReservation`, `ReservationAllocator`, `Warehouse` | `StockItemRepository`, `ReservationRepository`, `SagaMessaging`, `UnitOfWork`, `ProductCatalogPort` | Panache entity, outbox, REST client catalog, Excel |
| catalog | `Product`, `Category`, `Brand`, `CompatibilityRule` + `CompatibilityChecker` (rule engine), `PcBuild` | `ProductRepository`, `ProductQueries`, `ProductEventPublisher`, `ProcessedEvents`… | Mongo document + mapper, Kafka emitter, Excel |
| customer | `CustomerProfile`, `AddressBook`, `AccessGrant`, `AccountPolicy` | `CustomerPorts.*`, `IdentityProvider` (Keycloak), `LocationDirectory` | Panache, Keycloak Admin API, file JSON địa giới |
| cart | `CartRules`, `CartView`, `ProductSnapshot` | `CartStore`, `ProductCatalogPort` | Redis Hash, WebClient catalog/inventory |
| review | `Review`, `ReviewStatus`, `RatingSummary` | `ReviewPorts.*` | Mongo, outbox, WebClient catalog/ordering |
| notification | `Notification`, `NotificationTemplates` | `NotificationRepository`, `NotificationPush`, `OrderStatusMailer` | Mongo, SSE (`adapter/sse`, hai chiều), mailer |
| media | `MediaFile`, `BucketPolicy`, `Actor` | `MediaFileRepository`, `FileStorage` | Panache, ổ đĩa |
| ai | `KnowledgeRules`, `ProductKnowledge`, `ChatRules`, `SourceType` | `KnowledgeStore`, `AiPorts.*` (embedding, catalog, trợ lý, phiên chat, nhật ký) | LangChain4j (`adapter/out/llm`), pgvector, Mongo |

Lỗi nghiệp vụ trong domain ném `DomainException` (`common/shared-kernel`); `common-webflux` / `common-quarkus` đổi sang
envelope như `BusinessException`, `BulkErrors.tryRun` gom được cả hai.

### 12.3 Kiểm tra

- Mỗi service có `ArchitectureTest` (ArchUnit): domain không phụ thuộc framework / hạ tầng; application không phụ thuộc
  adapter; adapter vào không gọi thẳng adapter ra. Build lỗi nếu vi phạm.
- Unit test domain (không cần Docker): vòng đời đơn, voucher, giữ hàng, rule engine tương thích, sổ địa chỉ, giỏ hàng,
  review, thông báo, luật bucket, kho tri thức.
- `mvn clean install`: 17 module build thành công, toàn bộ test qua.
- Chạy thật cả 10 service (profile `local`) qua gateway: saga đặt hàng COD / online (giữ hàng, nhả hàng khi hủy),
  thanh toán cổng giả lập, nhân viên đổi trạng thái, trả hàng → hoàn tiền, sold_count và điểm sao về catalog,
  review "đã mua hàng", thông báo, rule engine, PC Builder, vòng đời / giá sản phẩm, nhập / điều chỉnh kho, voucher,
  sổ địa chỉ, upload file, quản lý user, chat AI (RAG + tool). JSON trả về giữ nguyên tên trường.

### 12.4 Vấn đề có từ trước (không do chuyển DDD)

- ai-service nhận `product.updated` và `product.hidden` trên hai channel song song: sản phẩm vừa tạo rồi ẩn ngay có thể
  được index SAU khi đã gỡ (embed mất vài giây) và nằm lại trong kho tri thức. Bù bằng `POST /admin/knowledge/sync-products`;
  sửa triệt để: một channel cho cả hai event, hoặc `reindex` kiểm tra lại trạng thái sau khi embed xong.

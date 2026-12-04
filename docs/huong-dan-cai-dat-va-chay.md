# Hướng dẫn cài đặt và chạy chương trình PC Shop

Tài liệu này hướng dẫn cài đặt môi trường, khởi chạy hạ tầng, backend microservices (Spring WebFlux + Quarkus) và frontend (`nexus-pc`) trên máy local hoặc qua Docker.

---

## 1. Yêu cầu phần mềm

| Công cụ | Phiên bản khuyến nghị | Mục đích |
|---|---|---|
| **JDK** | 21 (Temurin / Oracle / Corretto) | Biên dịch và chạy 10 service Java |
| **Maven** | 3.9+ (hoặc dùng Maven tích hợp trong IntelliJ) | Build monorepo `pom.xml` |
| **Node.js & npm** | Node.js 22+ | Cài đặt và chạy frontend `nexus-pc` |
| **Docker Desktop** | Bản mới nhất (kèm Docker Compose v2) | Chạy hạ tầng: Postgres + pgvector, MongoDB, Redis, Kafka, Keycloak, Mailpit |
| **Ollama** | Bản mới nhất (tùy chọn nếu dùng AI) | Chạy LLM local (`qwen2.5:7b`, `bge-m3`) cho `ai-service` |
| **IntelliJ IDEA** | Ultimate (khuyên dùng) hoặc Community | Hỗ trợ sẵn run configuration trong thư mục `.run/` |

Kiểm tra nhanh phiên bản trên terminal:

```bash
java -version
mvn -version
node -v
npm -v
docker compose version
```

---

## 2. Clone mã nguồn & cấu hình môi trường

```bash
git clone https://github.com/Ongoing10/pc-shop.git
cd pc-shop
```

### 2.1. Profile `local` (chạy hoàn toàn trên máy — khuyên dùng khi mới setup)
- **Backend:** Không cần tạo `.env` ở thư mục gốc (dùng cấu hình `local` kết nối tới Docker Compose trên `localhost`).
- **Frontend (`nexus-pc`):** Tạo file `nexus-pc/.env` từ mẫu:

```bash
cp nexus-pc/.env.example nexus-pc/.env
```

Các biến mặc định trong `nexus-pc/.env.example`:
- `VITE_API_BASE_URL="http://localhost:8000/api/v1"`
- `VITE_KEYCLOAK_URL="http://localhost:8180"`
- `VITE_KEYCLOAK_REALM="pcshop"`
- `VITE_KEYCLOAK_CLIENT_ID="pcshop-web"`

### 2.2. Profile `dev` (dùng chung Supabase + MongoDB Atlas)
1. Copy `.env.example` ở thư mục gốc thành `.env` và điền thông tin Supabase, MongoDB Atlas, VNPay/Email (không commit `.env`).
2. Các service Spring tự đọc `.env`; các service Quarkus đọc biến môi trường hệ thống (trên Windows cần nạp `.env` vào User Environment Variables rồi khởi động lại IDE).

---

## 3. Khởi động hạ tầng (Docker Compose)

Tại thư mục gốc dự án, chạy:

```bash
docker compose up -d
```

Lệnh này khởi động các container trong [docker-compose.yml](file:///f:/Nhom9/JavaWeb/pc-shop/pc-shop/docker-compose.yml):

| Dịch vụ | Cổng | Ghi chú |
|---|---|---|
| PostgreSQL (`pgvector/pgvector:pg16`) | `5432` | User/Pass/DB: `pcshop` / `pcshop` / `pcshop` |
| MongoDB (`mongo:7`) | `27017` | Không mật khẩu |
| Redis (`redis:7-alpine`) | `6379` | Lưu giỏ hàng |
| Kafka (`apache/kafka:3.9.0`) | `9092` | Event bus giữa các service |
| Keycloak (`26.0.0`) | `8180` | Admin console: `admin` / `admin`. Lần đầu mất ~30–60s để import realm `pcshop` |
| Mailpit | `1025` (SMTP), `8025` (Web UI) | Xem email test tại `http://localhost:8025` |

### Nếu sử dụng `ai-service` (AI/RAG)
- **Cách 1 (khuyên dùng trên Windows có GPU):** Cài Ollama trực tiếp tại https://ollama.com rồi chạy:
  ```bash
  ollama pull qwen2.5:7b
  ollama pull bge-m3
  ```
- **Cách 2 (chạy Ollama trong Docker):**
  ```bash
  docker compose --profile ai up -d
  ```
*(Nếu chưa pull trước, `ai-service` sẽ tự tải model thiếu ở chế độ nền khi khởi động.)*

---

## 4. Cài đặt và chạy Backend

### Bước 1: Build toàn bộ monorepo (bắt buộc lần đầu)
Các service Quarkus cần các module dùng chung trong `common/*` được cài vào Maven local repository (`~/.m2`):

```bash
mvn clean install -DskipTests
```

*(Khi có thay đổi trong `common/*`, cần chạy lại lệnh này trước khi khởi động lại service.)*

### Bước 2: Chạy các service

#### Cách A: Chạy bằng IntelliJ IDEA (khuyên dùng)
1. Mở thư mục gốc `pc-shop` bằng IntelliJ IDEA (*File → Open*) và đợi Maven import xong.
2. Kiểm tra JDK 21 tại *File → Project Structure → SDK* và *Settings → Build, Execution, Deployment → Build Tools → Maven → Runner → JRE*.
3. Trong cửa sổ **Run / Services**, chạy **`0. Build all (mvn install)`** (nếu chưa chạy ở Bước 1).
4. Chạy **`All services [local]`** để bật toàn bộ 10 service, hoặc chạy lẻ từng service trong nhóm `local` (cấu hình nằm ở thư mục `.run/`).

#### Cách B: Chạy bằng dòng lệnh (CLI)
Mở từng terminal cho mỗi service cần chạy với profile `local`:

- **Nhóm Spring WebFlux** (`gateway`, `cart-service`, `ordering-service`, `review-service`):
  ```bash
  mvn -pl gateway spring-boot:run -Dspring-boot.run.profiles=local
  mvn -pl cart-service spring-boot:run -Dspring-boot.run.profiles=local
  mvn -pl ordering-service spring-boot:run -Dspring-boot.run.profiles=local
  mvn -pl review-service spring-boot:run -Dspring-boot.run.profiles=local
  ```
- **Nhóm Quarkus** (`customer-service`, `catalog-service`, `inventory-service`, `media-service`, `notification-service`, `ai-service`):
  ```bash
  cd catalog-service
  mvn quarkus:dev -Dquarkus.profile=local
  ```
  *(Tương tự cho các service Quarkus còn lại.)*

### Danh sách cổng các service Backend

| Service | Framework | Cổng | Swagger UI |
|---|---|---|---|
| `gateway` | Spring Cloud Gateway | `8000` | — |
| `customer-service` | Quarkus + Postgres | `8081` | `http://localhost:8081/q/swagger-ui` |
| `catalog-service` | Quarkus + MongoDB | `8082` | `http://localhost:8082/q/swagger-ui` |
| `cart-service` | Spring WebFlux + Redis | `8083` | `http://localhost:8083/swagger-ui.html` |
| `ordering-service` | Spring WebFlux + R2DBC | `8084` | `http://localhost:8084/swagger-ui.html` |
| `inventory-service` | Quarkus + Postgres | `8085` | `http://localhost:8085/q/swagger-ui` |
| `review-service` | Spring WebFlux + MongoDB | `8086` | `http://localhost:8086/swagger-ui.html` |
| `ai-service` | Quarkus + LangChain4j + pgvector | `8087` | `http://localhost:8087/q/swagger-ui` |
| `media-service` | Quarkus + Postgres | `8088` | `http://localhost:8088/q/swagger-ui` |
| `notification-service` | Quarkus + MongoDB | `8089` | `http://localhost:8089/q/swagger-ui` |

---

## 5. Cài đặt và chạy Frontend (`nexus-pc`)

Mở terminal mới tại thư mục `nexus-pc`:

```bash
cd nexus-pc
npm ci
npm run dev
```

Ứng dụng web chạy tại: **`http://localhost:3000`**

Các lệnh hữu ích khác trong `nexus-pc`:
- Kiểm tra kiểu TypeScript: `npm run lint`
- Build bản production (`dist/`): `npm run build`

---

## 6. Kiểm tra hoạt động & tài khoản test

1. **Kiểm tra API danh mục qua Gateway:**
   Mở trình duyệt hoặc gọi `GET http://localhost:8000/api/v1/categories` (hoặc trực tiếp `http://localhost:8082/api/v1/categories`) phải trả về 8 danh mục mẫu.
2. **Tài khoản test (mật khẩu chung: `123456`):**
   - Khách hàng: `customer1`, `customer2` (role `CUSTOMER`)
   - Nhân viên: `staff1` (role `STAFF`)
   - Quản trị viên: `admin1` (role `ADMIN`, `STAFF`)
3. **Chạy unit test & ArchUnit toàn bộ backend:**
   ```bash
   mvn test
   ```

---

## 7. Build Docker image (tùy chọn)

Dự án đã có sẵn Dockerfile cho backend và frontend để dùng với CI/CD hoặc chạy container:

- **Build backend JAR/quarkus-app rồi đóng gói image:**
  ```bash
  mvn clean package -DskipTests

  # Ví dụ build service Spring (gateway, cart-service, ordering-service, review-service):
  docker build -f infra/docker/Dockerfile.spring --build-arg SERVICE_NAME=gateway --build-arg PORT=8000 -t pc-shop/gateway:local .

  # Ví dụ build service Quarkus (catalog-service, customer-service, ...):
  docker build -f infra/docker/Dockerfile.quarkus --build-arg SERVICE_NAME=catalog-service --build-arg PORT=8082 -t pc-shop/catalog-service:local .
  ```
- **Build image frontend (`nexus-pc`):**
  ```bash
  docker build -t pc-shop/nexus-pc:local ./nexus-pc
  docker run -p 3000:80 pc-shop/nexus-pc:local
  ```

---

## 8. Xử lý sự cố thường gặp

- **Service Quarkus báo không tìm thấy `common-quarkus`:** Chưa chạy `mvn clean install -DskipTests` ở thư mục gốc.
- **Lỗi `release version 21 not supported`:** Kiểm tra lại Maven/IntelliJ đang trỏ đúng JDK 21.
- **Mọi API trả về `401 Unauthorized`:** Đảm bảo Keycloak đang chạy tại `http://localhost:8180` và token chưa hết hạn.
- **Lỗi OIDC khi khởi động service Quarkus:** Keycloak chưa khởi động xong; kiểm tra log bằng `docker compose logs -f keycloak`.
- **Reset sạch dữ liệu local (Postgres, MongoDB, Keycloak):**
  ```bash
  docker compose down -v
  docker compose up -d
  ```
  *(Lưu ý: lệnh `-v` sẽ xóa toàn bộ dữ liệu local trong các volume Docker.)*

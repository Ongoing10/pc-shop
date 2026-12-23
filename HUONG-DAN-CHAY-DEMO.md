# Hướng dẫn chạy demo PC Shop trên Minikube

Mọi lệnh chạy trong **PowerShell**, tại thư mục gốc dự án (`F:\Nhom9\JavaWeb\pc-shop\pc-shop`).

## Cách nhanh: một lệnh

```powershell
.\demo.ps1             # bật toàn bộ, mở web và Grafana
.\demo.ps1 -LoadTest   # như trên, mở thêm cửa sổ tạo tải để demo cập nhật
.\demo.ps1 -Status     # xem trạng thái
.\demo.ps1 -Stop       # tắt hết (dữ liệu được giữ)
```

Lần đầu trên máy, nếu PowerShell báo `running scripts is disabled`, chạy một lần:
`Set-ExecutionPolicy -Scope CurrentUser RemoteSigned`.

`demo.ps1` làm lần lượt các việc dưới đây. Bước nào đã xong thì bỏ qua, nên chạy lại bao nhiêu lần cũng được.
Gặp lỗi thì script dừng ở đúng bước đó và in lệnh để kiểm tra.

| Bước | Việc làm | Thời gian |
|---|---|---|
| 1 | Docker Desktop chưa chạy thì mở và chờ; dừng `docker compose` nếu đang chạy (không xóa dữ liệu); cảnh báo khi ổ C còn dưới 5 GB | ~1 phút |
| 2 | Bật Minikube (`MINIKUBE_HOME` mặc định `F:\minikube`). Chưa có cluster thì tạo mới (2 CPU, 8000 MB, đĩa 20g) | 1–2 phút |
| 3 | Tạo ConfigMap; build và nạp image còn thiếu. **Lần đầu:** apply manifest, nạp dữ liệu mẫu từ `pcshop_postgres_dump.sql` và `pcshop_mongo_dump.archive` | lần đầu 15–30 phút |
| 4 | Chờ hạ tầng sẵn sàng; service nào chưa chạy thì bật **lần lượt từng cái** (node 2 CPU không chịu được 10 JVM khởi động cùng lúc) | tối đa ~15 phút |
| 5 | Chạy nền các port-forward, **tự nối lại** khi pod bị thay (vd lúc cập nhật gateway); gọi thử `GET /api/v1/categories` | ~10 giây |
| 6 | Mở trình duyệt và in địa chỉ | |

Sau khi xong:

| Thành phần | Địa chỉ | Tài khoản |
|---|---|---|
| Web | http://localhost:3000 | `customer1` / `123456` (quản trị: `admin1` / `123456`) |
| API Gateway | http://localhost:8000 | |
| Keycloak | http://localhost:8180 | `admin` / `admin` |
| Grafana | http://localhost:3001 | `admin` / `admin`, dashboard **PC Shop - Microservices Overview** |
| Prometheus | http://localhost:9090 | |

Tham số khác: `-NoBrowser` (không mở trình duyệt), `-NoRestore` (lần đầu không nạp dữ liệu mẫu),
`-MinikubeHome`, `-Cpus`, `-MemoryMb`, `-DiskSize` (chỉ dùng khi tạo cluster mới).

## Demo cập nhật không gián đoạn

Mở cửa sổ tạo tải bằng `.\demo.ps1 -LoadTest`, hoặc chạy ở một terminal riêng:

```powershell
.\infra\k8s\scripts\load-test.ps1 -LogFile .\load-demo.log
```

Mỗi giây cửa sổ này in một dòng; suốt buổi demo mọi dòng phải là `loi=0`.

Ở một terminal khác, chạy lần lượt các kịch bản. Mỗi lần cập nhật phải dùng một **tag chưa dùng bao giờ**
(xem các tag đã dùng: `kubectl rollout history deploy/<service> -n pc-shop`).

```powershell
# KB1: cập nhật thành công (sửa code catalog-service trước khi chạy)
.\infra\k8s\scripts\deploy-update.ps1 -Service catalog-service -Tag v10 -Message "Mô tả thay đổi"

# KB2: bản lỗi, tự quay lại
.\infra\k8s\scripts\deploy-update.ps1 -Service catalog-service -Tag v11-loi -Faulty

# KB3: quay lại thủ công một phiên bản cũ
kubectl rollout history deploy/catalog-service -n pc-shop
kubectl rollout undo deploy/catalog-service -n pc-shop --to-revision=<số trong cột REVISION>

# KB4: cập nhật gateway (cổng vào của mọi request)
.\infra\k8s\scripts\deploy-update.ps1 -Service gateway -Tag v10 -SkipMaven
```

Kết quả mong đợi:

- KB1, KB4: script in `XONG`.
- KB2: script in `BẢN MỚI LỖI` rồi `Đã quay lại`.
- Cửa sổ tạo tải: luôn `loi=0`.
- Grafana: panel "HTTP 5xx Error Rate" bằng 0; panel "Pods UP by version" chuyển từ bản cũ sang bản mới.

Mô tả chi tiết từng kịch bản, cách bật cập nhật tự động qua CI/CD và kết quả đo: [docs/kich-ban-cap-nhat.md](docs/kich-ban-cap-nhat.md).

## Chạy từng bước bằng tay

Dùng khi cần xem từng bước hoặc khi `demo.ps1` báo lỗi. Các bước dưới đây giả định cluster đã cài
(lần đầu cài từ con số 0: xem [infra/k8s/README.md](infra/k8s/README.md)).

**Bước 1: bật Minikube.** Mở Docker Desktop và chờ góc dưới hiện **Engine running**. Mở terminal mới rồi chạy:

```powershell
docker compose stop
minikube start
```

Chờ thấy dòng `Done! kubectl is now configured to use "minikube"`. Chưa thấy dòng này thì đừng chạy `kubectl`.

**Bước 2: bật lần lượt từng service** (khoảng 15 phút):

```powershell
$svcs = 'customer-service','inventory-service','media-service','ai-service','cart-service','ordering-service','review-service','gateway','catalog-service','notification-service'
foreach ($s in $svcs) { kubectl scale deploy/$s -n pc-shop --replicas=0 }
foreach ($s in $svcs) { kubectl scale deploy/$s -n pc-shop --replicas=1; kubectl rollout status deploy/$s -n pc-shop --timeout=420s }
kubectl get pods -n pc-shop
```

Cột READY của mọi pod phải là `1/1`.

**Bước 3: mở truy cập.** Mỗi lệnh chạy ở một terminal riêng và để nguyên, không tắt:

```powershell
kubectl port-forward -n pc-shop svc/nexus-pc 3000:80
kubectl port-forward -n pc-shop svc/gateway 8000:8000
kubectl port-forward -n pc-shop svc/keycloak 8180:8180
kubectl port-forward -n monitoring svc/grafana 3001:3000
```

Khi chạy bằng tay, port-forward của gateway sẽ đứt lúc cập nhật gateway (`lost connection to pod`).
Khi đó chạy lại lệnh ở terminal đó.

**Bước 4: tắt.** Bấm Ctrl+C ở các terminal port-forward, rồi chạy `minikube stop`.

## Xử lý sự cố

| Lỗi | Cách xử lý |
|---|---|
| `localhost:8080 ... actively refused` | Minikube chưa chạy. Chạy `.\demo.ps1`, hoặc `minikube start` và chờ thấy `Done!` |
| `running scripts is disabled` | Chạy một lần `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned` |
| `minikube` báo không có profile | Mở terminal mới để nhận `MINIKUBE_HOME`, hoặc chạy `$env:MINIKUBE_HOME='F:\minikube'` |
| Pod khởi động lại liên tục | Chạy lại `.\demo.ps1`: script bật lại lần lượt những service chưa sẵn sàng |
| Web hoặc Grafana không mở được | Port-forward bị tắt. Chạy lại `.\demo.ps1` (khoảng 10 giây nếu mọi thứ đang chạy) |
| `deploy-update.ps1` báo "Deployment đang chạy đúng image" | Tag đó đã dùng rồi, đổi sang tag khác |
| Docker hoặc minikube treo | Ổ C sắp đầy. Giải phóng chỗ, tắt Docker Desktop, chạy `wsl --shutdown`, rồi chạy lại `.\demo.ps1` |

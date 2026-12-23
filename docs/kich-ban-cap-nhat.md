# Kịch bản cập nhật tự động và giám sát (Minikube)

Mục tiêu khi demo: cập nhật một service **trong lúc hệ thống đang phục vụ** mà người dùng không gặp lỗi;
bản mới hỏng thì hệ thống **tự quay lại** bản cũ; mọi bước đều **nhìn thấy trên Grafana**.

Tiêu chí đạt:

| Tiêu chí | Đo bằng |
|---|---|
| Cập nhật thành công không làm rớt request | Công cụ tạo tải: `tong ... loi=0`; Grafana "HTTP 5xx Error Rate" = 0 |
| Bản lỗi không ảnh hưởng người dùng, tự quay lại | `deploy-update.ps1` báo "Tự quay lại", thoát mã 1; tải vẫn `loi=0` |
| Theo dõi được phiên bản đang chạy | Grafana "Pods UP by version"; `kubectl rollout history` |

## 1. Các thành phần

| Thành phần | File | Vai trò |
|---|---|---|
| Chiến lược RollingUpdate | `infra/k8s/base/kustomization.yaml` | `maxSurge 1, maxUnavailable 0`: pod mới phải qua readinessProbe thì pod cũ mới bị tắt |
| startupProbe / readinessProbe | như trên + `services-*.yaml` | Pod chưa khởi động xong không nhận request; bản mới không lên thì rollout dừng |
| `preStop: sleep 10s` | như trên | Pod cũ còn nhận request 10s trong lúc Service gỡ nó khỏi endpoints, tránh 502/503 |
| Script cập nhật | `infra/k8s/scripts/deploy-update.ps1` | Build → nạp image → `kubectl set image` → theo dõi → lỗi thì `rollout undo` |
| Tạo tải | `infra/k8s/scripts/load-test.ps1` + `infra/k8s/demo/load-generator.yaml` | Pod `curl` trong cluster gọi gateway liên tục, in OK/lỗi từng giây |
| Thu metrics | `infra/k8s/monitoring/prometheus.yaml` | `kubernetes_sd` thu từng pod; nhãn `service`, `pod`, `version` (= tag image) |
| Dashboard | `infra/monitoring/grafana/dashboards/pcshop-overview.json` | Health, Pods UP by version, 5xx, RPS theo service và theo pod, p95, heap, CPU |
| CD tự động | `.github/workflows/cd.yml` job `deploy-minikube` | Push code → build/đẩy image GHCR → runner trên máy demo gọi `deploy-update.ps1` |

Vì sao tạo tải **trong** cluster: `kubectl port-forward` gắn cứng vào một pod; pod đó bị thay là kết nối đứt, số liệu sai.
Pod tạo tải gọi `http://gateway:8000` qua Service nên đi đúng đường của request thật.

## 2. Chuẩn bị (trước giờ thi ~20 phút)

Cách nhanh: `.\demo.ps1 -LoadTest` làm hết phần này (xem `HUONG-DAN-CHAY-DEMO.md` ở thư mục gốc).

Làm tay: Docker Desktop đang chạy, terminal mới (có `MINIKUBE_HOME`). Khởi động cluster và bật từng service:

```powershell
minikube start
$svcs = 'customer-service','inventory-service','media-service','ai-service','cart-service','ordering-service','review-service','gateway','catalog-service','notification-service'
foreach ($s in $svcs) { kubectl scale deploy/$s -n pc-shop --replicas=0 }
foreach ($s in $svcs) { kubectl scale deploy/$s -n pc-shop --replicas=1; kubectl rollout status deploy/$s -n pc-shop --timeout=420s }
```

Mở các terminal (để nguyên suốt buổi):

```powershell
kubectl port-forward -n monitoring svc/grafana 3001:3000      # T1: Grafana http://localhost:3001 (admin/admin), dashboard "PC Shop - Microservices Overview"
kubectl port-forward -n pc-shop svc/nexus-pc 3000:80          # T2: web cho người xem
kubectl port-forward -n pc-shop svc/gateway 8000:8000         # T3
kubectl port-forward -n pc-shop svc/keycloak 8180:8180        # T4
.\infra\k8s\scripts\load-test.ps1 -LogFile .\load-demo.log    # T5: tạo tải, để chạy suốt các kịch bản
```

Trên Grafana chọn khoảng thời gian "Last 15 minutes", tự làm mới 10s.

## 3. Kịch bản 1: cập nhật thành công (catalog-service)

1. Sửa một thay đổi **nhìn thấy được** trong `catalog-service`, ví dụ thêm một trường vào response `GET /api/v1/categories`.
2. Chạy (T6):
   ```powershell
   .\infra\k8s\scripts\deploy-update.ps1 -Service catalog-service -Tag v2 -Message "Thêm trường ..."
   ```
3. Quan sát:
   - Script: build → nạp image → `đang chờ: 1/1 pod mới...` → `XONG ... sau ~70s`.
   - `kubectl get pods -n pc-shop -w`: pod mới `0/1 Running` → `1/1`, sau đó pod cũ `Terminating`.
   - Grafana "Pods UP by version": `catalog-service feature-ddd-migration` 1 → 0, `catalog-service v2` 0 → 1 (có đoạn cả hai = 1).
   - Grafana "Request Rate by Pod": tải chuyển từ pod cũ sang pod mới. "HTTP 5xx Error Rate" giữ 0.
   - T5: mọi dòng `loi=0`.
4. Gọi lại API qua gateway để thấy thay đổi; `kubectl rollout history deploy/catalog-service -n pc-shop` có dòng `v2 - ...`.

## 4. Kịch bản 2: bản lỗi, tự quay lại

```powershell
.\infra\k8s\scripts\deploy-update.ps1 -Service catalog-service -Tag v3-loi -Faulty
```

`-Faulty` build một image thoát ngay khi khởi động (mô phỏng bản thiếu cấu hình bắt buộc). Mong đợi:

- Pod mới `CrashLoopBackOff`; pod cũ **vẫn 1/1** (maxUnavailable 0 nên chưa bị tắt).
- Script: `BẢN MỚI LỖI: ... khởi động lại 2 lần`, in log pod lỗi, `Tự quay lại bản trước`, thoát mã 1.
- Grafana: "Service Health" của catalog-service không chuyển DOWN; 5xx = 0. T5: `loi=0`.
- `kubectl rollout history`: có dòng `v3-loi - bản lỗi mô phỏng`, sau đó một revision mới trỏ lại bản v2.

## 5. Kịch bản 3: quay lại chủ động một phiên bản cũ

```powershell
kubectl rollout history deploy/catalog-service -n pc-shop
kubectl rollout undo deploy/catalog-service -n pc-shop --to-revision=<số revision>
kubectl rollout status deploy/catalog-service -n pc-shop
```

Dùng khi bản mới **chạy được** nhưng sai nghiệp vụ (probe không phát hiện được). Quan sát giống kịch bản 1.

## 6. Kịch bản 4: cập nhật cổng vào (gateway)

```powershell
.\infra\k8s\scripts\deploy-update.ps1 -Service gateway -Tag v2 -Message "Cập nhật gateway"
```

Mọi request đều đi qua gateway nên đây là trường hợp khó nhất. T5 vẫn phải `loi=0`.
Lưu ý: port-forward chạy tay ở T3 sẽ đứt khi pod gateway cũ bị tắt (`lost connection to pod`), chạy lại lệnh ở T3.
Port-forward do `.\demo.ps1` mở thì tự nối lại.
Đây là giới hạn của port-forward, không phải của hệ thống: pod tạo tải trong cluster không bị ảnh hưởng.

## 7. Kịch bản 5: cập nhật tự động bằng CI/CD

Luồng: `git push` lên `feature/ddd-migration` → GitHub Actions build + test → đẩy image `ghcr.io/.../<service>:sha-<7 ký tự>`
→ job `deploy-minikube` chạy trên **self-hosted runner** đặt ở máy demo → chỉ cập nhật service có file thay đổi
(sửa `common/`, `pom.xml` gốc, `infra/docker/` thì cập nhật toàn bộ backend), lần lượt từng cái bằng `deploy-update.ps1`
→ bản lỗi tự quay lại và job báo đỏ.

Cài đặt một lần:

1. GitHub repo → Settings → Actions → Runners → New self-hosted runner → Windows; làm theo hướng dẫn tải và `config.cmd`,
   thêm nhãn `minikube` khi được hỏi (hoặc `config.cmd ... --labels minikube`).
2. Chạy runner bằng `run.cmd` **trong phiên đăng nhập của bạn** (không cài dạng Windows service), để runner thấy Docker Desktop,
   `kubectl` và biến `MINIKUBE_HOME`.
3. Settings → Secrets and variables → Actions → Variables: tạo `DEPLOY_MINIKUBE` = `true`.
   Không có biến này thì job được bỏ qua, CD vẫn chạy như cũ.
4. Nếu repo công khai: chỉ bật runner trong lúc demo. Workflow CD chỉ chạy khi push/tag (không chạy cho pull request từ fork),
   nhưng runner tự host vẫn là máy thật của bạn.

Demo: sửa code catalog-service, commit, push; mở tab Actions để thấy các bước; Grafana và T5 quan sát như kịch bản 1.
CD chạy trên GitHub mất vài phút (build Maven + Docker), nên push sớm hoặc dùng kịch bản 1 làm phần chính.

## 8. Kết quả chạy thử (2026-12-23, node Minikube 2 CPU / 8 GB, 1 replica mỗi service)

| Kịch bản | Thời gian rollout | Request trong lúc chạy | Lỗi | Ghi chú |
|---|---|---|---|---|
| catalog-service → v2 | ~95s | 1114 | 0 | rollout bằng `kubectl set image` |
| catalog-service → v3 (script) | 70s | (cộng dồn) | 0 | |
| catalog-service → v4-loi, v5-loi (`-Faulty`) | phát hiện lỗi sau ~21s, quay lại ngay | (cộng dồn) | 0 | pod cũ không bị tắt |
| gateway → v2 (script) | 52s | (cộng dồn) | 0 | |
| **Tổng** | | **4958** | **0** | tải ~16 request/giây qua gateway → catalog |

Bằng chứng nên chụp cho báo cáo: output của `deploy-update.ps1`, đoạn log T5 quanh thời điểm cập nhật (file `-LogFile`),
`kubectl rollout history`, và 3 panel Grafana (Pods UP by version, 5xx, Request Rate by Pod) trong khoảng thời gian demo.

## 9. Sau khi demo

- `kubectl apply -k infra/k8s/overlays/minikube` đặt lại image về tag `feature-ddd-migration` (gây rolling update lại).
  Nếu apply mà pod template của nhiều service cùng đổi: `kubectl rollout pause` trước rồi `resume` từng service.
- Mỗi lần cập nhật thêm một image vào Docker Desktop và Minikube (ổ C). Dọn bản cũ không còn dùng:
  `minikube image rm ghcr.io/ongoing10/pc-shop/catalog-service:v3-loi` và `docker image rm ...` tương ứng.

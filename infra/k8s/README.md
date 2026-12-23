# Triển khai PC Shop trên Minikube (bản nhẹ)

> Cách nhanh: `.\demo.ps1` ở thư mục gốc làm toàn bộ các bước dưới đây (kể cả cài đặt lần đầu).
> Xem [HUONG-DAN-CHAY-DEMO.md](../../HUONG-DAN-CHAY-DEMO.md).

Cấu trúc manifest:
- `base/`: Namespace `pc-shop`, ConfigMap/Secret, hạ tầng (Postgres+pgvector, MongoDB, Redis, Kafka, Keycloak, Mailpit), 10 backend services, frontend `nexus-pc` và Ingress.
- `monitoring/`: Namespace `monitoring`, Prometheus + Grafana bản nhẹ (~256 MiB mỗi pod).
- `overlays/minikube/`: Gộp `base` + `monitoring`, đặt `imagePullPolicy: IfNotPresent` để dùng được cả image build local hoặc pull từ GHCR.

---

## 1. Khởi động Minikube

```bash
minikube start --cpus=4 --memory=6144 --disk-size=30g
minikube addons enable ingress
minikube addons enable metrics-server
```

## 2. Tạo Namespace & ConfigMap khởi tạo cho Postgres / Keycloak

```bash
kubectl apply -f infra/k8s/base/namespace.yaml

kubectl create configmap postgres-init \
  --from-file=infra/postgres/init \
  -n pc-shop --dry-run=client -o yaml | kubectl apply -f -

kubectl create configmap keycloak-realm \
  --from-file=infra/keycloak/realm-pcshop.json \
  -n pc-shop --dry-run=client -o yaml | kubectl apply -f -

kubectl apply -f infra/k8s/monitoring/namespace.yaml
kubectl create configmap grafana-dashboards \
  --from-file=infra/monitoring/grafana/dashboards \
  -n monitoring --dry-run=client -o yaml | kubectl apply -f -
```

## 3. (Tùy chọn) Nếu dùng image build local thay vì pull GHCR

Minikube dùng runtime containerd nên `minikube docker-env` không dùng được (trên Windows còn lỗi SSH_AGENT_START).
Build image bằng Docker Desktop rồi nạp vào Minikube:

```powershell
mvn clean package -DskipTests
docker build -f infra/docker/Dockerfile.quarkus --build-arg SERVICE_NAME=catalog-service --build-arg PORT=8082 `
  -t ghcr.io/ongoing10/pc-shop/catalog-service:feature-ddd-migration .     # Spring: Dockerfile.spring
docker build -t ghcr.io/ongoing10/pc-shop/nexus-pc:feature-ddd-migration nexus-pc
minikube image load ghcr.io/ongoing10/pc-shop/catalog-service:feature-ddd-migration
```

## 4. Triển khai toàn bộ lên Minikube

```bash
kubectl apply -k infra/k8s/overlays/minikube
```

Kiểm tra trạng thái Pod:

```bash
kubectl get pods -n pc-shop
kubectl get pods -n monitoring
```

*(Nếu máy thiếu RAM, có thể tạm tắt `ai-service`: `kubectl scale deployment/ai-service --replicas=0 -n pc-shop`.)*

Node 2 CPU: để 10 service khởi động cùng lúc thì JVM nào cũng thiếu CPU, quá startupProbe và bị khởi động lại liên tục.
Bật lần lượt từng service:

```powershell
$svcs = 'customer-service','inventory-service','media-service','ai-service','cart-service','ordering-service','review-service','gateway','catalog-service','notification-service'
foreach ($s in $svcs) { kubectl scale deploy/$s -n pc-shop --replicas=0 }
foreach ($s in $svcs) { kubectl scale deploy/$s -n pc-shop --replicas=1; kubectl rollout status deploy/$s -n pc-shop --timeout=420s }
```

## 5. Truy cập không cần domain (`port-forward`)

Mở các terminal (hoặc chạy nền) để ánh xạ cổng ra `localhost`:

```bash
kubectl port-forward -n pc-shop svc/nexus-pc 3000:80
kubectl port-forward -n pc-shop svc/gateway 8000:8000
kubectl port-forward -n pc-shop svc/keycloak 8180:8180
kubectl port-forward -n monitoring svc/prometheus 9090:9090
kubectl port-forward -n monitoring svc/grafana 3001:3000
```

- Frontend: `http://localhost:3000`
- API Gateway: `http://localhost:8000`
- Keycloak: `http://localhost:8180` (`admin` / `admin`)
- Prometheus: `http://localhost:9090`
- Grafana: `http://localhost:3001` (`admin` / `admin`)

## 6. Cập nhật không gián đoạn và giám sát

Cập nhật một service (build, nạp image, rolling update, bản lỗi thì tự quay lại):

```powershell
.\infra\k8s\scripts\deploy-update.ps1 -Service catalog-service -Tag v2 -Message "mô tả thay đổi"
.\infra\k8s\scripts\load-test.ps1      # terminal khác: tạo tải trong cluster, in OK/lỗi từng giây
```

Kịch bản demo đầy đủ, cách bật cập nhật tự động qua CI/CD (self-hosted runner) và kết quả đo: `docs/kich-ban-cap-nhat.md`.

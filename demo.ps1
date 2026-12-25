<#
.SYNOPSIS
  Bật / tắt toàn bộ PC Shop trên Minikube bằng một lệnh (hướng dẫn: HUONG-DAN-CHAY-DEMO.md).

.DESCRIPTION
  .\demo.ps1            Bật: Docker Desktop -> Minikube -> (lần đầu: cài đặt) -> bật lần lượt từng service
                        -> port-forward chạy nền (tự nối lại khi đứt) -> mở trình duyệt.
                        Chạy lại bao nhiêu lần cũng được: bước nào đã xong thì bỏ qua.
  .\demo.ps1 -LoadTest  Như trên, mở thêm cửa sổ tạo tải (load-test.ps1, ghi load-demo.log).
  .\demo.ps1 -Status    Xem trạng thái.
  .\demo.ps1 -Stop      Tắt port-forward, pod tạo tải và Minikube (dữ liệu được giữ).

  Lần đầu (chưa có namespace pc-shop): tạo cluster, ConfigMap, build + nạp image còn thiếu, apply manifest,
  nạp dữ liệu mẫu từ pcshop_postgres_dump.sql / pcshop_mongo_dump.archive nếu có (bỏ qua bằng -NoRestore).

.EXAMPLE
  .\demo.ps1 -LoadTest
#>
param(
    [switch]$Stop,
    [switch]$Status,
    [switch]$LoadTest,
    [switch]$NoBrowser,
    [switch]$NoRestore,
    # Thư mục dữ liệu Minikube; mặc định lấy MINIKUBE_HOME, chưa đặt mà có F:\minikube thì dùng thư mục đó
    [string]$MinikubeHome = $env:MINIKUBE_HOME,
    # Chỉ dùng khi tạo cluster lần đầu
    [int]$Cpus = 2,
    [int]$MemoryMb = 8000,
    [string]$DiskSize = '20g'
)

# Lý do không dùng 'Stop': xem infra/k8s/scripts/deploy-update.ps1
$ErrorActionPreference = 'Continue'
$repoRoot = $PSScriptRoot
. (Join-Path $repoRoot 'infra\k8s\scripts\common.ps1')

$ns = 'pc-shop'
$registry = 'ghcr.io/ongoing10/pc-shop'
$baseTag = 'feature-ddd-migration'
# Thứ tự bật: service không phụ thuộc ai trước, gateway và các service được gọi nhiều sau.
# ai-service bật sau cùng: chỉ sẵn sàng khi Ollama chạy và có đủ model, thiếu thì các service khác vẫn phải lên.
$services = 'customer-service', 'inventory-service', 'media-service', 'cart-service', 'ordering-service',
            'review-service', 'gateway', 'catalog-service', 'notification-service', 'ai-service'
$infra = 'postgres', 'mongo', 'redis', 'kafka', 'keycloak', 'mailpit'
$forwards = @(
    @{ Ns = 'pc-shop'; Svc = 'nexus-pc'; Ports = '3000:80' }
    @{ Ns = 'pc-shop'; Svc = 'gateway'; Ports = '8000:8000' }
    @{ Ns = 'pc-shop'; Svc = 'keycloak'; Ports = '8180:8180' }
    @{ Ns = 'monitoring'; Svc = 'grafana'; Ports = '3001:3000' }
    @{ Ns = 'monitoring'; Svc = 'prometheus'; Ports = '9090:9090' }
)
$pidFile = Join-Path $env:TEMP 'pcshop-demo-port-forward.pids'

if (-not $MinikubeHome -and (Test-Path 'F:\minikube')) { $MinikubeHome = 'F:\minikube' }
if ($MinikubeHome) { $env:MINIKUBE_HOME = $MinikubeHome }

function Ok($text) { Write-Host "  OK  $text" -ForegroundColor Green }
function Fail($text) { Write-Host $text -ForegroundColor Red; exit 1 }

function Get-Json([string[]]$kubectlArgs) {
    $raw = (& kubectl @kubectlArgs -o json 2>$null) -join "`n"
    if ($LASTEXITCODE -ne 0 -or -not $raw) { return $null }
    return $raw | ConvertFrom-Json
}

function Test-DeploymentReady([object]$d) {
    $want = [int]$d.spec.replicas
    return $want -gt 0 -and [int]$d.status.readyReplicas -ge $want -and [int]$d.status.updatedReplicas -ge $want
}

function Test-MinikubeRunning {
    $host_ = (minikube status --format '{{.Host}}' 2>$null) -join ''
    $api = (minikube status --format '{{.APIServer}}' 2>$null) -join ''
    return $host_ -eq 'Running' -and $api -eq 'Running'
}

function Stop-PortForwards {
    if (-not (Test-Path $pidFile)) { return }
    foreach ($p in Get-Content $pidFile) {
        if ($p) { taskkill /T /F /PID $p *> $null }
    }
    Remove-Item $pidFile -Force -ErrorAction SilentlyContinue
}

function Show-Status {
    Step 'Trạng thái'
    $mk = if (Test-MinikubeRunning) { 'đang chạy' } else { 'đã dừng / chưa tạo' }
    Write-Host "  Minikube ($env:MINIKUBE_HOME): $mk"
    if ($mk -ne 'đang chạy') { return }
    kubectl get deploy -n $ns -o wide
    kubectl get deploy -n monitoring
    $pf = if (Test-Path $pidFile) { 'đang chạy nền' } else { 'không chạy' }
    Write-Host "  port-forward: $pf"
}

Set-Location $repoRoot

# ================= -Status / -Stop =================
if ($Status) { Show-Status; exit 0 }

if ($Stop) {
    Step 'Tắt port-forward'
    Stop-PortForwards
    if (Test-MinikubeRunning) {
        kubectl delete pod pcshop-load -n $ns --ignore-not-found --wait=false *> $null
        Step 'Tắt Minikube (dữ liệu được giữ, lần sau chạy .\demo.ps1)'
        minikube stop
    }
    Ok 'Đã tắt'
    exit 0
}

# ================= 1. Docker Desktop =================
Step '1/6 Kiểm tra Docker Desktop'
docker info *> $null
if ($LASTEXITCODE -ne 0) {
    $exe = 'C:\Program Files\Docker\Docker\Docker Desktop.exe'
    if (-not (Test-Path $exe)) { Fail 'Docker chưa chạy và không tìm thấy Docker Desktop. Mở Docker Desktop rồi chạy lại.' }
    Write-Host '  đang mở Docker Desktop...'
    Start-Process $exe
    $deadline = (Get-Date).AddMinutes(4)
    do { Start-Sleep 5; docker info *> $null } while ($LASTEXITCODE -ne 0 -and (Get-Date) -lt $deadline)
    if ($LASTEXITCODE -ne 0) { Fail 'Docker Desktop chưa sẵn sàng sau 4 phút. Kiểm tra ổ C còn trống không, rồi chạy lại.' }
}
Ok 'Docker đang chạy'

# docker compose và Minikube cùng giữ cổng/CPU: dừng compose nếu đang chạy (không xóa dữ liệu)
if ((docker compose ps -q 2>$null) -join '') {
    Write-Host '  dừng docker compose (giữ dữ liệu)'
    docker compose stop *> $null
}

$freeC = [math]::Round((Get-PSDrive C).Free / 1GB, 1)
if ($freeC -lt 5) { Write-Host "  CẢNH BÁO: ổ C chỉ còn $freeC GB, Docker có thể treo." -ForegroundColor Yellow }

# ================= 2. Minikube =================
Step '2/6 Khởi động Minikube'
if (Test-MinikubeRunning) {
    Ok 'Minikube đã chạy sẵn'
} else {
    $exists = (minikube profile list -o json 2>$null) -join '' | Select-String '"Name":"minikube"' -Quiet
    if ($exists) {
        Invoke-Checked 'minikube start' { minikube start }
    } else {
        Write-Host "  tạo cluster mới: $Cpus CPU, $MemoryMb MB, đĩa $DiskSize"
        Invoke-Checked 'minikube start' {
            minikube start --driver=docker --container-runtime=containerd --cpus=$Cpus --memory=$MemoryMb --disk-size=$DiskSize
        }
        minikube addons enable metrics-server *> $null
        minikube addons enable ingress *> $null
    }
}
# Container minikube được Start bằng tay (Docker Desktop) thì cổng API server đổi mà kubeconfig vẫn trỏ cổng cũ
minikube update-context *> $null
kubectl config use-context minikube *> $null
$deadline = (Get-Date).AddMinutes(2)
do { kubectl get nodes *> $null; if ($LASTEXITCODE -ne 0) { Start-Sleep 3 } } while ($LASTEXITCODE -ne 0 -and (Get-Date) -lt $deadline)
if ($LASTEXITCODE -ne 0) { Fail 'kubectl không kết nối được cluster. Chạy: minikube status' }
Ok 'kubectl đã kết nối'

# ================= 3. Cài đặt lần đầu =================
Step '3/6 Kiểm tra cài đặt'
kubectl get namespace $ns *> $null
$firstInstall = $LASTEXITCODE -ne 0

# ConfigMap tạo từ file trong repo (apply lại mỗi lần: không đổi gì nếu file không đổi)
kubectl apply -f infra/k8s/base/namespace.yaml *> $null
kubectl apply -f infra/k8s/monitoring/namespace.yaml *> $null
kubectl apply -f infra/k8s/base/configmap.yaml *> $null
kubectl create configmap postgres-init --from-file=infra/postgres/init -n $ns --dry-run=client -o yaml | kubectl apply -f - *> $null
kubectl create configmap keycloak-realm --from-file=infra/keycloak/realm-pcshop.json -n $ns --dry-run=client -o yaml | kubectl apply -f - *> $null
kubectl create configmap grafana-dashboards --from-file=infra/monitoring/grafana/dashboards -n monitoring --dry-run=client -o yaml | kubectl apply -f - *> $null

# Image của dự án phải có sẵn trong Minikube (không kéo từ GHCR)
$loaded = (minikube image ls 2>$null) -join "`n"
$missing = @(($services + 'nexus-pc') | Where-Object { $loaded -notmatch [regex]::Escape("$registry/${_}:$baseTag") })
if ($missing.Count -gt 0) {
    Write-Host "  thiếu image trong Minikube: $($missing -join ', ')"
    $toBuild = @($missing | Where-Object { docker image inspect "$registry/${_}:$baseTag" *> $null; $LASTEXITCODE -ne 0 })
    if (@($toBuild | Where-Object { $_ -ne 'nexus-pc' }).Count -gt 0) {
        Step '  Maven package toàn bộ backend (vài phút)'
        Use-Jdk21
        $mvn = Find-Maven
        Invoke-Checked 'Maven' { & $mvn -q -B clean package -DskipTests }
    }
    foreach ($s in $toBuild) {
        $img = "$registry/${s}:$baseTag"
        if ($s -eq 'nexus-pc') {
            Step "  docker build nexus-pc -> $img"
            Invoke-Checked 'docker build' { docker build -q -t $img nexus-pc }
        } else {
            Build-ServiceImage $s $img $repoRoot
        }
    }
    foreach ($s in $missing) {
        Step "  nạp image $s vào Minikube"
        Invoke-Checked 'minikube image load' { minikube image load "$registry/${s}:$baseTag" }
    }
}
Ok 'đủ image'

if ($firstInstall) {
    Step '  Cài đặt lần đầu: apply manifest'
    Invoke-Checked 'kubectl apply' { kubectl apply -k infra/k8s/overlays/minikube }
    # Chưa cho service chạy: nạp dữ liệu trước, rồi bật lần lượt ở bước 4
    foreach ($s in $services + 'keycloak') { kubectl scale deploy/$s -n $ns --replicas=0 *> $null }

    $pgDump = Join-Path $repoRoot 'pcshop_postgres_dump.sql'
    $mongoDump = Join-Path $repoRoot 'pcshop_mongo_dump.archive'
    if (-not $NoRestore -and (Test-Path $pgDump)) {
        Step '  Nạp dữ liệu mẫu Postgres'
        kubectl rollout status deploy/postgres -n $ns --timeout=300s *> $null
        # Chờ script init (tạo schema keycloak) chạy xong và Postgres khởi động lại hẳn
        $deadline = (Get-Date).AddMinutes(3)
        do {
            Start-Sleep 5
            $r = (kubectl exec -n $ns deploy/postgres -- psql -U pcshop -d pcshop -Atc "select count(*) from pg_namespace where nspname='keycloak'" 2>$null) -join ''
        } while ($r -ne '1' -and (Get-Date) -lt $deadline)
        Start-Sleep 5
        # Dump có cả schema keycloak/extensions mà init vừa tạo
        kubectl exec -n $ns deploy/postgres -- psql -U pcshop -d pcshop -q -c 'DROP SCHEMA IF EXISTS keycloak CASCADE; DROP SCHEMA IF EXISTS extensions CASCADE;' *> $null
        # Qua cmd để chuyển nguyên byte của file (PowerShell 5.1 đổi encoding khi pipe vào lệnh native)
        cmd /c "kubectl exec -i -n $ns deploy/postgres -- psql -U pcshop -d pcshop -q -v ON_ERROR_STOP=1 < `"$pgDump`" > nul 2>&1"
        if ($LASTEXITCODE -ne 0) { Write-Host '  nạp Postgres lỗi, các service sẽ tự tạo dữ liệu bằng migration' -ForegroundColor Yellow } else { Ok 'Postgres' }
    }
    if (-not $NoRestore -and (Test-Path $mongoDump)) {
        Step '  Nạp dữ liệu mẫu MongoDB'
        kubectl rollout status deploy/mongo -n $ns --timeout=300s *> $null
        cmd /c "kubectl exec -i -n $ns deploy/mongo -- mongorestore --archive --drop < `"$mongoDump`" > nul 2>&1"
        if ($LASTEXITCODE -ne 0) { Write-Host '  nạp MongoDB lỗi' -ForegroundColor Yellow } else { Ok 'MongoDB' }
    }
    kubectl scale deploy/keycloak -n $ns --replicas=1 *> $null
}

# Chat AI qua Gemini: chép GEMINI_API_KEY từ ai-service/.env (không commit) vào pcshop-secret (secret.yaml để trống)
$envFile = Join-Path $repoRoot 'ai-service/.env'
$geminiKey = if (Test-Path $envFile) {
    (Get-Content $envFile | Where-Object { $_ -match '^\s*GEMINI_API_KEY\s*=' } | Select-Object -First 1) -replace '^\s*GEMINI_API_KEY\s*=\s*', '' -replace '^["'']|["'']\s*$', ''
}
if ($geminiKey) {
    $geminiKey = $geminiKey.Trim()
    $current = (kubectl get secret pcshop-secret -n $ns -o jsonpath='{.data.GEMINI_API_KEY}' 2>$null) -join ''
    $wanted = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($geminiKey))
    if ($current -ne $wanted) {
        # Qua file để key không nằm trên dòng lệnh, và tránh PowerShell 5.1 làm hỏng dấu nháy khi truyền JSON cho lệnh native
        $patch = Join-Path $env:TEMP 'pcshop-gemini-patch.json'
        [IO.File]::WriteAllText($patch, (@{ data = @{ GEMINI_API_KEY = $wanted } } | ConvertTo-Json -Compress))
        kubectl patch secret pcshop-secret -n $ns --type merge --patch-file $patch *> $null
        Remove-Item $patch -Force
        # Pod đang chạy chỉ đọc biến môi trường lúc khởi động
        if ((kubectl get deploy ai-service -n $ns -o jsonpath='{.status.readyReplicas}' 2>$null) -eq '1') {
            kubectl rollout restart deploy/ai-service -n $ns *> $null
        }
        Ok 'đã chép GEMINI_API_KEY từ ai-service/.env vào pcshop-secret'
    }
} else {
    Write-Host '  Chưa có GEMINI_API_KEY trong ai-service/.env: chat AI sẽ báo lỗi (các chức năng khác vẫn chạy)' -ForegroundColor Yellow
}

# ================= 4. Bật service =================
Step '4/6 Bật hạ tầng và từng service'
# Node 2 CPU: 10 JVM khởi động cùng lúc thì service nào cũng quá startupProbe và khởi động lại mãi, kéo cả
# Postgres/Keycloak không qua được readinessProbe. Tắt các service chưa sẵn sàng TRƯỚC khi chờ hạ tầng,
# rồi bật từng cái một.
$deploys = @{}
foreach ($d in (Get-Json @('get', 'deploy', '-n', $ns)).items) { $deploys[$d.metadata.name] = $d }
$notReady = @($services | Where-Object { -not $deploys[$_] -or -not (Test-DeploymentReady $deploys[$_]) })
foreach ($s in $notReady) { kubectl scale deploy/$s -n $ns --replicas=0 *> $null }

foreach ($d in $infra) {
    kubectl rollout status deploy/$d -n $ns --timeout=420s *> $null
    if ($LASTEXITCODE -ne 0) { Fail "$d chưa sẵn sàng: kubectl describe deploy/$d -n $ns" }
}
Ok 'hạ tầng (Postgres, Mongo, Redis, Kafka, Keycloak, Mailpit)'

if ($notReady.Count -eq 0) {
    Ok 'tất cả service đã sẵn sàng'
} else {
    Write-Host "  cần bật: $($notReady -join ', ') (mỗi service 1-2 phút)"
    $i = 0
    foreach ($s in $notReady) {
        $i++
        $t = Get-Date
        kubectl scale deploy/$s -n $ns --replicas=1 *> $null
        kubectl rollout status deploy/$s -n $ns --timeout=420s *> $null
        if ($LASTEXITCODE -ne 0) {
            if ($s -eq 'ai-service') {
                # Không chặn phần còn lại vì chỉ mất chat AI
                Write-Host "  ai-service chưa sẵn sàng sau 7 phút, xem: kubectl logs deploy/ai-service -n $ns --tail=20" -ForegroundColor Yellow
                continue
            }
            Fail "$s không lên được sau 7 phút: kubectl logs deploy/$s -n $ns --tail=50"
        }
        Ok ("[$i/$($notReady.Count)] $s ({0:N0}s)" -f ((Get-Date) - $t).TotalSeconds)
    }
}
foreach ($d in 'nexus-pc') { kubectl rollout status deploy/$d -n $ns --timeout=120s *> $null }
foreach ($d in 'prometheus', 'grafana') { kubectl rollout status deploy/$d -n monitoring --timeout=300s *> $null }
Ok 'frontend và giám sát'

# ================= 5. Port-forward =================
Step '5/6 Mở port-forward (chạy nền, tự nối lại khi pod bị thay trong lúc cập nhật)'
Stop-PortForwards
$pids = @()
foreach ($f in $forwards) {
    $loop = "while (`$true) { kubectl port-forward -n $($f.Ns) svc/$($f.Svc) $($f.Ports) *> `$null; Start-Sleep 1 }"
    $p = Start-Process powershell -WindowStyle Hidden -PassThru -ArgumentList '-NoProfile', '-Command', $loop
    $pids += $p.Id
}
$pids | Set-Content $pidFile

$deadline = (Get-Date).AddSeconds(60)
$apiOk = $false
while (-not $apiOk -and (Get-Date) -lt $deadline) {
    Start-Sleep 2
    try {
        $r = Invoke-WebRequest 'http://localhost:8000/api/v1/categories' -UseBasicParsing -TimeoutSec 5
        $apiOk = $r.StatusCode -eq 200
    } catch { }
}
if ($apiOk) { Ok 'GET http://localhost:8000/api/v1/categories trả 200' }
else { Write-Host '  API qua gateway chưa trả 200, thử lại sau ít phút' -ForegroundColor Yellow }

# Trợ lý AI: chat qua Gemini; RAG cần Ollama (bge-m3) chạy trên Windows (ngoài cụm), thiếu thì chỉ cảnh báo
$aiModels = @('bge-m3')
$have = @()
try { $have = @((Invoke-RestMethod 'http://localhost:11434/api/tags' -TimeoutSec 5).models.name) } catch { }
$missingModels = @($aiModels | Where-Object { $m = $_; -not ($have | Where-Object { $_ -eq $m -or $_ -eq "${m}:latest" }) })
if (-not $have) {
    Write-Host '  Ollama chưa chạy: chat AI không tra được kho tri thức. Mở Ollama (biến OLLAMA_HOST=0.0.0.0) rồi chạy lại .\demo.ps1' -ForegroundColor Yellow
} elseif ($missingModels) {
    Write-Host "  Ollama thiếu model: $($missingModels -join ', '). Tải bằng ollama pull" -ForegroundColor Yellow
} else {
    Ok 'Ollama có bge-m3 (embedding cho RAG)'
    # Tri thức nhúng bằng model khác (vd dump cũ dùng Gemini) thì vector không so được với câu hỏi: nhúng lại bằng bge-m3
    $stale = (kubectl exec -n $ns deploy/postgres -- psql -U pcshop -d pcshop -Atc "select count(*) from ai.knowledge_documents where status = 3 and embedding_model <> 'bge-m3'" 2>$null) -join ''
    if ($stale -match '^\d+$' -and [int]$stale -gt 0 -and $apiOk) {
        Write-Host "  $stale tài liệu tri thức nhúng bằng model khác, đang nhúng lại sản phẩm bằng bge-m3..."
        try {
            $tok = Invoke-RestMethod 'http://localhost:8180/realms/pcshop/protocol/openid-connect/token' -Method Post -TimeoutSec 30 `
                -Body @{ grant_type = 'password'; client_id = 'pcshop-web'; username = 'admin1'; password = '123456' }
            $sync = Invoke-RestMethod 'http://localhost:8000/api/v1/admin/knowledge/sync-products' -Method Post -TimeoutSec 900 `
                -Headers @{ Authorization = "Bearer $($tok.access_token)" }
            Ok "nhúng lại $($sync.data.indexed)/$($sync.data.total) sản phẩm"
        } catch {
            Write-Host "  nhúng lại chưa được ($($_.Exception.Message)); gọi tay POST /api/v1/admin/knowledge/sync-products bằng admin1" -ForegroundColor Yellow
        }
    }
}

# ================= 6. Xong =================
Step '6/6 Sẵn sàng'
if ($LoadTest) {
    Start-Process powershell -WorkingDirectory $repoRoot -ArgumentList '-NoExit', '-ExecutionPolicy', 'Bypass', '-File',
        (Join-Path $repoRoot 'infra\k8s\scripts\load-test.ps1'), '-LogFile', (Join-Path $repoRoot 'load-demo.log')
    Ok 'đã mở cửa sổ tạo tải (ghi load-demo.log)'
}
if (-not $NoBrowser) {
    Start-Process 'http://localhost:3000'
    Start-Process 'http://localhost:3001/d/pcshop-overview'
}

Write-Host ''
Write-Host '  Web          http://localhost:3000        customer1 / 123456 (admin1 / 123456)'
Write-Host '  API Gateway  http://localhost:8000'
Write-Host '  Keycloak     http://localhost:8180        admin / admin'
Write-Host '  Grafana      http://localhost:3001        admin / admin  (PC Shop - Microservices Overview)'
Write-Host '  Prometheus   http://localhost:9090'
Write-Host ''
Write-Host '  Demo cập nhật:  .\infra\k8s\scripts\deploy-update.ps1 -Service catalog-service -Tag v10 -Message "..."'
Write-Host '  Tắt:            .\demo.ps1 -Stop'

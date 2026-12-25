<#
.SYNOPSIS
  Cập nhật MỘT service trên Minikube bằng rolling update; bản mới không lên được thì tự quay lại bản trước.

.DESCRIPTION
  1. Build: Maven (-pl <service> -am) rồi docker build với infra/docker/Dockerfile.<spring|quarkus>
     (nexus-pc: docker build thư mục nexus-pc). Bỏ qua bước này khi truyền -Image (image đã có sẵn, vd do CD đẩy lên GHCR).
  2. Nạp image vào Minikube (runtime containerd, không dùng được `minikube docker-env` trên Windows).
  3. kubectl set image -> Deployment tạo ReplicaSet mới; RollingUpdate maxSurge 1 / maxUnavailable 0 nên pod cũ
     chỉ bị tắt sau khi pod mới qua readinessProbe.
  4. Theo dõi rollout. Pod mới crash (restart >= 2), không kéo được image, hoặc quá -TimeoutSec
     -> kubectl rollout undo, chờ bản cũ ổn định, thoát mã 1.

  Cần: Docker Desktop đang chạy, Minikube đang chạy, biến MINIKUBE_HOME đúng (mở terminal mới sau khi đặt).

.EXAMPLE
  .\infra\k8s\scripts\deploy-update.ps1 -Service catalog-service -Tag v2 -Message "Thêm trường bảo hành"
.EXAMPLE
  .\infra\k8s\scripts\deploy-update.ps1 -Service catalog-service -Tag v3-loi -Faulty
  # Mô phỏng bản lỗi: image thoát ngay khi khởi động -> rollout dừng, pod cũ vẫn phục vụ, script tự quay lại.
.EXAMPLE
  .\infra\k8s\scripts\deploy-update.ps1 -Service gateway -Image ghcr.io/ongoing10/pc-shop/gateway:sha-1a2b3c4
#>
param(
    [Parameter(Mandatory = $true)]
    [ValidateSet('gateway', 'cart-service', 'ordering-service', 'review-service',
                 'customer-service', 'catalog-service', 'inventory-service', 'media-service',
                 'notification-service', 'ai-service', 'nexus-pc')]
    [string]$Service,

    # Tag của image mới; mặc định theo thời gian để mỗi lần cập nhật là một phiên bản khác nhau
    [string]$Tag = ('v' + (Get-Date -Format 'yyyyMMdd-HHmm')),

    # Dùng image có sẵn thay vì build (Docker chưa có thì docker pull)
    [string]$Image,

    # Ghi vào lịch sử rollout (kubectl rollout history)
    [string]$Message,

    # Bỏ bước Maven, dùng target/ đã build sẵn
    [switch]$SkipMaven,

    # Mô phỏng bản lỗi (không build mã nguồn)
    [switch]$Faulty,

    [int]$TimeoutSec = 420,
    [string]$Namespace = 'pc-shop',
    [string]$Registry = 'ghcr.io/ongoing10/pc-shop'
)

# Không dùng 'Stop': PowerShell 5.1 biến mọi dòng stderr của lệnh native (kubectl, docker) thành lỗi dừng script,
# kể cả khi đã chuyển hướng. Lỗi được kiểm tra bằng $LASTEXITCODE (Invoke-Checked).
$ErrorActionPreference = 'Continue'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..\..')).Path
. (Join-Path $PSScriptRoot 'common.ps1')

# Lỗi rõ ràng của pod thuộc bản mới (để quay lại ngay, không phải chờ hết TimeoutSec)
function Get-NewPodProblem([string]$image) {
    $pods = (kubectl get pods -n $Namespace -l "app=$Service" -o json | ConvertFrom-Json).items
    foreach ($pod in $pods) {
        if ($pod.spec.containers[0].image -ne $image) { continue }
        foreach ($cs in @($pod.status.containerStatuses)) {
            if (-not $cs) { continue }
            $reason = $cs.state.waiting.reason
            if ($reason -in @('ErrImagePull', 'ImagePullBackOff', 'InvalidImageName', 'CreateContainerConfigError')) {
                return @{ Pod = $pod.metadata.name; Text = "$($pod.metadata.name): $reason"; Crashed = $false }
            }
            if ($cs.restartCount -ge 2) {
                return @{ Pod = $pod.metadata.name; Text = "$($pod.metadata.name): khởi động lại $($cs.restartCount) lần ($reason)"; Crashed = $true }
            }
        }
    }
    return $null
}

$started = Get-Date
$deployment = "deploy/$Service"
$oldImage = kubectl get $deployment -n $Namespace -o 'jsonpath={.spec.template.spec.containers[0].image}'
if ($LASTEXITCODE -ne 0) { throw "Không đọc được $deployment trong namespace $Namespace (Minikube đã chạy chưa?)" }

# ---- 1. Build image ----
if ($Image) {
    $newImage = $Image
    # Lịch sử rollout ghi đúng tag của image (vd sha-749665b), không phải tag mặc định theo giờ
    $Tag = ($Image -split ':')[-1]
    docker image inspect $newImage *> $null
    if ($LASTEXITCODE -ne 0) {
        Step "Kéo image $newImage"
        Invoke-Checked 'docker pull' { docker pull $newImage }
    }
} elseif ($Faulty) {
    $newImage = "$Registry/${Service}:$Tag"
    Step "Build image LỖI mô phỏng $newImage"
    $dockerfile = "FROM eclipse-temurin:21-jre-alpine`nENTRYPOINT [`"sh`", `"-c`", `"echo 'Ban loi mo phong: thieu cau hinh bat buoc, thoat' >&2; exit 1`"]`n"
    Invoke-Checked 'docker build' { $dockerfile | docker build -q -t $newImage - }
} else {
    $newImage = "$Registry/${Service}:$Tag"
    Push-Location $repoRoot
    try {
        if ($Service -eq 'nexus-pc') {
            Step "docker build nexus-pc -> $newImage"
            Invoke-Checked 'docker build' { docker build -q -t $newImage nexus-pc }
        } else {
            if (-not $SkipMaven) {
                Step "Maven package $Service"
                Use-Jdk21
                $mvn = Find-Maven
                Invoke-Checked 'Maven' { & $mvn -q -B -pl $Service -am clean package -DskipTests }
            }
            Build-ServiceImage $Service $newImage $repoRoot
        }
    } finally { Pop-Location }
}

if ($newImage -eq $oldImage) { throw "Deployment đang chạy đúng image $newImage; đặt -Tag khác để tạo phiên bản mới." }

# ---- 2. Nạp vào Minikube ----
Step "Nạp image vào Minikube"
Invoke-Checked 'minikube image load' { minikube image load $newImage }

# ---- 3. Rolling update ----
$cause = if ($Message) { "$Tag - $Message" } elseif ($Faulty) { "$Tag - bản lỗi mô phỏng" } else { $Tag }
Step "Cập nhật $Service : $oldImage -> $newImage"
Invoke-Checked 'kubectl set image' { kubectl set image $deployment -n $Namespace "$Service=$newImage" | Out-Null }
# Gắn SAU set image: controller chép change-cause vào ReplicaSet mới nhất; gắn trước thì nó ghi đè lên ReplicaSet cũ
Invoke-Checked 'kubectl annotate' { kubectl annotate $deployment -n $Namespace "kubernetes.io/change-cause=$cause" --overwrite | Out-Null }

# ---- 4. Theo dõi, lỗi thì quay lại ----
$deadline = (Get-Date).AddSeconds($TimeoutSec)
$problem = $null
$succeeded = $false
while ((Get-Date) -lt $deadline) {
    kubectl rollout status $deployment -n $Namespace --timeout=10s *> $null
    if ($LASTEXITCODE -eq 0) { $succeeded = $true; break }
    $problem = Get-NewPodProblem $newImage
    if ($problem) { break }
    $ready = kubectl get $deployment -n $Namespace -o 'jsonpath={.status.updatedReplicas}/{.spec.replicas} pod mới, {.status.readyReplicas} pod sẵn sàng'
    Write-Host "  đang chờ: $ready"
}

if ($succeeded) {
    Step ("XONG: $Service chạy $newImage sau {0:N0}s" -f ((Get-Date) - $started).TotalSeconds)
    kubectl rollout history $deployment -n $Namespace | Select-Object -Last 4
    exit 0
}

if (-not $problem) { $problem = @{ Text = "quá $TimeoutSec giây mà bản mới chưa sẵn sàng" } }
Write-Host ("[{0:HH:mm:ss}] BẢN MỚI LỖI: {1}" -f (Get-Date), $problem.Text) -ForegroundColor Red
if ($problem.Crashed) {
    Write-Host '  log pod mới (lần chạy trước):'
    kubectl logs -n $Namespace $problem.Pod --previous --tail=5 2>$null | ForEach-Object { "    $_" }
}

Step "Tự quay lại bản trước ($oldImage)"
kubectl rollout undo $deployment -n $Namespace | Out-Null
kubectl rollout status $deployment -n $Namespace --timeout="$($TimeoutSec)s"
if ($LASTEXITCODE -ne 0) {
    Write-Host 'Quay lại CHƯA xong, kiểm tra: kubectl get pods -n pc-shop' -ForegroundColor Red
    exit 2
}
Step "Đã quay lại $oldImage; service không bị gián đoạn vì pod cũ chưa từng bị tắt"
kubectl rollout history $deployment -n $Namespace | Select-Object -Last 4
exit 1

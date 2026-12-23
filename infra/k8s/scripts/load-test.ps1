<#
.SYNOPSIS
  Tạo tải liên tục vào gateway (từ trong cluster) và in kết quả từng giây; Ctrl+C để dừng và xóa pod.

.DESCRIPTION
  Chạy ở một terminal riêng trong suốt lúc cập nhật bằng deploy-update.ps1.
  Dòng nào có "LOI" là request bị lỗi; cập nhật không gián đoạn thì "tong ... loi=0" giữ nguyên tới cuối.
  -LogFile ghi lại toàn bộ để đưa vào báo cáo.

.EXAMPLE
  .\infra\k8s\scripts\load-test.ps1 -LogFile .\load-catalog-v2.log
#>
param(
    [string]$LogFile,
    [string]$Namespace = 'pc-shop'
)

$manifest = Join-Path $PSScriptRoot '..\demo\load-generator.yaml'
kubectl delete pod pcshop-load -n $Namespace --ignore-not-found --wait=true | Out-Null
kubectl apply -f $manifest | Out-Null
kubectl wait pod/pcshop-load -n $Namespace --for=condition=Ready --timeout=120s | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Pod tạo tải không chạy được: kubectl describe pod pcshop-load -n pc-shop' }

Write-Host 'Đang tạo tải vào http://gateway:8000 (Ctrl+C để dừng)' -ForegroundColor Cyan
try {
    if ($LogFile) {
        kubectl logs -f pcshop-load -n $Namespace | Tee-Object -FilePath $LogFile
    } else {
        kubectl logs -f pcshop-load -n $Namespace
    }
} finally {
    # Chạy cả khi bấm Ctrl+C
    kubectl delete pod pcshop-load -n $Namespace --ignore-not-found --wait=false | Out-Null
    Write-Host 'Đã xóa pod tạo tải.' -ForegroundColor Cyan
}

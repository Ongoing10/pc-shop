<#
.SYNOPSIS
  Job deploy-minikube của CD: cập nhật lần lượt các service có file thay đổi giữa hai commit, bằng image GHCR sha-<7 ký tự>.

.DESCRIPTION
  Tách khỏi .github/workflows/cd.yml vì runner ghi script inline ra file UTF-8 không BOM, PowerShell 5.1 đọc sai
  tiếng Việt và báo lỗi cú pháp. File này có BOM nên đọc đúng.

  Sửa common/, pom.xml gốc hoặc infra/docker/ -> cập nhật toàn bộ backend.
  Không có commit trước (chạy tay, nhánh mới) -> cập nhật tất cả.
  Có service lỗi (deploy-update.ps1 đã tự quay lại) -> thoát mã 1 để job báo đỏ.
#>
param(
    [string]$Before,
    [Parameter(Mandatory = $true)][string]$Sha,
    [Parameter(Mandatory = $true)][string]$Repo
)

$ErrorActionPreference = 'Continue'
$backend = 'gateway', 'cart-service', 'ordering-service', 'review-service', 'customer-service',
           'catalog-service', 'inventory-service', 'media-service', 'notification-service', 'ai-service'

if (-not $Before -or $Before -match '^0+$') {
    $targets = $backend + 'nexus-pc'
} else {
    $changed = git diff --name-only $Before $Sha
    $targets = @()
    if ($changed | Where-Object { $_ -match '^(common/|pom\.xml$|infra/docker/)' }) { $targets += $backend }
    foreach ($s in $backend + 'nexus-pc') {
        if (($changed | Where-Object { $_ -like "$s/*" }) -and ($targets -notcontains $s)) { $targets += $s }
    }
}
if (-not $targets) { Write-Host 'Không có service nào thay đổi.'; exit 0 }
Write-Host "Cập nhật: $($targets -join ', ')"

$short = $Sha.Substring(0, 7)
$registry = "ghcr.io/$($Repo.ToLower())"
$failed = @()
foreach ($s in $targets) {
    & (Join-Path $PSScriptRoot 'deploy-update.ps1') -Service $s -Image "${registry}/${s}:sha-$short" -Message "CD $short"
    if ($LASTEXITCODE -ne 0) { $failed += $s }
}
if ($failed) {
    Write-Host "Bản mới lỗi, đã tự quay lại bản trước: $($failed -join ', ')" -ForegroundColor Red
    exit 1
}

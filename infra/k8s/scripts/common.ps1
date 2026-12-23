# Hàm dùng chung cho các script Minikube (dot-source: . (Join-Path $PSScriptRoot 'common.ps1'))

$Spring = @{ 'gateway' = 8000; 'cart-service' = 8083; 'ordering-service' = 8084; 'review-service' = 8086 }
$Quarkus = @{ 'customer-service' = 8081; 'catalog-service' = 8082; 'inventory-service' = 8085
              'ai-service' = 8087; 'media-service' = 8088; 'notification-service' = 8089 }

function Step($text) { Write-Host ("[{0:HH:mm:ss}] {1}" -f (Get-Date), $text) -ForegroundColor Cyan }

function Invoke-Checked([string]$what, [scriptblock]$block) {
    & $block
    if ($LASTEXITCODE -ne 0) { throw "$what thất bại (mã $LASTEXITCODE)" }
}

function Find-Maven {
    $cmd = Get-Command mvn -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    # Maven đi kèm IntelliJ
    $bundled = Get-ChildItem 'C:\Program Files\JetBrains\*\plugins\maven\lib\maven3\bin\mvn.cmd' -ErrorAction SilentlyContinue |
        Sort-Object FullName -Descending | Select-Object -First 1
    if ($bundled) { return $bundled.FullName }
    throw 'Không tìm thấy mvn (PATH hoặc Maven của IntelliJ). Build trước rồi chạy lại với -SkipMaven.'
}

function Use-Jdk21 {
    $javaExe = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\java.exe' } else { 'java' }
    $version = (& cmd /c "`"$javaExe`" -version 2>&1") -join ' '
    if ($version -match 'version "21') { return }
    $jdk = Get-ChildItem (Join-Path $env:USERPROFILE '.jdks') -Directory -ErrorAction SilentlyContinue |
        Where-Object { $_.Name -match '21' } | Select-Object -First 1
    if (-not $jdk) { throw 'Dự án cần JDK 21: đặt JAVA_HOME tới JDK 21 rồi chạy lại.' }
    $env:JAVA_HOME = $jdk.FullName
    $env:Path = (Join-Path $jdk.FullName 'bin') + ';' + $env:Path
    Write-Host "  dùng JDK $($jdk.FullName)"
}

# docker build image của một backend service từ target/ đã build bằng Maven
function Build-ServiceImage([string]$service, [string]$image, [string]$repoRoot) {
    $stack = if ($Spring.ContainsKey($service)) { 'spring' } else { 'quarkus' }
    $port = if ($Spring.ContainsKey($service)) { $Spring[$service] } else { $Quarkus[$service] }
    Step "docker build ($stack) -> $image"
    Push-Location $repoRoot
    try {
        Invoke-Checked 'docker build' {
            docker build -q -f "infra/docker/Dockerfile.$stack" --build-arg "SERVICE_NAME=$service" --build-arg "PORT=$port" -t $image .
        }
    } finally { Pop-Location }
}

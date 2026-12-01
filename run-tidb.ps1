# That's Mine - TiDB Cloud 로컬 실행 (Windows PowerShell 5.1+)
# 비밀번호와 JWT 키는 이 파일에 저장하지 않고 실행할 때 입력합니다.
$ErrorActionPreference = 'Stop'

function Read-SecretText([string]$PromptText) {
    $secureValue = Read-Host -Prompt $PromptText -AsSecureString
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureValue)
    try {
        return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr)
    }
    finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr)
        $secureValue.Dispose()
    }
}

# 업로드된 로그에 나온 TiDB 주소를 기본값으로 사용합니다. Connect 화면과 비교하세요.
$defaultHost = 'gateway01.ap-northeast-1.prod.aws.tidbcloud.com'
$inputHost = Read-Host "TiDB HOST (그대로면 Enter: $defaultHost)"
if ([string]::IsNullOrWhiteSpace($inputHost)) {
    $env:DB_HOST = $defaultHost
}
else {
    $env:DB_HOST = $inputHost.Trim()
}

$env:DB_PORT = '4000'
$env:DB_NAME = 'thatsmine'
$env:DB_OPTIONS = '&sslMode=VERIFY_IDENTITY'
$env:DB_USER = (Read-Host 'TiDB Cloud 사용자명 (Connect 화면의 Username)').Trim()
if ([string]::IsNullOrWhiteSpace($env:DB_USER)) {
    throw 'TiDB 사용자명은 비워 둘 수 없습니다.'
}

$env:DB_PASSWORD = Read-SecretText 'TiDB 데이터베이스 비밀번호'
$env:JWT_SECRET = Read-SecretText 'JWT_SECRET (앞서 생성한 64자 문자열)'
$env:DEMO_ACCOUNT_PASSWORD = Read-SecretText '시연 계정 비밀번호 (8자 이상)'

if ([string]::IsNullOrEmpty($env:DB_PASSWORD)) {
    throw 'TiDB 비밀번호는 비워 둘 수 없습니다.'
}
if ($env:JWT_SECRET.Length -lt 32) {
    throw 'JWT_SECRET은 최소 32자여야 합니다.'
}
if ($env:DEMO_ACCOUNT_PASSWORD.Length -lt 8) {
    throw '시연 계정 비밀번호는 최소 8자여야 합니다.'
}

# 스크립트를 프로젝트 루트 또는 backend 폴더에 저장한 경우 모두 지원합니다.
$backendDir = Join-Path $PSScriptRoot 'backend'
if (-not (Test-Path -LiteralPath (Join-Path $backendDir 'gradlew.bat') -PathType Leaf)) {
    $backendDir = $PSScriptRoot
}
if (-not (Test-Path -LiteralPath (Join-Path $backendDir 'gradlew.bat') -PathType Leaf)) {
    throw 'gradlew.bat를 찾을 수 없습니다. run-tidb.ps1을 프로젝트 루트 또는 backend 폴더에 저장하세요.'
}

Set-Location -LiteralPath $backendDir
$env:PORT = '8081'
Write-Host ''
Write-Host '==== 실행 정보 (비밀번호/비밀키는 출력하지 않음) ===='
Write-Host "HOST: $env:DB_HOST"
Write-Host "PORT: $env:DB_PORT"
Write-Host "DB:   $env:DB_NAME"
Write-Host "USER: $env:DB_USER"
Write-Host "폴더: $backendDir"
Write-Host '==============================================='
Write-Host ''

try {
    & '.\gradlew.bat' 'bootRun' '--args=--spring.profiles.active=demo'
}
finally {
    # 자식 PowerShell에서만 사용하는 비밀번호/비밀키를 종료 시 제거합니다.
    Remove-Item Env:DB_PASSWORD -ErrorAction SilentlyContinue
    Remove-Item Env:JWT_SECRET -ErrorAction SilentlyContinue
    Remove-Item Env:DEMO_ACCOUNT_PASSWORD -ErrorAction SilentlyContinue
}

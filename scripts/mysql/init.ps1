$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'common.ps1')

$context = Get-MySqlContext
if (-not (Test-Path -LiteralPath $context.MysqldExe)) {
    throw "MySQL binaries not found at $($context.DistDir). Extract the official MySQL 8.0.45 ZIP there first."
}

if (Test-Path -LiteralPath $context.DataDir) {
    $existingEntries = @(Get-ChildItem -LiteralPath $context.DataDir -Force -ErrorAction SilentlyContinue)
    if ($existingEntries.Count -gt 0) {
        throw "The data directory is already initialized at $($context.DataDir). Use start.ps1, or remove var/mysql after confirming that its data is disposable."
    }
}
if (Test-Path -LiteralPath $context.PidFile) {
    throw "A pid file already exists at $($context.PidFile). A server may be running."
}

New-Item -ItemType Directory -Force -Path $context.DataDir, $context.RunDir, $context.LogDir | Out-Null

$basePath = $context.DistDir.Replace('\', '/')
$dataPath = $context.DataDir.Replace('\', '/')
$pidPath = $context.PidFile.Replace('\', '/')
$errorLogPath = $context.ErrorLog.Replace('\', '/')

$iniContent = @"
[mysqld]
basedir="$basePath"
datadir="$dataPath"
port=$($context.Port)
bind-address=127.0.0.1
character-set-server=utf8mb4
collation-server=utf8mb4_general_ci
default-time-zone="+08:00"
pid-file="$pidPath"
log-error="$errorLogPath"
mysqlx=0
skip-log-bin

[client]
default-character-set=utf8mb4
"@
# MySQL on Windows rejects a UTF-8 BOM in my.ini. All generated paths are ASCII.
Set-Content -LiteralPath $context.IniFile -Value $iniContent -Encoding ASCII

$initializeArgs = @("--defaults-file=$($context.IniFile)", '--initialize-insecure')
& $context.MysqldExe @initializeArgs
if ($LASTEXITCODE -ne 0) {
    if (Test-Path -LiteralPath $context.ErrorLog) {
        Get-Content -LiteralPath $context.ErrorLog -Tail 30
    }
    throw 'mysqld --initialize-insecure failed.'
}

Start-MySqlInstance -Context $context | Out-Null

$newRootPassword = $context.RootPassword.Replace("'", "''")
$setRootPasswordSql = "ALTER USER 'root'@'localhost' IDENTIFIED BY '$newRootPassword';"
$mysqlArgs = @(
    '--protocol=TCP',
    '--host=127.0.0.1',
    "--port=$($context.Port)",
    '--user=root',
    "--execute=$setRootPasswordSql"
)
& $context.MysqlExe @mysqlArgs
if ($LASTEXITCODE -ne 0) {
    throw 'Failed to set the root password after initialization.'
}

Write-Host "MySQL initialized on 127.0.0.1:$($context.Port)."

& (Join-Path $PSScriptRoot 'load-baseline.ps1') -Force
& (Join-Path $PSScriptRoot 'configure-app-user.ps1')
& (Join-Path $PSScriptRoot 'migrate.ps1')

Write-Host 'Initialization complete.'

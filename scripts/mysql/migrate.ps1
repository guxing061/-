param(
    [switch]$InfoOnly
)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'common.ps1')

$context = Get-MySqlContext
if (-not (Test-MySqlPidFile -Context $context)) {
    throw 'MySQL is not running. Run scripts/mysql/start.ps1 first.'
}
if (-not (Test-Path -LiteralPath $context.FlywayCmd)) {
    throw "Flyway CLI not found at $($context.FlywayCmd)."
}
if (-not (Test-Path -LiteralPath $context.MigrationsDir)) {
    throw "Migrations directory not found at $($context.MigrationsDir)."
}

$migrationsLocation = 'filesystem:' + ($context.MigrationsDir.Replace('\', '/'))
$settings = [ordered]@{
    FLYWAY_URL               = "jdbc:mysql://127.0.0.1:$($context.Port)/$($context.Database)?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai"
    FLYWAY_USER              = 'root'
    FLYWAY_PASSWORD          = $context.RootPassword
    FLYWAY_LOCATIONS         = $migrationsLocation
    FLYWAY_BASELINE_ON_MIGRATE = 'true'
    FLYWAY_BASELINE_VERSION  = '1'
}

$previousValues = @{}
foreach ($name in $settings.Keys) {
    $previousValues[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
    [Environment]::SetEnvironmentVariable($name, $settings[$name], 'Process')
}

try {
    $command = 'migrate'
    if ($InfoOnly) {
        $command = 'info'
    }
    & $context.FlywayCmd $command
    if ($LASTEXITCODE -ne 0) {
        throw "Flyway $command failed with exit code $LASTEXITCODE."
    }
}
finally {
    foreach ($name in $settings.Keys) {
        [Environment]::SetEnvironmentVariable($name, $previousValues[$name], 'Process')
    }
}


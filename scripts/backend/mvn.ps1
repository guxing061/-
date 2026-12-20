$ErrorActionPreference = 'Stop'

$projectRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '..\..')).Path
$pomFile = Join-Path $projectRoot 'backend\pom.xml'
$localMaven = Join-Path $projectRoot '.tools\apache-maven-3.9.16\bin\mvn.cmd'
$localSettings = Join-Path $projectRoot '.tools\maven-settings.xml'

$maven = $localMaven
if (-not (Test-Path -LiteralPath $maven)) {
    $command = Get-Command 'mvn.cmd' -ErrorAction SilentlyContinue
    if ($null -eq $command) {
        $command = Get-Command 'mvn' -ErrorAction SilentlyContinue
    }
    if ($null -eq $command) {
        throw 'Maven was not found. Install Maven 3.9+ or restore the project .tools/apache-maven-3.9.16 directory.'
    }
    $maven = $command.Source
}

$mavenArguments = @('-f', $pomFile)
if (Test-Path -LiteralPath $localSettings) {
    $mavenArguments = @('-s', $localSettings) + $mavenArguments
}
$mavenArguments += $args

& $maven @mavenArguments
exit $LASTEXITCODE

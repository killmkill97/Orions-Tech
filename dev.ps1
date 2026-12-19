param(
    [ValidateSet('all', 'neoforge')]
    [string]$Target = 'all',
    [string]$Task = 'build',
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$GradleArgs = @()
)

$ErrorActionPreference = 'Stop'
if ($Target -eq 'all' -and $Task -in @('runClient', 'runServer')) {
    throw 'Choose neoforge for runClient/runServer.'
}

function Find-Jdk([int[]]$PreferredVersions) {
    $candidates = @($env:JAVA17_HOME, $env:JAVA21_HOME, $env:JAVA_HOME)
    $roots = @(
        "$env:ProgramFiles\Java", "$env:ProgramFiles\Eclipse Adoptium",
        "$env:ProgramFiles\Microsoft", "$env:USERPROFILE\.jdks",
        "$env:USERPROFILE\.gradle\jdks"
    )
    foreach ($root in $roots) {
        if (Test-Path -LiteralPath $root) {
            foreach ($child in Get-ChildItem -LiteralPath $root -Directory) {
                $candidates += $child.FullName
                if (Test-Path -LiteralPath (Join-Path $child.FullName 'release')) { continue }
                $candidates += @(Get-ChildItem -LiteralPath $child.FullName -Directory | ForEach-Object FullName)
            }
        }
    }
    foreach ($major in $PreferredVersions) {
        foreach ($candidate in $candidates) {
            if (-not $candidate) { continue }
            $release = Join-Path $candidate 'release'
            if ((Test-Path -LiteralPath (Join-Path $candidate 'bin\javac.exe')) -and
                (Test-Path -LiteralPath $release) -and
                (Select-String -LiteralPath $release -Pattern ('^JAVA_VERSION="' + $major + '(\.|"|\+)') -Quiet)) {
                return $candidate
            }
        }
    }
    throw 'No compatible JDK 21 found. Set JAVA21_HOME to your JDK 21 folder.'
}

$originalJavaHome = $env:JAVA_HOME
try {
    $targets = if ($Target -eq 'all') { @('neoforge') } else { @($Target) }
    foreach ($selected in $targets) {
        $directory = 'neoforge-1.21.1'
        $env:JAVA_HOME = Find-Jdk @(21)
        $projectPath = Join-Path $PSScriptRoot $directory
        Write-Host "[$selected] $Task | JAVA_HOME=$env:JAVA_HOME"
        & (Join-Path $projectPath 'gradlew.bat') -p $projectPath $Task '--console=plain' @GradleArgs
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
}
finally {
    $env:JAVA_HOME = $originalJavaHome
}

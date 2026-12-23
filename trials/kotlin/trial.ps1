# Local-only candidate. Use Android Studio's bundled JBR and Kotlin compiler.
[CmdletBinding()]
param(
    [string]$StudioRoot = "$env:ProgramFiles\Android\Android Studio",
    [string]$SdkRoot = "$env:LOCALAPPDATA\Android\Sdk",
    [string]$GsonJar,
    [string]$JschJar,
    [string]$BcProvJar,
    [ValidateSet('all', 'test', 'apk', 'lab', 'vps')][string]$Task = 'all'
)
Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Invoke-TrialTool([string]$Executable, [string[]]$Arguments) {
    & $Executable @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "$Executable failed with exit code $LASTEXITCODE"
    }
}

$jbr = Join-Path $StudioRoot 'jbr\bin'
$java = Join-Path $jbr 'java.exe'
$kotlin = Join-Path $StudioRoot 'plugins\Kotlin\kotlinc'
$stdlib = Join-Path $kotlin 'lib\kotlin-stdlib.jar'
$platform = Join-Path $SdkRoot 'platforms\android-36\android.jar'
$tools = Join-Path $SdkRoot 'build-tools\37.0.0'
$build = Join-Path $PSScriptRoot 'build'
$fixture = (Resolve-Path -LiteralPath "$PSScriptRoot\..\..\tests\fixtures\switch_during_paste.json").Path
$compiler = @("-Dkotlin.home=$kotlin", '-cp', "$kotlin\lib\*", 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
    '-jvm-target', '1.8', '-no-reflect')
$core = @(Get-ChildItem -LiteralPath "$PSScriptRoot\core" -Filter '*.kt' -File | Sort-Object Name | ForEach-Object FullName)
New-Item -ItemType Directory -Path $build -Force | Out-Null
Write-Output "Kotlin $(Get-Content -LiteralPath "$kotlin\build.txt")"
Invoke-TrialTool $java @('-version')

if ($Task -in 'test', 'all') {
    if (-not $GsonJar) {
        $homeDir = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { "$env:USERPROFILE\.gradle" }
        $pattern = "$homeDir\wrapper\dists\gradle-9.6.1-bin\*\gradle-9.6.1\lib\gson-2.13.1.jar"
        $GsonJar = Get-ChildItem -Path $pattern -File | Select-Object -First 1 -ExpandProperty FullName
    }
    if (-not $GsonJar -or -not (Test-Path -LiteralPath $GsonJar -PathType Leaf)) {
        throw 'Supply a local Gson 2.13.1 jar with -GsonJar for JVM tests.'
    }
    $tests = "$build\tests.jar"
    Invoke-TrialTool $java ($compiler + @('-cp', $GsonJar, '-d', $tests) + $core + @("$PSScriptRoot\test\TrialTest.kt"))
    Invoke-TrialTool $java @('-cp', "$tests;$stdlib;$GsonJar", 'local.mythen.trial.kotlinapp.TrialTestKt', $fixture)
}

if ($Task -ne 'test') {
    $lab = $Task -eq 'lab'
    $vps = $Task -eq 'vps'
    $manifest = "$PSScriptRoot\AndroidManifest.xml"
    $classpath = $platform
    $extra = @()
    $app = @(Get-ChildItem -LiteralPath "$PSScriptRoot\android" -Filter '*.kt' -File | Sort-Object Name | ForEach-Object FullName)
    if ($lab -or $vps) {
        if (!$JschJar) {
            $homeDir = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { "$env:USERPROFILE\.gradle" }
            $pattern = "$homeDir\wrapper\dists\gradle-9.6.1-bin\*\gradle-9.6.1\lib\plugins\jsch-0.2.16.jar"
            $JschJar = Get-ChildItem -Path $pattern -File | Select-Object -First 1 -ExpandProperty FullName
        }
        if (!$JschJar -or (Get-FileHash -LiteralPath $JschJar).Hash -ne '562165C28741DF479DE96FC492D66A7F33CD403D179DF21D81734E93AA0942F1') {
            throw 'Supply the reviewed local JSch 0.2.16 jar with -JschJar.'
        }
        $core = @("$PSScriptRoot\android\Surface.kt")
        $classpath = "$platform;$JschJar"
        $extra = @($JschJar)
    }
    if ($lab) {
        $pins = "$PSScriptRoot\..\..\tests\ssh\node_modules\.mythen-known-hosts"
        if (!(Test-Path -LiteralPath $pins)) { throw 'Run node tests/ssh/hosts.mjs first.' }
        $build = Join-Path $build 'loopback'
        $manifest = "$PSScriptRoot\loopback\AndroidManifest.xml"
        $app = @(Get-ChildItem -LiteralPath "$PSScriptRoot\loopback" -Filter '*.kt' -File | Sort-Object Name | ForEach-Object FullName)
    } elseif ($vps) {
        if (!$BcProvJar) {
            $homeDir = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { "$env:USERPROFILE\.gradle" }
            $pattern = "$homeDir\wrapper\dists\gradle-9.6.1-bin\*\gradle-9.6.1\lib\plugins\bcprov-jdk18on-1.84.jar"
            $BcProvJar = Get-ChildItem -Path $pattern -File | Select-Object -First 1 -ExpandProperty FullName
        }
        if (!$BcProvJar -or (Get-FileHash -LiteralPath $BcProvJar).Hash -ne '64D6C5A6121FCD927152DD182CBED39AFE0FDA641A970D9BCC0C9CB1858B2731') {
            throw 'Supply the reviewed local bcprov-jdk18on-1.84.jar with -BcProvJar.'
        }
        $extra = @($JschJar, $BcProvJar)
        $build = Join-Path $build 'vps'
        $manifest = "$PSScriptRoot\vps\AndroidManifest.xml"
        $app = @(Get-ChildItem -LiteralPath "$PSScriptRoot\vps" -Filter '*.kt' -File | Sort-Object Name | ForEach-Object FullName)
    }
    $program = "$build\candidate.jar"
    $assets = "$build\assets"
    $raw = "$build\unsigned.apk"
    $aligned = "$build\aligned.apk"
    $apk = "$build\mythen-kotlin-debug.apk"
    $key = "$build\local-debug.p12"
    New-Item -ItemType Directory -Path $build -Force | Out-Null
    if (-not $vps) {
        New-Item -ItemType Directory -Path $assets -Force | Out-Null
        if ($lab) {
            $lines = @(Get-Content -LiteralPath $pins)
            if ($lines.Count -ne 2) { throw 'Need two SSH pins.' }
            for ($index = 0; $index -lt 2; $index++) {
                $port = 24681 + $index
                $parts = $lines[$index].Split(' ')
                if ($parts.Count -lt 3 -or $parts[0] -ne "[127.0.0.1]:$port" -or $parts[1] -ne 'ecdsa-sha2-nistp256' -or $parts[2] -notmatch '^[A-Za-z0-9+/]{120,220}={0,2}$') {
                    throw 'Unexpected lab pin.'
                }
                $lines[$index] = $parts[0..2] -join ' '
            }
            Set-Content -LiteralPath "$assets\known_hosts" -Encoding ascii -Value $lines
        } else {
            Copy-Item -LiteralPath $fixture -Destination $assets
        }
        if (@(Get-ChildItem -LiteralPath $assets -Force).Count -ne 1) {
            throw 'Unexpected entries in build/assets. Package only the routing fixture.'
        }
    }
    Invoke-TrialTool $java ($compiler + @('-cp', $classpath, '-d', $program) + $core + $app)
    $dexDir = Join-Path $build 'dex'
    if (Test-Path -LiteralPath $dexDir) { Remove-Item -LiteralPath $dexDir -Recurse -Force }
    New-Item -ItemType Directory -Path $dexDir -Force | Out-Null
    Invoke-TrialTool $java (@('-cp', "$tools\lib\d8.jar", 'com.android.tools.r8.D8', '--debug',
        '--min-api', '26', '--lib', $platform, '--output', $dexDir, $program, $stdlib) + $extra)
    $dexFiles = @(Get-ChildItem -LiteralPath $dexDir -Filter 'classes*.dex' -File | Sort-Object Name | ForEach-Object Name)
    if ($dexFiles.Count -eq 0) { throw 'D8 produced no dex files.' }
    $aaptArgs = @('link', '-I', $platform, '--manifest', $manifest, '--debug-mode')
    if (-not $vps) { $aaptArgs += @('-A', $assets) }
    $aaptArgs += @('-o', $raw)
    Invoke-TrialTool "$tools\aapt2.exe" $aaptArgs
    $jarUpdate = @('--update', '--file', $raw)
    foreach ($dex in $dexFiles) { $jarUpdate += @('-C', $dexDir, $dex) }
    Invoke-TrialTool "$jbr\jar.exe" $jarUpdate
    Write-Output "Packaged $($dexFiles.Count) dex file(s): $($dexFiles -join ', ')"
    Invoke-TrialTool "$tools\zipalign.exe" @('-f', '4', $raw, $aligned)
    # Disposable debug identity only. Never request a user's Android signing key.
    if (-not (Test-Path -LiteralPath $key)) {
        Invoke-TrialTool "$jbr\keytool.exe" @('-genkeypair', '-keystore', $key, '-storetype', 'PKCS12',
            '-alias', 'trial', '-storepass', 'android', '-keyalg', 'RSA', '-keysize', '2048',
            '-validity', '90', '-dname', 'CN=Offline trial')
    }
    $signer = @('-jar', "$tools\lib\apksigner.jar")
    Invoke-TrialTool $java ($signer + @('sign', '--ks', $key, '--ks-key-alias', 'trial',
        '--ks-pass', 'pass:android', '--out', $apk, $aligned))
    Invoke-TrialTool $java ($signer + @('verify', '--verbose', $apk))
    Invoke-TrialTool "$tools\zipalign.exe" @('-c', '4', $apk)
    Invoke-TrialTool "$tools\aapt2.exe" @('dump', 'permissions', $apk)
    if ($lab) { Write-Output 'Built and verified build/loopback/mythen-kotlin-debug.apk' }
    elseif ($vps) { Write-Output 'Built and verified build/vps/mythen-kotlin-debug.apk' }
    else { Write-Output 'Built and verified build/mythen-kotlin-debug.apk' }
}

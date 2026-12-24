# Builds both apps with the tools that come with Android Studio and the Android SDK. Downloads nothing.
#   .\build.ps1            the blocker and the test-ads app, for development
#   .\build.ps1 release    the blocker as published, signed with your own private key
# Finished apps go in the out folder.
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
$sdk = "$env:LOCALAPPDATA\Android\Sdk"
$tools = "$sdk\build-tools\36.1.0"
$androidJar = "$sdk\platforms\android-36\android.jar"
$kotlin = 'C:\Program Files\Android\Android Studio\plugins\Kotlin\kotlinc'
$stdlib = "$kotlin\lib\kotlin-stdlib.jar"
$release = $args -contains 'release'
$keystore = "$PSScriptRoot\debug.keystore"
$keyPassword = 'android'
if ($release) {
    # The release key stays outside the project so it can't be published by accident. Keep a backup:
    # Android only accepts an update that was signed with the same key.
    $keyFolder = "$env:USERPROFILE\.ad-blocker-key"
    $keystore = "$keyFolder\release.keystore"
    if (-not (Test-Path $keystore)) {
        New-Item -ItemType Directory -Force $keyFolder | Out-Null
        $bytes = New-Object byte[] 24
        [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
        [IO.File]::WriteAllText("$keyFolder\password.txt", [BitConverter]::ToString($bytes).Replace('-', ''))
    }
    $keyPassword = [IO.File]::ReadAllText("$keyFolder\password.txt").Trim()
}

function Invoke-Tool([string]$exe, [string[]]$arguments) {
    & $exe @arguments
    if ($LASTEXITCODE -ne 0) { throw "$(Split-Path $exe -Leaf) failed with exit code $LASTEXITCODE" }
}

if (-not (Test-Path $keystore)) {
    Invoke-Tool keytool @('-genkeypair', '-keystore', $keystore, '-storepass', $keyPassword, '-alias', 'debug',
        '-keyalg', 'RSA', '-keysize', '2048', '-validity', '10000', '-dname', 'CN=Ad Blocker')
}

# Converting the Kotlin library is the slow step and its result never changes, so do it once.
if (-not (Test-Path 'build\kotlin\classes.dex')) {
    New-Item -ItemType Directory -Force 'build\kotlin' | Out-Null
    Invoke-Tool java @('-cp', "$tools\lib\d8.jar", 'com.android.tools.r8.D8', '--lib', $androidJar,
        '--min-api', '29', '--output', 'build\kotlin', $stdlib)
}

function Build-App([string]$source, [string]$apkName) {
    $out = "build\$source"
    if (Test-Path $out) { Remove-Item -Recurse -Force $out }
    New-Item -ItemType Directory -Force "$out\gen", "$out\dex", 'out' | Out-Null

    $link = @('link', '-I', $androidJar, '--manifest', "$source\AndroidManifest.xml", '-A', "$source\assets",
        '--java', "$out\gen", '--min-sdk-version', '29', '--target-sdk-version', '34',
        '-o', "$out\base.apk")
    if (-not $release) { $link += '--debug-mode' }
    if (Test-Path "$source\res") {
        Invoke-Tool "$tools\aapt2.exe" @('compile', '--dir', "$source\res", '-o', "$out\res.zip")
        $link += "$out\res.zip"
    }
    Invoke-Tool "$tools\aapt2.exe" $link

    $classpath = $androidJar
    $jars = @("$out\app.jar")
    $rFiles = @(Get-ChildItem "$out\gen" -Recurse -Filter R.java | ForEach-Object FullName)
    if ($rFiles) {
        Invoke-Tool javac (@('--release', '11', '-d', "$out\r") + $rFiles)
        Invoke-Tool jar @('cf', "$out\r.jar", '-C', "$out\r", '.')
        $classpath += ";$out\r.jar"
        $jars += "$out\r.jar"
    }
    Invoke-Tool java @('-cp', "$kotlin\lib\kotlin-compiler.jar", 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
        '-kotlin-home', $kotlin, '-no-jdk', '-no-reflect', '-jvm-target', '11', '-cp', $classpath,
        '-d', "$out\app.jar", "$source\src")
    Invoke-Tool java (@('-cp', "$tools\lib\d8.jar", 'com.android.tools.r8.D8', '--lib', $androidJar,
        '--classpath', $stdlib, '--min-api', '29', '--output', "$out\dex") + $jars)
    Copy-Item 'build\kotlin\classes.dex' "$out\dex\classes2.dex"

    Invoke-Tool jar @('ufM', "$out\base.apk", '-C', "$out\dex", '.')
    Invoke-Tool "$tools\zipalign.exe" @('-f', '4', "$out\base.apk", "$out\aligned.apk")
    Invoke-Tool java @('-jar', "$tools\lib\apksigner.jar", 'sign', '--ks', $keystore, '--ks-pass', "pass:$keyPassword", '--v4-signing-enabled', 'false',
        '--out', "out\$apkName", "$out\aligned.apk")
    Write-Output "Built out\$apkName"
}

if ($release) { Build-App 'blocker' 'ad-blocker-release.apk' }
if (-not $args -or $args -contains 'blocker') { Build-App 'blocker' 'ad-blocker.apk' }
if (-not $args -or $args -contains 'testads') { Build-App 'testads' 'test-ads.apk' }
# A stand-in for Inshorts, used to test the ad skipper. Install it on a virtual phone only.
if ($args -contains 'standin') { Build-App 'standin' 'inshorts-standin.apk' }

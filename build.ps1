# Compile PhoneColibrinanoLink : .\build.ps1  (APK signé dans dist\PhoneColibrinanoLink-<version>.apk)
# Chaîne d'outils (JDK, Gradle, SDK Android) : variable PCL_TOOLCHAIN, sinon celle de l'auteur ; sdk.dir est lu dans local.properties
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$tc = if ($env:PCL_TOOLCHAIN) { $env:PCL_TOOLCHAIN } else { 'J:\claude\SDRLINK Smartphone\toolchain' }
$env:JAVA_HOME = "$tc\jdk"
Set-Location $root
if (-not (Test-Path "$root\phonecolibrinanolink.jks")) {
    & "$tc\jdk\bin\keytool.exe" -genkeypair -keystore "$root\phonecolibrinanolink.jks" -storepass phonecolibrinanolink -keypass phonecolibrinanolink -alias phonecolibrinanolink -keyalg RSA -keysize 2048 -validity 36500 -dname 'CN=PhoneColibrinanoLink'
}
& "$tc\gradle\bin\gradle.bat" --no-daemon -q assembleRelease
if ($LASTEXITCODE -ne 0) { throw 'Echec de la compilation' }
$ver = ([regex]::Match((Get-Content "$root\app\build.gradle" -Raw), "versionName '([^']+)'")).Groups[1].Value
New-Item -ItemType Directory -Force "$root\dist" | Out-Null
Copy-Item "$root\app\build\outputs\apk\release\app-release.apk" "$root\dist\PhoneColibrinanoLink-$ver.apk" -Force
"OK : dist\PhoneColibrinanoLink-$ver.apk"
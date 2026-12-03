param([string]$EnvFile = '.env')
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root
$directory = Join-Path $root '.local-tls'
$store = Join-Path $directory 'notification.p12'
$cert = Join-Path $directory 'notification.pem'
$trust = Join-Path $directory 'truststore.p12'
if (!(Test-Path -LiteralPath $trust)) { throw 'Create the local TLS truststore first using prepare-local-tls.ps1.' }
if ((Test-Path -LiteralPath $store) -or (Test-Path -LiteralPath $cert)) { throw 'Notification certificate files already exist; preserve them.' }
$line = Get-Content -LiteralPath $EnvFile | Where-Object { $_ -match '^LOCAL_TLS_PASSWORD=' } | Select-Object -First 1
if (!$line) { throw 'LOCAL_TLS_PASSWORD is missing.' }
$env:LOCAL_TLS_PASSWORD = $line.Substring('LOCAL_TLS_PASSWORD='.Length).Trim()
$keytool = Join-Path $env:JAVA_HOME 'bin/keytool.exe'
if (!(Test-Path -LiteralPath $keytool)) { throw 'Set JAVA_HOME to the Java 17 JDK.' }
$ErrorActionPreference = 'Continue'
& $keytool -genkeypair -alias notification -keyalg RSA -keysize 2048 -storetype PKCS12 -keystore $store -storepass:env LOCAL_TLS_PASSWORD -keypass:env LOCAL_TLS_PASSWORD -dname 'CN=notification' -ext 'SAN=dns:notification' -validity 365 -noprompt 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not create notification certificate.' }
& $keytool -exportcert -rfc -alias notification -keystore $store -storepass:env LOCAL_TLS_PASSWORD -file $cert 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not export notification certificate.' }
& $keytool -importcert -noprompt -alias medirdv-notification -file $cert -keystore $trust -storepass:env LOCAL_TLS_PASSWORD 2>&1 | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Could not add notification certificate to truststore.' }
$ErrorActionPreference = 'Stop'
Write-Output 'Notification certificate added to the existing local truststore.'

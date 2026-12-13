$ErrorActionPreference = "Stop"

$Repo = "I-am-Inso/NoNameBelowBot"
$Branch = "feature/github-self-updater"
$Alias = "nonamebelow"
$KeystorePath = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot "..\NoNameBelowBot-release.jks"))

function ConvertFrom-SecureStringToPlainText([System.Security.SecureString]$Value) {
    $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($Value)
    try {
        return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    }
    finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    }
}

$Gh = Get-Command gh -ErrorAction SilentlyContinue
if (-not $Gh) {
    throw "GitHub CLI (gh) не найден. Установи GitHub CLI, выполни 'gh auth login', затем запусти скрипт снова."
}
& gh auth status --hostname github.com
if ($LASTEXITCODE -ne 0) {
    throw "Сначала выполни 'gh auth login' и войди в аккаунт с правом администратора репозитория."
}

$Keytool = Get-Command keytool -ErrorAction SilentlyContinue
$KeytoolPath = $null
if ($Keytool) {
    $KeytoolPath = $Keytool.Source
}
else {
    $Candidates = @()
    if ($env:JAVA_HOME) { $Candidates += (Join-Path $env:JAVA_HOME "bin\keytool.exe") }
    if ($env:ProgramFiles) { $Candidates += (Join-Path $env:ProgramFiles "Android\Android Studio\jbr\bin\keytool.exe") }
    if ($env:LOCALAPPDATA) { $Candidates += (Join-Path $env:LOCALAPPDATA "Programs\Android Studio\jbr\bin\keytool.exe") }
    $KeytoolPath = $Candidates | Where-Object { Test-Path $_ } | Select-Object -First 1
}
if (-not $KeytoolPath -or -not (Test-Path $KeytoolPath)) {
    throw "keytool.exe не найден. Установи JDK 17 или Android Studio и добавь keytool в PATH."
}

$SecurePassword = Read-Host "Придумай пароль для постоянного ключа подписи (не менее 16 символов)" -AsSecureString
$Password = ConvertFrom-SecureStringToPlainText $SecurePassword
if ($Password.Length -lt 16) {
    throw "Пароль должен содержать не менее 16 символов."
}

$PasswordFile = [System.IO.Path]::GetTempFileName()
try {
    [System.IO.File]::WriteAllText($PasswordFile, $Password, [System.Text.Encoding]::ASCII)

    if (-not (Test-Path $KeystorePath)) {
        $KeytoolArgs = @(
            "-genkeypair", "-v",
            "-keystore", $KeystorePath,
            "-alias", $Alias,
            "-keyalg", "RSA",
            "-keysize", "3072",
            "-validity", "10000",
            "-dname", "CN=No Name Below Bot, OU=Android, O=Personal, L=Local, ST=Local, C=DE",
            "-storepass:file", $PasswordFile,
            "-keypass:file", $PasswordFile
        )
        & $KeytoolPath @KeytoolArgs
        if ($LASTEXITCODE -ne 0) {
            throw "keytool не смог создать ключ подписи."
        }
    }
    else {
        Write-Host "Найден существующий keystore — использую его, новый ключ не создаю." -ForegroundColor Yellow
    }

    & $KeytoolPath -list -keystore $KeystorePath -alias $Alias -storepass:file $PasswordFile
    if ($LASTEXITCODE -ne 0) {
        throw "Пароль не подходит к существующему keystore или alias отсутствует. Секреты не изменены."
    }
}
finally {
    Remove-Item $PasswordFile -Force -ErrorAction SilentlyContinue
}

$KeystoreBase64 = [Convert]::ToBase64String([System.IO.File]::ReadAllBytes($KeystorePath))
$KeystoreBase64 | & gh secret set ANDROID_KEYSTORE_BASE64 --repo $Repo
if ($LASTEXITCODE -ne 0) { throw "Не удалось записать ANDROID_KEYSTORE_BASE64 в GitHub Secrets." }

$Password | & gh secret set ANDROID_KEYSTORE_PASSWORD --repo $Repo
if ($LASTEXITCODE -ne 0) { throw "Не удалось записать ANDROID_KEYSTORE_PASSWORD в GitHub Secrets." }

Write-Host ""
Write-Host "Постоянный ключ подписи создан и сохранён в GitHub Actions Secrets." -ForegroundColor Green
Write-Host "Локальная резервная копия: $KeystorePath" -ForegroundColor Yellow
Write-Host "Сохрани keystore и пароль в надёжном месте. Не удаляй их и никогда не добавляй keystore в Git."
Write-Host ""
Write-Host "Запускаю сборку стабильного APK из ветки $Branch..."
& gh workflow run android-ci.yml --repo $Repo --ref $Branch
if ($LASTEXITCODE -ne 0) {
    throw "Не удалось запустить workflow. Можно запустить Android CI вручную на ветке $Branch."
}
Write-Host "Workflow запущен. APK появится в GitHub Releases после успешной сборки." -ForegroundColor Green

$Password = $null
$KeystoreBase64 = $null

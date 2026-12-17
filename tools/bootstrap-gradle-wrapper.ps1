$ErrorActionPreference = 'Stop'
$GradleVersion = '8.11.1'
$CacheRoot = Join-Path $env:USERPROFILE '.gradle\bootstrap'
$InstallDir = Join-Path $CacheRoot "gradle-$GradleVersion"
$ZipPath = Join-Path $CacheRoot "gradle-$GradleVersion-bin.zip"
$DistributionUrl = "https://services.gradle.org/distributions/gradle-$GradleVersion-bin.zip"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

if (-not $env:JAVA_HOME) {
    $JdkCandidates = @(
        (Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'),
        (Join-Path $env:LOCALAPPDATA 'Programs\Android Studio\jbr')
    )
    foreach ($Candidate in $JdkCandidates) {
        if (Test-Path (Join-Path $Candidate 'bin\java.exe')) {
            $env:JAVA_HOME = $Candidate
            break
        }
    }
}
if (-not $env:JAVA_HOME -and -not (Get-Command java -ErrorAction SilentlyContinue)) {
    throw 'Java was not found. Install Android Studio or set JAVA_HOME to a JDK 17+ directory.'
}
$ChecksumUrl = "$DistributionUrl.sha256"

New-Item -ItemType Directory -Force -Path $CacheRoot | Out-Null

if (-not (Test-Path (Join-Path $InstallDir 'bin\gradle.bat'))) {
    Write-Host "Downloading Gradle $GradleVersion..."
    Invoke-WebRequest -Uri $DistributionUrl -OutFile $ZipPath
    $ExpectedHash = (Invoke-WebRequest -Uri $ChecksumUrl).Content.Trim().Split(' ')[0].ToLowerInvariant()
    $ActualHash = (Get-FileHash -Path $ZipPath -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($ActualHash -ne $ExpectedHash) {
        Remove-Item -Force $ZipPath
        throw 'Gradle archive SHA-256 mismatch. The archive was deleted.'
    }
    Expand-Archive -Path $ZipPath -DestinationPath $CacheRoot -Force
}

$GradleBat = Join-Path $InstallDir 'bin\gradle.bat'
Write-Host 'Generating the official Gradle Wrapper files for this project...'
& $GradleBat wrapper --gradle-version $GradleVersion --distribution-type bin
if ($LASTEXITCODE -ne 0) { throw "Gradle wrapper generation failed with exit code $LASTEXITCODE" }
Write-Host 'Gradle Wrapper created. Next run: .\gradlew.bat testDebugUnitTest assembleDebug'

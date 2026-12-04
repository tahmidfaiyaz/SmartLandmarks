$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
if ((Test-Path '.\gradle\wrapper\gradle-wrapper.jar') -and (Test-Path '.\gradlew.bat')) {
    Write-Host 'Gradle wrapper is already installed.'
    exit 0
}
# Use Android Studio's bundled JDK if JAVA_HOME is not set.
if (-not $env:JAVA_HOME) {
    $jbr = Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'
    if (Test-Path "$jbr\bin\java.exe") { $env:JAVA_HOME = $jbr }
}
if (-not $env:JAVA_HOME -and -not (Get-Command java -ErrorAction SilentlyContinue)) {
    throw 'Install Android Studio or JDK 17, then set JAVA_HOME.'
}
$version = '8.9'
$cache = Join-Path $PSScriptRoot '.gradle-bootstrap'
$dist = Join-Path $cache "gradle-$version"
$zip = Join-Path $cache "gradle-$version-bin.zip"
New-Item -ItemType Directory -Force -Path $cache | Out-Null
if (-not (Test-Path "$dist\bin\gradle.bat")) {
    $url = "https://services.gradle.org/distributions/gradle-$version-bin.zip"
    Write-Host "Downloading official Gradle $version distribution..."
    Invoke-WebRequest -UseBasicParsing -Uri $url -OutFile $zip
    $expected = (Invoke-RestMethod -Uri "$url.sha256").ToString().Trim().ToLowerInvariant()
    $actual = (Get-FileHash -Algorithm SHA256 -Path $zip).Hash.ToLowerInvariant()
    if ($expected -ne $actual) { Remove-Item $zip; throw 'Gradle SHA-256 verification failed.' }
    Expand-Archive -Path $zip -DestinationPath $cache -Force
}
# Generate the standard wrapper in an isolated temporary Gradle project so that
# Android plugins and SDK need not be configured before wrapper generation.
$tempProject = Join-Path $cache 'wrapper-project'
New-Item -ItemType Directory -Force -Path $tempProject | Out-Null
Set-Content -Path "$tempProject\settings.gradle" -Value "rootProject.name = 'wrapper-bootstrap'" -Encoding Ascii
& "$dist\bin\gradle.bat" -p $tempProject wrapper --gradle-version $version --distribution-type bin
if ($LASTEXITCODE -ne 0) { throw 'Gradle wrapper generation failed.' }
Copy-Item "$tempProject\gradlew" . -Force
Copy-Item "$tempProject\gradlew.bat" . -Force
Copy-Item "$tempProject\gradle\wrapper\gradle-wrapper.jar" '.\gradle\wrapper\' -Force
Copy-Item "$tempProject\gradle\wrapper\gradle-wrapper.properties" '.\gradle\wrapper\' -Force
Write-Host 'Wrapper ready. Open this folder in Android Studio and Sync Project.'

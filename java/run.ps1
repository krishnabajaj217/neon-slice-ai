$ErrorActionPreference = "Stop"

if (!(Test-Path "apache-maven-3.9.6")) {
    Write-Host "Downloading Maven..."
    Invoke-WebRequest -Uri "https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.6/apache-maven-3.9.6-bin.zip" -OutFile "maven.zip"
    Write-Host "Extracting Maven..."
    Expand-Archive -Path "maven.zip" -DestinationPath "." -Force
    Remove-Item "maven.zip"
}

Write-Host "Starting JavaFX Game Engine..."
.\apache-maven-3.9.6\bin\mvn.cmd clean compile javafx:run

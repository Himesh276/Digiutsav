@echo off
setlocal enabledelayedexpansion

set "SCRIPT_DIR=%~dp0"
set "MAVEN_VERSION=3.9.9"
set "LOCAL_MVN=%SCRIPT_DIR%..\.tools\apache-maven-%MAVEN_VERSION%\bin\mvn.cmd"
set "WRAPPER_BASE=%USERPROFILE%\.m2\wrapper\dists\apache-maven-%MAVEN_VERSION%"
set "WRAPPER_MVN=%WRAPPER_BASE%\apache-maven-%MAVEN_VERSION%\bin\mvn.cmd"
set "DIST_URL=https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/%MAVEN_VERSION%/apache-maven-%MAVEN_VERSION%-bin.zip"

if exist "%LOCAL_MVN%" (
    call "%LOCAL_MVN%" %*
    exit /b %ERRORLEVEL%
)

if exist "%WRAPPER_MVN%" (
    call "%WRAPPER_MVN%" %*
    exit /b %ERRORLEVEL%
)

where mvn >nul 2>nul
if %ERRORLEVEL%==0 (
    call mvn %*
    exit /b %ERRORLEVEL%
)

echo Bootstrapping Apache Maven %MAVEN_VERSION% from %DIST_URL% ...
if not exist "%WRAPPER_BASE%" mkdir "%WRAPPER_BASE%"
powershell -NoProfile -ExecutionPolicy Bypass -Command "$ProgressPreference='SilentlyContinue'; Invoke-WebRequest -Uri '%DIST_URL%' -OutFile '%WRAPPER_BASE%\maven.zip'; Expand-Archive -Path '%WRAPPER_BASE%\maven.zip' -DestinationPath '%WRAPPER_BASE%' -Force; Remove-Item '%WRAPPER_BASE%\maven.zip'"
if not exist "%WRAPPER_MVN%" (
    echo Failed to bootstrap Apache Maven %MAVEN_VERSION%.
    exit /b 1
)

call "%WRAPPER_MVN%" %*
exit /b %ERRORLEVEL%

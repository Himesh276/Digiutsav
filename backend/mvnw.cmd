@echo off
setlocal enabledelayedexpansion

REM Auto-select JDK 21+ if JAVA_HOME is unset or points to JDK 17/older
set "NEED_JDK21=1"
if defined JAVA_HOME (
    if exist "%JAVA_HOME%\bin\java.exe" (
        echo "%JAVA_HOME%" | findstr /I /R "jdk-2[1-9] jdk-3[0-9]" >nul
        if !ERRORLEVEL!==0 set "NEED_JDK21=0"
    )
)
if "!NEED_JDK21!"=="1" (
    for %%D in ("C:\Program Files\Java" "C:\Program Files\Eclipse Adoptium" "C:\Program Files\Microsoft") do (
        if exist "%%~D" (
            for /d %%J in ("%%~D\jdk-25*" "%%~D\jdk-24*" "%%~D\jdk-23*" "%%~D\jdk-22*" "%%~D\jdk-21*") do (
                if "!NEED_JDK21!"=="1" if exist "%%~J\bin\java.exe" (
                    set "JAVA_HOME=%%~J"
                    set "PATH=%%~J\bin;!PATH!"
                    set "NEED_JDK21=0"
                )
            )
        )
    )
)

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

@echo off
rem Maven Wrapper Startup Script for Windows
rem Generated for Maven 3.9.6
rem Verifies wrapper JAR SHA-256 checksum on every invocation.
rem Maven distribution checksum is verified by Maven Wrapper itself via distributionSha256Sum property.

setlocal enabledelayedexpansion

rem Determine the directory of this script (remove trailing backslash from %~dp0)
set "SCRIPT_DIR=%~dp0"
if "%SCRIPT_DIR:~-1%"=="\" set "SCRIPT_DIR=%SCRIPT_DIR:~0,-1%"
set "WRAPPER_DIR=%SCRIPT_DIR%\.mvn\wrapper\"
set "WRAPPER_JAR=%WRAPPER_DIR%maven-wrapper.jar"
set "WRAPPER_PROPERTIES=%WRAPPER_DIR%maven-wrapper.properties"

rem Read wrapper URL and checksum from properties
for /f "tokens=2 delims==" %%A in ('findstr "^wrapperUrl=" "%WRAPPER_PROPERTIES%"') do set "WRAPPER_URL=%%A"
for /f "tokens=2 delims==" %%A in ('findstr "^wrapperSha256Sum=" "%WRAPPER_PROPERTIES%"') do set "WRAPPER_SHA256=%%A"

if not defined WRAPPER_URL (
    echo Error: wrapperUrl not found in maven-wrapper.properties
    exit /b 1
)
if not defined WRAPPER_SHA256 (
    echo Error: wrapperSha256Sum not found in maven-wrapper.properties
    exit /b 1
)

rem Check if wrapper jar exists, download if not
if not exist "%WRAPPER_JAR%" (
    echo Downloading Maven Wrapper...
    powershell -Command "Invoke-WebRequest -Uri '%WRAPPER_URL%' -OutFile '%WRAPPER_JAR%'"
    if errorlevel 1 (
        echo Error: Failed to download Maven Wrapper
        exit /b 1
    )
)

rem Verify wrapper JAR checksum on EVERY run (not just after download)
powershell -Command "$actual = (Get-FileHash -Algorithm SHA256 '%WRAPPER_JAR%').Hash.ToLower(); $expected = '%WRAPPER_SHA256%'; if ($actual -ne $expected) { Write-Error 'Wrapper JAR checksum mismatch'; exit 1 }"
if errorlevel 1 (
    echo Error: Maven Wrapper JAR checksum mismatch
    echo Expected: %WRAPPER_SHA256%
    powershell -Command "$actual = (Get-FileHash -Algorithm SHA256 '%WRAPPER_JAR%').Hash.ToLower(); Write-Host Actual: $actual"
    del "%WRAPPER_JAR%" 2>nul
    exit /b 1
)

rem Find Java
if defined JAVA_HOME (
    set "JAVA_EXE=%JAVA_HOME%\bin\java.exe"
) else (
    where java >nul 2>&1
    if %errorlevel% equ 0 (
        set "JAVA_EXE=java"
    ) else (
        echo Error: Java not found. Set JAVA_HOME or add java to PATH.
        exit /b 1
    )
)

rem Execute Maven Wrapper
rem Maven Wrapper will verify distribution checksum using distributionSha256Sum property
"%JAVA_EXE%" -Dmaven.multiModuleProjectDirectory="%SCRIPT_DIR%" -Dmaven.home="%SCRIPT_DIR%.mvn\wrapper" -classpath "%WRAPPER_JAR%" org.apache.maven.wrapper.MavenWrapperMain %*
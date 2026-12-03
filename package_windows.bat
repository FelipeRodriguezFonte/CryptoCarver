@echo off
setlocal

set APP_NAME=CryptoCarver
set MAIN_CLASS=com.cryptocarver.Launcher
set ICON_PATH=src\main\resources\icons\app-icon.ico
set INPUT_DIR=target
if "%PACKAGE_OUTPUT_DIR%"=="" (set OUTPUT_DIR=dist) else (set OUTPUT_DIR=%PACKAGE_OUTPUT_DIR%)
if "%PACKAGE_TYPE%"=="" set PACKAGE_TYPE=app-image

echo ==========================================
echo   Building CryptoCarver (Windows)
echo ==========================================

REM Check if jpackage is in PATH
where jpackage >nul 2>nul
if %errorlevel% neq 0 (
    echo Error: jpackage not found in PATH.
    echo Please ensure you have JDK 17+ installed and added to your PATH.
    goto :error
)

for /f "tokens=1" %%i in ('jpackage --version') do set JAVA_VERSION=%%i
for /f "tokens=1 delims=." %%i in ("%JAVA_VERSION%") do set JAVA_MAJOR=%%i
if %JAVA_MAJOR% LSS 17 (
    echo Error: Detected JDK version %JAVA_VERSION%, but JDK 17 or higher is required.
    echo Please install JDK 17+ and add it to your PATH.
    goto :error
)

REM 1. Build with Maven
echo [1/3] Building project with Maven...
echo Warning: This script performs a clean build. Do not run it concurrently with an active development instance.
where mvn.cmd >nul 2>nul
if %errorlevel% neq 0 (
    echo Error: Maven 3.8 or newer was not found in PATH.
    goto :error
)
REM Build identity from the git CLI, which understands linked worktrees; the
REM git-commit-id plugin would record the main checkout's HEAD from a worktree.
set "GIT_BUILD_ARGS="
set "GIT_COMMIT="
set "GIT_DIRTY=false"
for /f "delims=" %%c in ('git rev-parse --short^=8 HEAD 2^>nul') do set "GIT_COMMIT=%%c"
for /f "delims=" %%d in ('git status --porcelain --untracked-files^=no 2^>nul') do set "GIT_DIRTY=true"
if defined GIT_COMMIT set "GIT_BUILD_ARGS=-Dmaven.gitcommitid.skip=true -Dgit.commit.id.abbrev=%GIT_COMMIT% -Dgit.dirty=%GIT_DIRTY%"
call mvn clean package -DskipTests %GIT_BUILD_ARGS%
if %errorlevel% neq 0 (
    echo Error: Maven build failed.
    goto :error
)

REM A clean package produces one shaded cryptocarver-*.jar. Read its version
REM from the filename and keep Maven diagnostics out of the jpackage arguments.
set "MAIN_JAR="
for %%F in ("%INPUT_DIR%\cryptocarver-*.jar") do (
    if exist "%%~fF" (
        if defined MAIN_JAR (
            echo Error: Multiple CryptoCarver JARs found in %INPUT_DIR%.
            goto :error
        )
        set "MAIN_JAR=%%~nxF"
    )
)
if not defined MAIN_JAR (
    echo Error: No CryptoCarver JAR found in %INPUT_DIR%.
    goto :error
)
for /f "tokens=1,* delims=-" %%A in ("%MAIN_JAR%") do set "APP_VERSION=%%~nB"

REM 2. Run jpackage
echo [2/3] Creating Windows %PACKAGE_TYPE% package...
REM --type app-image creates a directory containing the exe.
REM Set PACKAGE_TYPE=exe or PACKAGE_TYPE=msi for installers (requires WiX Toolset).
set ICON_ARGS=
if exist "%ICON_PATH%" set ICON_ARGS=--icon "%ICON_PATH%"

jpackage ^
  --name "%APP_NAME%" ^
  --app-version "%APP_VERSION%" ^
  --input "%INPUT_DIR%" ^
  --main-jar "%MAIN_JAR%" ^
  --main-class "%MAIN_CLASS%" ^
  --type "%PACKAGE_TYPE%" ^
  %ICON_ARGS% ^
  --dest "%OUTPUT_DIR%" ^
  --java-options "-Xmx512m" ^
  --verbose

if %errorlevel% neq 0 (
    echo Error: jpackage execution failed.
    goto :error
)

echo.
echo SUCCESS! Application built in %OUTPUT_DIR%\%APP_NAME%
echo You can run it from: %OUTPUT_DIR%\%APP_NAME%\%APP_NAME%.exe
goto :end

:error
echo.
echo FAILED. Please check the logs above.
exit /b 1

:end
endlocal

@echo off
chcp 65001 >nul
setlocal EnableDelayedExpansion

:: ============================================
:: AI Customer Service - Windows Startup Script
:: ============================================

set "SERVICE_NAME=ai-customer-service"
set "JAR_NAME=ai-customer-service.jar"
set "MAIN_CLASS=com.ecommerce.aics.AiCustomerServiceApplication"
set "SCRIPT_DIR=%~dp0"
set "PROJECT_DIR=%SCRIPT_DIR%spring-boot-service"

:: Default JVM options
set "JVM_OPTS=-Xms512m -Xmx1024m -XX:+UseG1GC -XX:MaxGCPauseMillis=200"
set "JVM_OPTS=%JVM_OPTS% -XX:+HeapDumpOnOutOfMemoryError -XX:HeapDumpPath=logs/heapdump.hprof"
set "JVM_OPTS=%JVM_OPTS% -Dfile.encoding=UTF-8"

:: Spring profiles
set "SPRING_PROFILES=dev"
if not "%1"=="" set "SPRING_PROFILES=%1"

:: AWS configuration (set these environment variables before running)
if "%AWS_REGION%"=="" set "AWS_REGION=us-east-1"
if "%SAGEMAKER_ENDPOINT_CONTROL%"=="" set "SAGEMAKER_ENDPOINT_CONTROL=ai-cs-model-control"
if "%SAGEMAKER_ENDPOINT_TREATMENT%"=="" set "SAGEMAKER_ENDPOINT_TREATMENT=ai-cs-model-treatment"

echo.
echo ==========================================
echo    %SERVICE_NAME%
echo ==========================================
echo.
echo [INFO] Profile: %SPRING_PROFILES%
echo [INFO] AWS Region: %AWS_REGION%
echo [INFO] SageMaker Endpoint (Control): %SAGEMAKER_ENDPOINT_CONTROL%
echo [INFO] SageMaker Endpoint (Treatment): %SAGEMAKER_ENDPOINT_TREATMENT%
echo.

:: Check Java version
java -version >nul 2>&1
if errorlevel 1 (
    echo [ERROR] Java is not installed or not in PATH
    echo [ERROR] Please install JDK 21 or later
    exit /b 1
)

for /f tokens^=2-5^ delims^=.-_+^" %%j in ('java -fullversion 2^>^&1') do set "JAVA_VERSION=%%j"
if %JAVA_VERSION% LSS 21 (
    echo [ERROR] Java version %JAVA_VERSION% is not supported
    echo [ERROR] Please install JDK 21 or later
    exit /b 1
)
echo [INFO] Java version: %JAVA_VERSION%

:: Create logs directory
if not exist "%PROJECT_DIR%\logs" mkdir "%PROJECT_DIR%\logs"

:: Change to project directory
cd /d "%PROJECT_DIR%"

:: Check if JAR exists, if not build it
if not exist "target\%JAR_NAME%" (
    echo [INFO] JAR not found, building project...
    call mvnw.cmd clean package -DskipTests -q
    if errorlevel 1 (
        echo [ERROR] Build failed
        exit /b 1
    )
    echo [INFO] Build completed
)

:: Find the JAR file
set "JAR_PATH="
for %%f in (target\*.jar) do (
    echo %%f | findstr /i "SNAPSHOT" >nul
    if not errorlevel 1 set "JAR_PATH=%%f"
)
if "%JAR_PATH%"=="" (
    for %%f in (target\*.jar) do set "JAR_PATH=%%f"
)

if "%JAR_PATH%"=="" (
    echo [ERROR] No JAR file found in target directory
    exit /b 1
)

echo [INFO] Starting %SERVICE_NAME%...
echo [INFO] JAR: %JAR_PATH%
echo [INFO] JVM Options: %JVM_OPTS%
echo.

:: Start the application
java %JVM_OPTS% ^
    -Dspring.profiles.active=%SPRING_PROFILES% ^
    -Daws.region=%AWS_REGION% ^
    -Dsagemaker.endpoint.control=%SAGEMAKER_ENDPOINT_CONTROL% ^
    -Dsagemaker.endpoint.treatment=%SAGEMAKER_ENDPOINT_TREATMENT% ^
    -jar "%JAR_PATH%"

if errorlevel 1 (
    echo.
    echo [ERROR] Application exited with error code %errorlevel%
    exit /b %errorlevel%
)

endlocal

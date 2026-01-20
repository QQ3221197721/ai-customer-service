@echo off
@REM Maven Wrapper script for Windows
@REM Licensed to the Apache Software Foundation (ASF)

@setlocal

set MAVEN_PROJECTBASEDIR=%~dp0
set WRAPPER_JAR=%MAVEN_PROJECTBASEDIR%.mvn\wrapper\maven-wrapper.jar
set WRAPPER_PROPERTIES=%MAVEN_PROJECTBASEDIR%.mvn\wrapper\maven-wrapper.properties
set WRAPPER_URL=https://repo.maven.apache.org/maven2/org/apache/maven/wrapper/maven-wrapper/3.2.0/maven-wrapper-3.2.0.jar

@REM Find java.exe
if defined JAVA_HOME goto findJavaFromJavaHome

set JAVA_EXE=java.exe
%JAVA_EXE% -version >NUL 2>&1
if %ERRORLEVEL% equ 0 goto checkWrapperJar

echo Error: JAVA_HOME is not set and no 'java' command could be found.
goto error

:findJavaFromJavaHome
set JAVA_HOME=%JAVA_HOME:"=%
set JAVA_EXE=%JAVA_HOME%\bin\java.exe

if exist "%JAVA_EXE%" goto checkWrapperJar

echo Error: JAVA_HOME is set to an invalid directory: %JAVA_HOME%
goto error

:checkWrapperJar
if exist "%WRAPPER_JAR%" goto runWrapper

echo Downloading Maven Wrapper...
if not exist "%MAVEN_PROJECTBASEDIR%.mvn\wrapper" mkdir "%MAVEN_PROJECTBASEDIR%.mvn\wrapper"

@REM Try PowerShell download
powershell -Command "& { [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; Invoke-WebRequest -Uri '%WRAPPER_URL%' -OutFile '%WRAPPER_JAR%' }" >NUL 2>&1
if exist "%WRAPPER_JAR%" goto runWrapper

@REM Try curl
curl -fsSL -o "%WRAPPER_JAR%" "%WRAPPER_URL%" >NUL 2>&1
if exist "%WRAPPER_JAR%" goto runWrapper

echo Error: Could not download maven-wrapper.jar
goto error

:runWrapper
"%JAVA_EXE%" ^
  -Dmaven.multiModuleProjectDirectory="%MAVEN_PROJECTBASEDIR%" ^
  -jar "%WRAPPER_JAR%" %*
if ERRORLEVEL 1 goto error
goto end

:error
set ERROR_CODE=1

:end
@endlocal & set ERROR_CODE=%ERROR_CODE%
exit /B %ERROR_CODE%

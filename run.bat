@echo off
setlocal DisableDelayedExpansion
pushd "%~dp0" || exit /b 1

set "APP="
if exist "FindBack.jar" set "APP=FindBack.jar"
if not defined APP (
    for /f "delims=" %%F in ('dir /b /a-d /o-d "target\findback-*.jar" 2^>nul') do if not defined APP set "APP=target\%%F"
)
if not defined APP (
    echo FindBack JAR was not found. Run mvn clean verify or extract the complete release ZIP.
    popd
    exit /b 1
)

set "JAVA_CMD=java.exe"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA_CMD=%JAVA_HOME%\bin\java.exe"
if not exist "data\.tmp\." mkdir "data\.tmp"
if not exist "data\.tmp\." (
    echo Cannot create the local data directory. Extract FindBack to a writable folder.
    popd
    exit /b 1
)
"%JAVA_CMD%" "-Djava.io.tmpdir=%CD%\data\.tmp" -jar "%APP%" %*
set "EXIT_CODE=%ERRORLEVEL%"
if not "%EXIT_CODE%"=="0" echo FindBack exited with code %EXIT_CODE%. Check Java 17 or newer and the release lib folder.
popd
exit /b %EXIT_CODE%

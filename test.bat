@echo off
rem Runs the LUCID test suite (plain Java, headless, deterministic).
setlocal
cd /d "%~dp0"

if not exist out\test-classes (
    call build.bat
    if errorlevel 1 exit /b 1
)

java -cp "out\classes;out\test-classes" lucid.tests.LucidTests
endlocal & exit /b %errorlevel%

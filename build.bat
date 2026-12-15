@echo off
rem LUCID build script - compiles the engine and the tests with the JDK only,
rem then packages lucid.jar. No external tools or libraries are used.
setlocal
cd /d "%~dp0"

where javac >nul 2>nul
if errorlevel 1 (
    echo [lucid] javac was not found. Install a JDK 17 or newer and put it on PATH.
    exit /b 1
)

if exist out rmdir /s /q out
mkdir out\classes
mkdir out\test-classes

echo [lucid] compiling engine...
dir /s /b src\*.java > out\sources.txt
javac --release 17 -encoding UTF-8 -Xlint:all -d out\classes @out\sources.txt
if errorlevel 1 (
    echo [lucid] engine compilation failed.
    exit /b 1
)

echo [lucid] compiling tests...
dir /s /b tests\*.java > out\test-sources.txt
javac --release 17 -encoding UTF-8 -cp out\classes -d out\test-classes @out\test-sources.txt
if errorlevel 1 (
    echo [lucid] test compilation failed.
    exit /b 1
)

echo [lucid] packaging lucid.jar...
jar --create --file lucid.jar --main-class lucid.Main -C out\classes .
if errorlevel 1 (
    echo [lucid] packaging failed.
    exit /b 1
)

echo [lucid] build complete.  run.bat starts LUCID, test.bat runs the tests.
endlocal

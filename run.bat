@echo off
rem LUCID launcher. Any arguments are passed through, for example:
rem     run.bat --seed 829104
rem     run.bat --skip-intro --size 140x42
rem     run.bat --ascii --color none
setlocal
cd /d "%~dp0"

if not exist lucid.jar (
    call build.bat
    if errorlevel 1 exit /b 1
)

rem Remember the console code page, switch to UTF-8 for the block characters,
rem and put it back afterwards.
for /f "tokens=2 delims=:." %%a in ('chcp') do set "LUCID_OLD_CP=%%a"
chcp 65001 >nul

java -jar lucid.jar %*
set "LUCID_EXIT=%errorlevel%"

if defined LUCID_OLD_CP chcp %LUCID_OLD_CP% >nul
endlocal & exit /b %LUCID_EXIT%

@echo off
setlocal
for %%J in (javac.exe) do set "COMPILER=%%~$PATH:J"
if defined COMPILER for %%J in ("%COMPILER%") do if exist "%%~dpJjavaw.exe" (
    start "" "%%~dpJjavaw.exe" -jar "%~dp0meowtu.jar"
    exit /b
)
java -jar "%~dp0meowtu.jar"
if errorlevel 1 pause

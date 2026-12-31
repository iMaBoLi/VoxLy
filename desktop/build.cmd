@echo off
rem Needs JDK 17+ and Rust (MSVC). Output: desktop\build\compose\binaries\main\exe
cd /d "%~dp0"
call ..\gradlew.bat -p . packageExe
pause

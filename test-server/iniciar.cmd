@echo off
cd /d "%~dp0server"
start "Bots" /d "%~dp0bots" cmd /k node index.js
"%USERPROFILE%\.jdks\temurin25\jdk-25.0.5.1+2\bin\java.exe" -Xmx3G -jar paper.jar nogui
taskkill /fi "WINDOWTITLE eq Bots*" >nul

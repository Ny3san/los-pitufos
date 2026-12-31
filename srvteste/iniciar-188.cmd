@echo off
cd /d "%~dp0server-188"
"%USERPROFILE%\.jdks\temurin25\jdk-25.0.5.1+2\bin\java.exe" --add-opens java.base/java.lang=ALL-UNNAMED --add-opens java.base/java.lang.reflect=ALL-UNNAMED -Xmx1G -jar paper.jar nogui

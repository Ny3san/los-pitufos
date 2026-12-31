@echo off
echo 1. Servidor 26.2 com bots (localhost:25565)
echo 2. Servidor 1.8.8 com ThotPatrol (localhost:25566)
echo 3. Servidor 1.20.4 (localhost:25567)
choice /c 123 /n /m "Qual? "
if errorlevel 3 (call "%~dp0iniciar-1204.cmd") else if errorlevel 2 (call "%~dp0iniciar-188.cmd") else (call "%~dp0iniciar.cmd")
pause

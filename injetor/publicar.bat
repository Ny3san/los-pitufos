@echo off
rem Sends dist\pitufos.dll and dist\injector.exe to the GitHub release "dll", where every injector finds them by itself
rem (cloudflare/download.js), then has GitHub build pitufos-linux from that DLL and add it (.github/workflows/linux.yml).
rem Players download from <Worker>/download/injector.exe or /download/pitufos-linux once; later builds reach them alone.
cd /d "%~dp0"
gh release view dll >nul 2>&1 || gh release create dll --target release --title "DLL" --notes "The newest build. The injectors download it by themselves." || exit /b 1
gh release upload dll dist\pitufos.dll dist\injector.exe --clobber || exit /b 1
gh workflow run linux --ref release || exit /b 1
echo Done: the injectors take it at their next start; pitufos-linux follows when the workflow "linux" passes.

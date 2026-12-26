@echo off
chcp 65001 >nul
if not exist "%~dp0instalar.ps1" (
  echo Extraia o ZIP inteiro antes de abrir este arquivo.
  pause
  exit /b 1
)
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0instalar.ps1" %*
pause

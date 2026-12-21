@echo off
rem AML installed manager
setlocal
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -ExecutionPolicy Bypass -File "%~dp0AML\AML.ps1" -Game "%~dp0." %*
if errorlevel 1 (
  if "%~1"=="" pause
  exit /b 1
)

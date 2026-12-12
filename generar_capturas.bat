@echo off
rem Abre una consola, levanta el sistema y genera las capturas en la carpeta "capturas"
start "Biblioteca Digital - pruebas" conhost.exe powershell.exe -NoProfile -ExecutionPolicy Bypass -NoExit -File "%~dp0capturas\generar_capturas.ps1"

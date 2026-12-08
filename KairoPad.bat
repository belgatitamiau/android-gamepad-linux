@echo off
title KairoPad
rem Windows launcher. Runs server\start.ps1 with the execution policy
rem bypassed for this process only, then keeps the window open on errors.
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0server\start.ps1" %*
if errorlevel 1 pause

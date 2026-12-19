@echo off
rem Abre o Habbo Companion (versao de teste) como administrador: ele edita o arquivo hosts, como o G-Earth.
powershell -NoProfile -Command "Start-Process powershell -Verb RunAs -WindowStyle Hidden -ArgumentList '-NoProfile -ExecutionPolicy Bypass -File %~dp0run-companion.ps1'"

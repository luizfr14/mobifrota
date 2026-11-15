@echo off
rem Sobe a tela (Vite) em http://localhost:5173
cd /d "%~dp0frontend"
if not exist "node_modules" (
  echo Instalando dependencias pela primeira vez...
  call npm install
)
call npm run dev
pause

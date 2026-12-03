@echo off
rem Sobe o backend com o Java 21 sem alterar o Java padrao do computador.
rem Segredos (chave HERE etc.) ficam em config\application.properties, nao aqui.
cd /d "%~dp0"
set "JAVA_HOME="
for /d %%D in ("C:\Program Files\Eclipse Adoptium\jdk-21*") do set "JAVA_HOME=%%D"
if not defined JAVA_HOME (
  echo Java 21 nao encontrado em "C:\Program Files\Eclipse Adoptium". Instale o Temurin 21.
  pause
  exit /b 1
)
if not exist "config\application.properties" (
  echo Falta o arquivo config\application.properties.
  echo Copie config\application.properties.example para config\application.properties e preencha.
  pause
  exit /b 1
)
echo Usando %JAVA_HOME%
echo Iniciando backend... aguarde a linha "Started LogisticaApplication".
rem "clean" apaga a compilacao anterior: evita subir arquivos antigos (ex.: migracao removida do projeto).
call mvnw.cmd clean spring-boot:run
pause

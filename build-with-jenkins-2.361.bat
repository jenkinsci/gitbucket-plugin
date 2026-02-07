@echo off
REM Build the gitbucket plugin using Jenkins baseline 2.361 without editing pom.xml
REM This runs Maven with a system property that overrides the pom property <jenkins.version>
cd /d "%~dp0"
echo Building gitbucket-plugin with jenkins.version=2.361 ...
mvn -Djenkins.version=2.361 -DskipTests package -e
if %ERRORLEVEL% EQU 0 (
  echo Build succeeded.
  dir target\gitbucket.hpi
) else (
  echo Build failed with exit code %ERRORLEVEL%.
)
pause

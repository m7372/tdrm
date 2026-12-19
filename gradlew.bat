@echo off
where gradle >nul 2>nul
if %errorlevel%==0 (gradle -p "%~dp0" %*) else (echo Install Gradle 8.9 or use gradlew on a connected machine. & exit /b 1)

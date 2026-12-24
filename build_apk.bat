@echo off
rem Builds the release APK and copies it to the repository root.
cd /d "%~dp0"
call gradlew.bat assembleRelease
if errorlevel 1 (
    echo La compilacion ha fallado. Comprueba que el JDK y el Android SDK esten instalados.
    pause
    exit /b 1
)
copy /Y "app\build\outputs\apk\release\app-release.apk" "musicbox.apk" >nul
echo APK generado en %CD%\musicbox.apk
pause

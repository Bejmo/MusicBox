@echo off
TITLE MusicBox APK Compiler
COLOR 0B

echo ============================================================
echo   MUSICBOX: COMPILADOR DE APK PARA ANDROID
echo ============================================================
echo.

:: 1. Compilar Frontend Web (Vite + TypeScript)
echo [1/3] Compilando la interfaz Web de React...
cd frontend
call npm run build
if %errorlevel% neq 0 (
    echo [ERROR] La compilacion del frontend ha fallado.
    pause
    exit /b 1
)

:: 2. Sincronizar assets con Capacitor
echo.
echo [2/3] Sincronizando codigo Web con Capacitor Android...
call npx cap sync android
if %errorlevel% neq 0 (
    echo [ERROR] La sincronizacion de Capacitor ha fallado.
    pause
    exit /b 1
)

:: 3. Compilar APK en Android Gradle
echo.
echo [3/3] Compilando el archivo APK con Gradle (Debug)...
cd android
call .\gradlew.bat assembleDebug
if %errorlevel% neq 0 (
    echo [ERROR] La compilacion del APK ha fallado. Verifica que Android SDK y JDK esten instalados.
    pause
    exit /b 1
)

cd ..\..

:: 4. Copiar APK a la raiz del proyecto para acceso rapido
if exist "frontend\android\app\build\outputs\apk\debug\app-debug.apk" (
    copy /Y "frontend\android\app\build\outputs\apk\debug\app-debug.apk" "MusicBox-debug.apk" >nul
    echo.
    echo ============================================================
    echo   ¡COMPILACIÓN COMPLETADA CON ÉXITO! 🎉
    echo   APK generado en:
    echo   %CD%\MusicBox-debug.apk
    echo ============================================================
) else (
    echo [ALERTA] No se encontro el APK generado en la ruta esperada.
)

echo.
pause

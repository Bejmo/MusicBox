#!/usr/bin/env bash
set -e

echo "============================================================"
echo "  MUSICBOX: COMPILADOR DE APK PARA ANDROID"
echo "============================================================"
echo ""

echo "[1/3] Compilando la interfaz Web de React..."
cd frontend
npm run build

echo ""
echo "[2/3] Sincronizando código Web con Capacitor Android..."
npx cap sync android

echo ""
echo "[3/3] Compilando el archivo APK con Gradle (Debug)..."
cd android
chmod +x gradlew
./gradlew assembleDebug

cd ../..

if [ -f "frontend/android/app/build/outputs/apk/debug/app-debug.apk" ]; then
    cp "frontend/android/app/build/outputs/apk/debug/app-debug.apk" "MusicBox-debug.apk"
    echo ""
    echo "============================================================"
    echo "  ¡COMPILACIÓN COMPLETADA CON ÉXITO! 🎉"
    echo "  APK generado en:"
    echo "  $(pwd)/MusicBox-debug.apk"
    echo "============================================================"
else
    echo "[ALERTA] No se encontró el APK generado."
fi

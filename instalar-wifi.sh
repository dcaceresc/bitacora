#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
adb="${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools/adb"

uso() {
    cat <<'AYUDA'
Uso: ./instalar-wifi.sh [opción]
  Sin opciones       Elige un teléfono, vincula uno nuevo o conecta uno ya vinculado.
  --vincular         Vincula un teléfono nuevo y le instala Bitácora.
  --conectar         Solicita la dirección de un teléfono ya vinculado.
  --conectar IP:puerto [IP:puerto ...]
                     Conecta y actualiza solo los teléfonos indicados.
  --listar           Muestra los dispositivos ADB y su estado sin compilar.
  --todos            Actualiza todos los teléfonos conectados por Wi-Fi.
AYUDA
}

case "${1:-}" in
    --ayuda|-h|--help) uso; exit 0 ;;
    --conectar) ;;
    --listar|--todos|--vincular|"") if (( $# > 1 )); then uso >&2; exit 1; fi ;;
    *) uso >&2; exit 1 ;;
esac
[[ -x "$adb" ]] || { echo "No se encontró ADB en $adb." >&2; exit 1; }
if [[ ${1:-} == --listar ]]; then exec "$adb" devices -l; fi

destinos=()
fallos=0
agregar_destino() {
    local direccion=$1 existente
    for existente in "${destinos[@]}"; do
        if [[ $existente == "$direccion" ]]; then return 0; fi
    done
    destinos+=("$direccion")
}

conectar() {
    local direccion=${1:-}
    if [[ -z $direccion ]]; then
        echo "Usa la IP y el puerto de la pantalla principal de Depuración inalámbrica."
        read -rp "IP:puerto de conexión: " direccion || return 1
    fi
    if [[ ! $direccion =~ ^[^[:space:]-][^[:space:]]*:[0-9]+$ ]]; then
        echo "Dirección inválida. Usa IP:puerto." >&2
        return 1
    fi
    if ! "$adb" connect "$direccion" || [[ $("$adb" -s "$direccion" get-state 2>/dev/null) != device ]]; then
        echo "Sin conexión con $direccion. Revisa la red y el puerto actual." >&2
        return 1
    fi
    agregar_destino "$direccion"
}

vincular() {
    local pair
    echo "En el teléfono nuevo abre Depuración inalámbrica y elige Vincular dispositivo con código."
    read -rp "IP:puerto de vinculación: " pair
    "$adb" pair "$pair"
    conectar
}

case "${1:-}" in
    --vincular) vincular ;;
    --conectar)
        shift
        if (( $# == 0 )); then conectar; fi
        for direccion in "$@"; do
            conectar "$direccion" || ((++fallos))
        done
        ;;
    ""|--todos)
        lista=$("$adb" devices)
        mapfile -t telefonos < <(awk '$2 == "device" && ($1 ~ /:[0-9]+$/ || $1 ~ /_adb-tls-connect/) {print $1}' <<< "$lista")
        if [[ ${1:-} == --todos ]]; then
            if (( ${#telefonos[@]} == 0 )); then
                echo "No hay teléfonos conectados por Wi-Fi. Usa --conectar o --vincular." >&2
                exit 1
            fi
            destinos=("${telefonos[@]}")
        else
            nuevo="Vincular otro teléfono"
            conocido="Conectar un teléfono ya vinculado"
            todos="Todos los conectados por Wi-Fi"
            opciones=("${telefonos[@]}")
            if (( ${#telefonos[@]} > 1 )); then opciones+=("$todos"); fi
            opciones+=("$nuevo" "$conocido" "Salir")
            PS3="Elige una opción: "
            select opcion in "${opciones[@]}"; do
                case "$opcion" in
                    "") continue ;;
                    "$nuevo") vincular ;;
                    "$conocido") conectar ;;
                    "$todos") destinos=("${telefonos[@]}") ;;
                    "Salir") exit 0 ;;
                    *) agregar_destino "$opcion" ;;
                esac
                break
            done
        fi
        ;;
esac
(( ${#destinos[@]} > 0 )) || exit 1

apk=app/build/manual/bitacora-debug.apk
gradle_apk=app/build/outputs/apk/debug/app-debug.apk
if [[ -f local.properties ]] && grep -Eq '^BITACORA_GOOGLE_WEB_ID=[^[:space:]]+' local.properties; then
    echo "Compilando Bitácora con inicio de sesión de Google…"
    jdk=""
    for candidate in "${JAVA_HOME:-}" "$HOME/.local/share/mise/installs/java/temurin-21" \
                     "$HOME"/.jdks/*-21* /usr/lib/jvm/*21* /opt/android-studio/jbr; do
        if [[ -n "$candidate" && -x "$candidate/bin/javac" && -r "$candidate/release" ]] &&
                grep -Eq '^JAVA_VERSION="21([."]|$)' "$candidate/release"; then
            jdk="$candidate"
            break
        fi
    done
    if [[ -z "$jdk" ]]; then
        echo "Configura JAVA_HOME con un JDK 21 para compilar Bitácora." >&2
        exit 1
    fi
    export JAVA_HOME="$jdk"
    export PATH="$JAVA_HOME/bin:$PATH"
    echo "Gradle usará JDK 21 en $JAVA_HOME"
    ./gradlew "-Dorg.gradle.java.home=$JAVA_HOME" :app:testDebugUnitTest :app:assembleDebug
    apk=$gradle_apk
elif [[ "$gradle_apk" -nt "$apk" ]]; then
    apk=$gradle_apk
fi
[[ -f "$apk" ]] || { echo "Falta el APK de Bitácora." >&2; exit 1; }

actualizados=0
for device in "${destinos[@]}"; do
    echo "Instalando Bitácora en $device…"
    if ! "$adb" -s "$device" install -r "$apk"; then
        echo "Falló la instalación en $device." >&2
        ((++fallos))
    elif ! "$adb" -s "$device" shell am start -n com.dccstudio.bitacora/.MainActivity; then
        echo "Bitácora instalada en $device, pero no se pudo abrir." >&2
        ((++fallos))
    else
        ((++actualizados))
    fi
done
echo "Instalación y apertura correctas en $actualizados teléfono(s). Fallos: $fallos."
(( fallos == 0 ))

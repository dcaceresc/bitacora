# Bitácora

Conecta ambos teléfonos a la misma red. El dueño muestra el ID del hogar y el código de acceso. El integrante elige **Unirme a un hogar** y escribe ambos datos. Mantén abierta la aplicación en el teléfono del dueño.

En modo Wi-Fi local, con Bitácora abierta, cada invitado consulta al dueño cada ocho segundos. En segundo plano se programa una consulta periódica de 15 minutos que Android puede aplazar. La casa debe estar abierta en el teléfono del dueño y ambos deben poder comunicarse por Wi-Fi. Los avisos ya descargados funcionan sin conexión.

## Cambio de paquete

Android instala `com.dccstudio.bitacora` como una aplicación independiente. La casa, las tareas y las invitaciones de la aplicación anterior no se transfieren automáticamente. Conserva la instalación anterior mientras necesites consultar sus datos. En la nueva aplicación, crea la casa y comparte los nuevos datos de acceso.

## Avisos con vibración

Cada tarea pendiente del hogar activo avisa en el teléfono de la persona asignada cinco minutos antes y al vencer. Si llega durante los últimos cinco minutos, el primer aviso se muestra al recibirla. Completarla cancela los avisos pendientes de esa fecha. Las repeticiones conservan sus propios avisos.

Permite las notificaciones. En Android 12 o superior, autoriza **Alarmas y recordatorios**.

Puedes cerrar Bitácora desde aplicaciones recientes. Los avisos se programan localmente y se restauran al reiniciar el dispositivo. Si usas **Forzar detención**, vuelve a abrir la aplicación. Android puede demorar avisos próximos entre sí en reposo profundo. El modo No molestar y los ajustes del teléfono pueden silenciar la vibración.

## Desarrollo

Abre la raíz en Android Studio con JDK 21 y Android SDK 36 o ejecuta lo siguiente con `ANDROID_HOME` y `JAVA_HOME` configurados.

```sh
./gradlew testDebugUnitTest assembleDebug
```

El APK de Gradle se genera en `app/build/outputs/apk/debug/app-debug.apk`. La firma de depuración debe coincidir para actualizar una instalación existente.

# Bitácora

Aplicación Android en español para repartir tareas en una casa. Funciona en una red Wi-Fi doméstica con IPv4 privada. El teléfono del dueño guarda la casa. No hace falta una computadora encendida ni una cuenta de Google.

## Prueba con dos teléfonos

1. Instala el mismo APK en ambos teléfonos con Android 8 o superior, conéctalos a la misma Wi-Fi y permite las notificaciones. La red debe permitir conexiones entre dispositivos por TCP 42371.
2. En el primer teléfono elige **Crear una casa**. Escribe el nombre de la casa y el tuyo. Pulsa **Invitar integrante**, indica su nombre y envíale la invitación en privado. Vuelve a Bitácora y déjala en primer plano.
3. En el segundo teléfono pulsa **Tengo una invitación** y pega el texto completo. La invitación da acceso a las tareas de esa persona. Guárdala como una contraseña.
4. En el primer teléfono pulsa **Asignar tarea**, elige a la persona y fija una hora futura. En el segundo pulsa **Sincronizar ahora** antes de esa hora.
5. Desconecta el segundo teléfono de la Wi-Fi. El aviso se programa localmente para la hora indicada. Android puede retrasarlo por ahorro de batería. Marca la tarea como hecha.
6. Reconecta el segundo teléfono. Con el dueño en Bitácora, pulsa **Sincronizar ahora** en el segundo teléfono. La tarea debería pasar a **Hechas** en ambos.

Al abrir Bitácora, el integrante también intenta sincronizar. Si cambia la IP del dueño, pulsa **Reconectar Wi-Fi** y **Reenviar invitación** en su teléfono. En el otro usa **Actualizar invitación**. Las redes de invitados con aislamiento y algunas VPN pueden impedir la conexión.

## Límites de esta versión

Cada instalación corresponde a una casa y una persona. La invitación es reutilizable y no se puede revocar desde la aplicación. El nombre lo define el dueño. Las tareas nuevas requieren sincronización antes de poder generar avisos. El dueño debe conservar los datos de la aplicación. Borrarlos o desinstalarla elimina la casa y su clave. No hay respaldo en la nube.

## Cambio de paquete

Android instala `com.dccstudio.bitacora` como una aplicación independiente. La casa, las tareas y las invitaciones de la aplicación anterior no se transfieren automáticamente. Conserva la instalación anterior mientras necesites consultar sus datos. En la nueva aplicación, crea la casa y comparte los nuevos datos de acceso.

## Desarrollo

Abre la raíz en Android Studio con JDK 21 y Android SDK 36 o ejecuta lo siguiente con `ANDROID_HOME` y `JAVA_HOME` configurados.

```sh
./gradlew testDebugUnitTest assembleDebug
```

El APK de Gradle se genera en `app/build/outputs/apk/debug/app-debug.apk`. La firma de depuración debe coincidir para actualizar una instalación existente.

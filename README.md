# Bitácora

Conecta ambos teléfonos a la misma red. El dueño muestra el ID del hogar y el código de acceso. El integrante elige **Unirme a un hogar** y escribe ambos datos. Mantén abierta la aplicación en el teléfono del dueño.

En modo Wi-Fi local, con Bitácora abierta, cada invitado consulta al dueño cada ocho segundos. En segundo plano se programa una consulta periódica de 15 minutos que Android puede aplazar. La casa debe estar abierta en el teléfono del dueño y ambos deben poder comunicarse por Wi-Fi. Los avisos ya descargados funcionan sin conexión.

## Cambio de paquete

Android instala `com.dccstudio.bitacora` como una aplicación independiente. La casa, las tareas y las invitaciones de la aplicación anterior no se transfieren automáticamente. Conserva la instalación anterior mientras necesites consultar sus datos. En la nueva aplicación, crea la casa y comparte los nuevos datos de acceso.

## Avisos con vibración

Cada tarea pendiente del hogar activo avisa en el teléfono de la persona asignada cinco minutos antes y al vencer. Si llega durante los últimos cinco minutos, el primer aviso se muestra al recibirla. Completarla cancela los avisos pendientes de esa fecha. Las repeticiones conservan sus propios avisos.

Permite las notificaciones. En Android 12 o superior, autoriza **Alarmas y recordatorios**.

Puedes cerrar Bitácora desde aplicaciones recientes. Los avisos se programan localmente y se restauran al reiniciar el dispositivo. Si usas **Forzar detención**, vuelve a abrir la aplicación. Android puede demorar avisos próximos entre sí en reposo profundo. El modo No molestar y los ajustes del teléfono pueden silenciar la vibración.

## Navegación del hogar

- **Home** muestra solo las tareas pendientes de hoy en orden de hora.
- **Tareas** agrupa las series recurrentes y las tareas pendientes de una sola vez. Al completar una tarea única, desaparece. Si es recurrente, se muestra su próxima fecha. Tanto el dueño como los invitados pueden crear tareas para sí mismos, para el dueño o para otro integrante. El dueño puede modificar el título, la fecha, la hora y el intervalo. El responsable se mantiene. Cambiar la programación recalcula la serie a partir de la fecha elegida.
- **Calendario** muestra el mes completo y las tareas pendientes del día elegido. Los días anteriores a hoy aparecen atenuados, sin contador y sin posibilidad de seleccionarlos. Un círculo relleno marca la fecha seleccionada y un contorno señala hoy cuando seleccionas otro día. El indicador cuenta solo tareas pendientes y desaparece cuando no queda ninguna. **Hoy** vuelve a la fecha actual. El dueño puede crear una tarea directamente en una fecha seleccionada.

La aplicación conserva el estado necesario para sincronizar los dispositivos sin mostrar un historial de tareas realizadas. En una serie diaria, puedes completar la tarea de hoy antes de la hora del aviso.

## Repetición y actualización automática

Instala el mismo APK en ambos teléfonos. En **Asignar tarea** elige **No se repite**, **Todos los días**, **Cada semana** o **Cada X días** (1 a 3650). En **Cada semana** elige un día de lunes a domingo, por ejemplo **Cada miércoles**. Antes de guardar verás la fecha programada. Si eliges hoy y la hora ya pasó, la primera tarea será la semana siguiente. Se conserva la hora de la zona de la casa al crear la tarea. Al llegar la fecha siguiente, vuelve a quedar pendiente aunque ya se haya completado. Tras varios períodos sin conexión aparece solo la repetición actual.

## Desarrollo

Abre la raíz en Android Studio con JDK 21 y Android SDK 36 o ejecuta lo siguiente con `ANDROID_HOME` y `JAVA_HOME` configurados.

```sh
./gradlew testDebugUnitTest assembleDebug
```

El APK de Gradle se genera en `app/build/outputs/apk/debug/app-debug.apk`. La firma de depuración debe coincidir para actualizar una instalación existente.

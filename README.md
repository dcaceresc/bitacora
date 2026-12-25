# Bitácora

Bitácora reparte las tareas de una casa. Funciona localmente en Android 8 o superior. Los nuevos integrantes se conectan directamente al teléfono del dueño en la misma red local, con perfil local o con Google. Drive permite respaldar cada perfil y conserva la sincronización de enlaces antiguos.

## Inicio y perfiles

Al abrir Bitácora por primera vez, elige **Iniciar sesión con Google** o **Cuentas sin conexión**. Con Google, autoriza Drive para recuperar tu hogar. En un teléfono nuevo se abre el respaldo más reciente y los demás quedan disponibles en **Cambiar hogar**. Si no existen copias, puedes crear un hogar o unirte con su ID y código de acceso. Si la consulta falla, vuelve a intentarlo.

Para trabajar sin internet, crea un perfil con tu nombre en **Cuentas sin conexión**. Cualquier persona con acceso al teléfono puede abrir esos perfiles locales. Las casas locales de la versión anterior están disponibles en este apartado. Los hogares asociados a Google se abren con la cuenta correspondiente.

El botón ☰ permanece en la esquina superior derecha de las pantallas del hogar. Tócalo para abrir el menú con tu foto, nombre y correo. Tócalo otra vez para cerrarlo sin perder lo que estabas escribiendo. Si la foto no está disponible se muestran las iniciales.

- **Mi hogar** muestra el hogar activo. El dueño puede consultar y quitar integrantes.
- **Cuentas sin conexión** permite crear o elegir un perfil local.
- **Invitar / Unirse** muestra al dueño los datos de acceso y permite entrar en otro hogar.
- **Cambiar hogar** permite abrir, crear o eliminar un hogar propio, salir de uno compartido y buscar respaldos en Drive.
- **Configuración** reúne las opciones de apariencia, notificaciones, respaldo y conexión. En **Apariencia** puedes seguir el tema del sistema (opción inicial) o elegir **Claro** u **Oscuro**. La elección se guarda en el dispositivo.
- **Cerrar sesión** vuelve al inicio y conserva los datos de cada perfil.

Solo el hogar activo programa recordatorios y sincroniza. Espera a que Drive confirme el respaldo antes de cambiar de hogar si acabas de hacer cambios.

## Eliminar un hogar o salir de él

En **☰ → Cambiar hogar** revisa el nombre y tu rol. Si el hogar aparece como **Respaldo en Drive**, ábrelo primero para que la aplicación determine tu rol.

- **Eliminar hogar** está disponible para el dueño. Tras confirmar, se eliminan los datos locales y el respaldo privado de ese hogar en su Drive. El hogar deja de sincronizar. La operación no borra a distancia los datos que otros teléfonos ya descargaron.
- **Desvincularme** permite que un integrante salga. Se elimina su copia local y, si existe, su respaldo privado. El hogar de los demás sigue disponible. Al recibir el aviso, el dueño recibe las tareas del integrante y cambia el código de acceso. Si el dueño está desconectado, Android volverá a intentar entregar el aviso en segundo plano. Los cambios pendientes de sincronización pueden perderse.
- Si existe un respaldo privado se necesita acceso a Drive. Ante un error de Drive se conserva el hogar en el teléfono. Al eliminar el último hogar se mantiene el perfil para crear o elegir otro.

## Navegación del hogar

La barra inferior permanece disponible en el hogar y en sus formularios. El gesto o botón de atrás de Android regresa a la pantalla anterior. Al cambiar de pestaña se descartan los cambios sin guardar.

- **Home** muestra solo las tareas pendientes de hoy en orden de hora.
- **Tareas** agrupa las series recurrentes y las tareas pendientes de una sola vez. Al completar una tarea única, desaparece. Si es recurrente, se muestra su próxima fecha. Tanto el dueño como los invitados pueden crear tareas para sí mismos, para el dueño o para otro integrante. El dueño puede modificar el título, la fecha, la hora y el intervalo. El responsable se mantiene. Cambiar la programación recalcula la serie a partir de la fecha elegida.
- **Calendario** muestra el mes completo y las tareas pendientes del día elegido. Los días anteriores a hoy aparecen atenuados, sin contador y sin posibilidad de seleccionarlos. Un círculo relleno marca la fecha seleccionada y un contorno señala hoy cuando seleccionas otro día. El indicador cuenta solo tareas pendientes y desaparece cuando no queda ninguna. **Hoy** vuelve a la fecha actual. El dueño puede crear una tarea directamente en una fecha seleccionada.

La aplicación conserva el estado necesario para sincronizar los dispositivos sin mostrar un historial de tareas realizadas. En una serie diaria, puedes completar la tarea de hoy antes de la hora del aviso.

## Activar Drive

1. En el proyecto que contiene los clientes OAuth de Bitácora, habilita [Google Drive API](https://console.cloud.google.com/apis/library/drive.googleapis.com).
2. En [Acceso a datos](https://console.cloud.google.com/auth/scopes), configura los [permisos de Drive](https://developers.google.com/workspace/drive/api/guides/api-specific-auth) `https://www.googleapis.com/auth/drive.appdata` y `https://www.googleapis.com/auth/drive.file`. Si el proyecto está en pruebas, añade las cuentas del dueño y del invitado en [Público](https://console.cloud.google.com/auth/audience).
3. Instala la versión con Google en ambos teléfonos con `./instalar-wifi.sh`. En cada teléfono, inicia sesión con la cuenta de esa persona y autoriza Drive. Si cancelaste la autorización, pulsa **Dar permiso a Drive**.

## Invitar y unirse con dos datos

1. En el teléfono del dueño, abre **☰ → Invitar / Unirse**. Muestra el **QR de acceso** o comparte en privado el **ID del hogar** y el **Código de acceso**. El QR contiene los mismos datos. Mantén Bitácora abierta con ese hogar activo.
2. En el segundo teléfono, elige **Unirme a un hogar**. Si ya tienes uno, entra en **☰ → Invitar / Unirse → Unirme a otro hogar**. Pulsa **Escanear QR**, permite la cámara, apunta al QR del dueño y pulsa **Unirme** para confirmar. También puedes escribir los dos datos sin usar la cámara. El lector procesa las imágenes en el teléfono. Se admiten minúsculas y los guiones son opcionales.
3. La aplicación localiza el teléfono del dueño en la red y registra el nombre del perfil. Cada integrante ve los nombres de los demás, incluido el dueño, al asignar tareas, pero solo recibe su propia lista de tareas. Si crea tareas sin conexión, se guardan hasta que el dueño confirme su recepción. Las tareas para otras personas se entregan cuando sus teléfonos sincronizan con el dueño. Si dos perfiles tienen el mismo nombre, se añade un número para distinguirlos.
4. Para quitar a alguien, el dueño entra en **☰ → Mi hogar → Quitar a…** y confirma. Las tareas pasan al dueño, el ID permanece y el código de acceso cambia y se genera un QR nuevo. Los demás integrantes siguen conectados. El teléfono retirado deja de recibir tareas y, al volver a sincronizar con el dueño, se desactivan los recordatorios de ese hogar. No se pueden borrar a distancia las copias guardadas sin conexión. Si el integrante tenía permisos antiguos de Drive, la aplicación intenta retirarlos al sincronizar con Drive.

## Recuperar una casa

Cada hogar de la cuenta tiene una [copia privada](https://developers.google.com/workspace/drive/api/guides/appdata) de su información local. La del dueño incluye integrantes, asignaciones y enlaces. La del invitado solo contiene su vista. Revisa la fecha de **Último respaldo** antes de cambiar el teléfono. La copia se actualiza con los cambios y sustituye a la anterior.

En una instalación vacía, inicia sesión con la misma cuenta y autoriza Drive antes de crear otra casa. Bitácora busca la copia y la recupera automáticamente. Solo los integrantes de la versión anterior vinculados mediante archivos compartidos de Drive deben volver a seleccionar esos archivos. Si el dueño cambia de teléfono, cambia su certificado local y los integrantes deben volver a unirse con el ID y el código. Si hay otra casa local, Bitácora evita reemplazar la copia automáticamente. Usa un solo teléfono activo por cuenta para evitar escrituras simultáneas. Cerrar sesión detiene Drive y deja los datos locales en el teléfono.

## Repetición y actualización automática

Instala el mismo APK en ambos teléfonos. En **Asignar tarea** elige **No se repite**, **Todos los días**, **Cada semana** o **Cada X días** (1 a 3650). En **Cada semana** elige un día de lunes a domingo, por ejemplo **Cada miércoles**. Antes de guardar verás la fecha programada. Si eliges hoy y la hora ya pasó, la primera tarea será la semana siguiente. Se conserva la hora de la zona de la casa al crear la tarea. Al llegar la fecha siguiente, vuelve a quedar pendiente aunque ya se haya completado. Tras varios períodos sin conexión aparece solo la repetición actual.

En modo Wi-Fi local, con Bitácora abierta, cada invitado consulta al dueño cada ocho segundos. En segundo plano se programa una consulta periódica de 15 minutos que Android puede aplazar. La casa debe estar abierta en el teléfono del dueño y ambos deben poder comunicarse por Wi-Fi. Los avisos ya descargados funcionan sin conexión.

## Inicio de sesión opcional con Google

La cuenta identifica el perfil local y permite rellenar el nombre al crear la casa. Para entrar como integrante se necesitan el ID y el código de acceso. Cerrar sesión oculta los datos de la cuenta hasta que vuelvas a identificarte.

1. Crea un proyecto en [Google Auth Platform](https://console.cloud.google.com/auth/overview), indica el nombre y el correo de soporte, configura el público y agrega las cuentas de prueba si corresponde.
2. Crea el cliente OAuth de Android para `com.dccstudio.bitacora` con la huella SHA-1 de la firma que uses. Puedes comprobarla con `./gradlew :app:signingReport`. El APK de prueba actual usa `65:6D:EA:53:37:C1:91:1B:84:DC:F0:08:C2:96:CE:82:33:C1:7C:C0`. La clave de depuración local se conserva en `app/.local/` fuera de Git.
3. En el mismo proyecto crea un cliente OAuth de tipo aplicación web. Añade a `local.properties` una línea como `BITACORA_GOOGLE_WEB_ID=123456789-ejemplo.apps.googleusercontent.com` con el ID real. Nunca incluyas el secreto del cliente.
4. Ejecuta `./gradlew assembleDebug` con acceso a internet para descargar Credential Manager y Google ID. Instala el APK generado con `./instalar-wifi.sh` y pulsa **Iniciar sesión con Google**. Sin ID web Gradle compila la variante local sin el botón.
5. Comprueba la selección de cuenta, la cancelación, la persistencia al reabrir y el cierre de sesión. Del perfil se guardan el nombre, el correo y la dirección de la foto. No guarda ni comparte el token de Google.

Consulta la [guía de Credential Manager](https://developer.android.com/identity/sign-in/credential-manager-siwg-implementation).

## Cambio de paquete

Android instala `com.dccstudio.bitacora` como una aplicación independiente. La casa, las tareas y las invitaciones de la aplicación anterior no se transfieren automáticamente. Conserva la instalación anterior mientras necesites consultar sus datos. En la nueva aplicación, crea la casa y comparte los nuevos datos de acceso.

## Avisos con vibración

Cada tarea pendiente del hogar activo avisa en el teléfono de la persona asignada cinco minutos antes y al vencer. Si llega durante los últimos cinco minutos, el primer aviso se muestra al recibirla. Completarla cancela los avisos pendientes de esa fecha. Las repeticiones conservan sus propios avisos.

Permite las notificaciones. En Android 12 o superior, si aparece **Permitir avisos puntuales**, pulsa el botón y autoriza **Alarmas y recordatorios**. En **Configuración → Sonido y vibración** puedes revisar el canal de avisos.

Puedes cerrar Bitácora desde aplicaciones recientes. Los avisos se programan localmente y se restauran al reiniciar el dispositivo. Si usas **Forzar detención**, vuelve a abrir la aplicación. Android puede demorar avisos próximos entre sí en reposo profundo. El modo No molestar y los ajustes del teléfono pueden silenciar la vibración.

## Instalar en varios teléfonos por Wi-Fi

Conecta el computador y los teléfonos a la misma red. En cada teléfono activa **Opciones de desarrollador → Depuración inalámbrica**.

- Ejecuta `./instalar-wifi.sh` y elige **Vincular otro teléfono**, incluso si ya hay uno conectado. También puedes ir directamente con `./instalar-wifi.sh --vincular`. Usa primero el puerto de la ventana de vinculación y su código. Después escribe la dirección y el puerto de la pantalla principal de Depuración inalámbrica. Se instalará la aplicación en ese teléfono.
- Consulta el estado con `./instalar-wifi.sh --listar`. Si un teléfono ya vinculado está desconectado, usa `./instalar-wifi.sh --conectar` con el puerto de conexión actual.
- Ejecuta `./instalar-wifi.sh --todos` para instalar el mismo APK en todos los dispositivos ADB conectados por Wi-Fi. Si quieres elegir uno, ejecuta `./instalar-wifi.sh`.

Para conectar y actualizar un grupo específico en una sola ejecución, sustituye estas direcciones de ejemplo por las de tus teléfonos ya vinculados.

```sh
./instalar-wifi.sh --conectar 192.168.1.20:37123 192.168.1.21:39675
```

La compilación se hace como máximo una vez por ejecución. Si un dispositivo falla, el instalador continúa con los demás y al final indica cuántos fallaron.

## Prueba con dos teléfonos sin Drive

1. Instala el mismo APK en ambos teléfonos con Android 8 o superior, conéctalos a la misma Wi-Fi y permite las notificaciones. La red debe permitir conexiones entre dispositivos por TCP 42371.
2. Crea un perfil local en cada teléfono. En el primero elige **Crear hogar** y abre **Invitar / Unirse**. Comprueba que el ID y el código se conservan al volver a abrir la app.
3. En el segundo teléfono pulsa **Unirme a un hogar**. Comprueba que un código equivocado falla. Pulsa **Escanear QR**, apunta al primer teléfono y comprueba que se completan los dos campos. Confirma con **Unirme** y verifica que apareces en **Mi hogar** del dueño.
4. En el primer teléfono pulsa **Asignar tarea**, elige a la persona y fija una hora al menos diez minutos en el futuro. Comprueba que aparece en el segundo en unos segundos sin pulsar **Sincronizar ahora**.
5. Permite los avisos puntuales en el segundo teléfono, desconéctalo de la Wi-Fi, cierra Bitácora desde recientes y bloquea la pantalla. Comprueba que recibes una notificación con vibración cinco minutos antes y otra al vencer. Marca la tarea como hecha.
6. Reconecta el segundo teléfono. Abre Bitácora en ambos teléfonos y espera a que se sincronicen. La tarea de una sola vez debería desaparecer en ambos. Si es recurrente, comprueba que la próxima fecha sigue en **Tareas**.

7. Desde el segundo teléfono crea una tarea para el dueño y otra para ti. Hazlo sin conexión y vuelve a conectarte. Comprueba que las dos aparecen una sola vez en el teléfono del dueño y que el segundo teléfono solo muestra la suya.
8. Verifica que al asignar una tarea desde el segundo teléfono aparece el nombre del dueño. Selecciona **Cambiar hogar → Desvincularme**, cancela y comprueba que sigues en la casa. Confirma la salida y comprueba que el dueño recibe el aviso y conserva las tareas.
9. Vuelve a unirte con el nuevo código. Comprueba que el integrante no puede quitar usuarios. Quita al integrante desde el dueño y verifica que tanto el QR como el código anterior dejan de funcionar y que sus tareas pendientes pasan al dueño.

La detección automática usa DNS-SD en la red local. Si la dirección del dueño cambia, abre **Configuración → Reconectar hogar** en su teléfono. Las redes que bloquean el tráfico multicast, el aislamiento de clientes y algunas VPN pueden impedir la conexión.

## Límites de esta versión

Quien conozca ambos datos puede entrar mientras el hogar esté disponible. Las tareas nuevas requieren sincronización antes de poder generar avisos. Sin Drive, desinstalar la aplicación o borrar sus datos elimina la casa local y su clave. Los documentos de Bitácora tienen un límite de 4 MiB por archivo.

## Desarrollo

Abre la raíz en Android Studio con JDK 21 y Android SDK 36 o ejecuta lo siguiente con `ANDROID_HOME` y `JAVA_HOME` configurados.

```sh
./gradlew testDebugUnitTest assembleDebug
```

El APK de Gradle se genera en `app/build/outputs/apk/debug/app-debug.apk`. La firma de depuración debe coincidir para actualizar una instalación existente.

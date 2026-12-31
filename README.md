# Tareas Diarias

App Android para registrar tareas, definir qué días y cada cuánto se repiten, y seguir su cumplimiento — propio y de los integrantes de un grupo vinculado entre teléfonos.

## Qué hace

- **Hoy** — las tareas que te tocan en el día, con tilde grande para marcarlas, barra de avance y racha de días cumplidos. Se puede navegar a días anteriores o siguientes. Las tareas de "una vez" que quedaron sin hacer aparecen como **Atrasadas**.
- **Tareas** — todas las tareas, agrupadas en privadas y por integrante.
- **Listas** — listas de cosas (supermercado, valija, regalos…): se agrega escribiendo abajo (si se pegan varias líneas, entra una por renglón), se tacha tocando, mantener apretado para editar. Los tachados bajan a una sección plegable. Menú: desmarcar todo (para reusar la lista), borrar tachados, compartir como texto. Una lista puede ser privada o **compartida con el grupo**: todos ven, agregan y tachan, y queda quién tachó cada cosa.
- **Gastos a dividir** — al crear una lista se elige este tipo: se cargan conceptos con su importe (o se pegan líneas tipo «Carne 45.000»), se indica la cantidad de comensales y muestra el total y el **gasto por persona**. Cada gasto puede llevar **quién lo pagó**: entonces muestra cuánto **pone o recibe** cada uno y los pagos concretos para quedar a mano (los comensales que no pagaron nada aparecen como «Otro 1», «Otro 2»…). Se puede compartir como texto o con el grupo.
- **Equipo** — el grupo: cada integrante con lo que hizo hoy, porcentaje de la semana y de 30 días, racha y barras de los últimos 7 días. Tocando uno se ve su detalle: tareas del día (se pueden marcar), últimos 14 días y cumplimiento por tarea.

### Widget "Tareas de hoy"

Widget de pantalla de inicio (redimensionable) con las tareas del día: tocando una se marca o desmarca, el **+** abre una tarea nueva y el encabezado abre la app. Al ponerlo se elige:

- **Transparencia del fondo** (0 % sólido a 100 % sin fondo), con vista previa.
- **Colores**: oscuro con texto claro, o claro con texto oscuro.
- **Qué mostrar**: mis tareas, todo el grupo o un integrante en particular.
- Mostrar u ocultar las ya hechas.

En Android 12+ se reconfigura manteniéndolo apretado. Se actualiza solo con cada cambio (también los que llegan de otros teléfonos) y al cambiar el día.

### Repetición

Una vez · Diaria (cada N días) · Semanal (días elegidos, cada N semanas) · Mensual (día del mes, cada N meses). Fecha de inicio, fecha de fin opcional, hora opcional con **aviso por notificación** (con botón "Hecha" en la notificación).

### Tareas privadas y compartidas

Una tarea **privada** vive sólo en ese teléfono. Una tarea **asignada a un integrante** se sincroniza con todo el grupo: cualquiera puede verla, editarla y marcarla, y queda registrado quién la marcó y a qué hora.

## Vincular teléfonos

La sincronización usa un proyecto gratuito de **Firebase** (Firestore + acceso anónimo). Se configura una sola vez, en el teléfono que crea el grupo, desde *Equipo → ⋮ → Servidor de sincronización* (la pantalla trae los pasos y las reglas para copiar):

1. Crear un proyecto en [console.firebase.google.com](https://console.firebase.google.com).
2. Firestore Database → Crear base de datos (modo producción).
3. Firestore → Reglas → pegar y publicar:

   ```
   rules_version = '2';
   service cloud.firestore {
     match /databases/{database}/documents {
       match /groups/{groupId}/{coll}/{docId} {
         allow read, write: if request.auth != null;
       }
     }
   }
   ```
4. Authentication → Método de acceso → **Anónimo** → Habilitar.
5. Agregar app Android con paquete `com.tareas.diarias` y descargar `google-services.json`.
6. En la app: elegir ese archivo.

Después: *Equipo → Crear un grupo*, y en los otros teléfonos *Equipo → Unirme* escaneando el QR o pegando el código (se puede mandar por WhatsApp). El código ya lleva la configuración del servidor, así que los demás no tienen que hacer nada en Firebase. Al unirse, cada teléfono elige quién es dentro del grupo (o se suma como integrante nuevo). También se pueden agregar integrantes sin teléfono.

Funciona sin conexión: los cambios se guardan en el teléfono y se suben al volver internet. Si dos teléfonos editan lo mismo, gana el cambio más reciente.

## Cómo se publican las versiones

Cada push a `main` dispara el workflow **Compilar APK** (`.github/workflows/build.yml`), que compila el APK firmado y crea un Release `v1.0.N` con el APK adjunto. La app consulta el último Release y ofrece actualizarse (ícono arriba a la derecha en *Hoy*), conservando los datos.

La primera vez hay que instalar el APK a mano desde [Releases](../../releases).

## Firma

El APK se firma siempre con `app/tareas-release.jks` para que cada versión se instale encima de la anterior. Las contraseñas pueden sobreescribirse con los secretos `TAREAS_STORE_PASSWORD` / `TAREAS_KEY_PASSWORD`.

## Desarrollo

Kotlin + Jetpack Compose (Material 3), Room, Firebase Firestore/Auth (inicializado en tiempo de ejecución, sin `google-services.json` en el repo), ZXing para el QR. `minSdk 26` (Android 8.0).

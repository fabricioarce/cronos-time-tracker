# Cronos

Cronos es una aplicación nativa para Android que registra el tiempo que dedicas a estudiar, trabajar o hacer otras actividades. El registro es manual: tú decides qué cronometrar y cuándo. No requiere cuentas ni conexión a internet y no realiza seguimiento del uso del teléfono.

## Funciones

- Crea, edita y elimina actividades y categorías. Personaliza nombre, color e icono de cada actividad y añade metas de horas.
- Inicia, pausa, reanuda y detén cronómetros desde **Inicio**. Pausar no crea otra sesión; tanto el cronómetro como su pausa se conservan aunque cierres la aplicación o reinicies el teléfono. En **Ajustes** puedes permitir varios cronómetros a la vez y activar un aviso opcional.
- Consulta, añade, corrige y elimina sesiones en **Sesiones**, con selectores de fecha y hora y una nota opcional.
- Consulta totales, tendencias y distribución por actividad o categoría para distintos periodos en **Estadísticas**. Si una sesión cruza medianoche, cada día recibe solo el tiempo activo de ese día.
- Explora los últimos 12 meses en **Calendario** y revisa tu progreso y tus rachas en **Metas**.
- Abre **Contadores** desde **Inicio** para sumar o restar lo que quieras registrar, como problemas resueltos. Cada contador puede tener mini notas de hasta 200 caracteres.
- Exporta sesiones a CSV (tiempo activo y tiempo en pausa) o guarda una copia JSON completa en **Ajustes**, con contadores y notas. Las copias anteriores siguen siendo compatibles. Restaurar una copia reemplaza los datos locales tras pedir confirmación. No hay sincronización automática.

## Capturas

Las capturas muestran datos ficticios de la compilación de depuración.

| Inicio | Estadísticas | Calendario |
| --- | --- | --- |
| <img src="docs/screenshots/dashboard.png" width="240" alt="Resumen de hoy y cronómetros"> | <img src="docs/screenshots/estadisticas.png" width="240" alt="Estadísticas y gráfico semanal"> | <img src="docs/screenshots/calendario.png" width="240" alt="Mapa de actividad del calendario"> |

| Metas | Sesiones |
| --- | --- |
| <img src="docs/screenshots/metas.png" width="240" alt="Metas diarias y semanales"> | <img src="docs/screenshots/sesiones.png" width="240" alt="Historial de sesiones"> |

| Cronómetro en pausa | Contadores |
| --- | --- |
| <img src="docs/screenshots/dashboard-pausado.png" width="240" alt="Cronómetro en pausa con opción de reanudar"> | <img src="docs/screenshots/contadores.png" width="240" alt="Contador de problemas resueltos con botones para sumar y restar"> |

## Compilar e instalar

Necesitas JDK 17 y el SDK de Android con la plataforma **Android 16 (API 36)**, **Build Tools 35.0.0** y **Platform Tools**. Abre el proyecto en Android Studio o configura `ANDROID_HOME` para que apunte al SDK. El Gradle Wrapper descarga la versión de Gradle del proyecto.

```sh
./gradlew testDebugUnitTest assembleDebug
./gradlew lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

El APK de depuración funciona en Android 8.0 (API 26) o superior. En Windows, utiliza `gradlew.bat` en lugar de `./gradlew`. Con una instalación vacía del APK de depuración, puedes elegir **Ajustes → Cargar datos de ejemplo**.

## Arquitectura

- **Interfaz:** Kotlin, Jetpack Compose Material 3 y Navigation Compose. Los gráficos de barras y de anillo se dibujan con Canvas.
- **Estado:** `CronosViewModel` expone un `StateFlow` que refleja los datos persistidos.
- **Almacenamiento:** Room y KSP. Una sesión en curso no tiene hora de fin; una pausa abierta tampoco. El cronómetro muestra el tiempo activo de la sesión, descontando sus pausas. Las transacciones de Room mantienen coherentes los cambios de cronómetros, contadores y restauraciones.
- **Cálculos y archivos:** `TimeStats` usa `java.time` para calcular los solapamientos entre sesiones y periodos del calendario local. El selector de archivos de Android gestiona el acceso a CSV y JSON, sin permisos generales de almacenamiento.
- **Pruebas:** JUnit cubre medianoche, cambios de horario, límites de semana, comparaciones, rachas, escape de CSV y validación y ronda completa de copias JSON. GitHub Actions ejecuta las pruebas, lint y la compilación, y guarda el APK como artefacto.

## Licencia

[MIT](LICENSE).

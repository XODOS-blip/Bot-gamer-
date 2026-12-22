# AutoGame Installer

Aplicación Android que organiza enlaces de Google Play en una cola secuencial. Abre cada ficha en Google Play y, si el usuario ha habilitado el servicio de Accesibilidad, puede interactuar con botones visibles y reconocibles de instalación o actualización.

## Funciones

- Añadir varios enlaces de Google Play conservando el orden.
- Evitar enlaces duplicados por nombre de paquete.
- Iniciar, pausar, reanudar y cancelar la cola.
- Mostrar el estado de cada elemento y un historial.
- Mantener una notificación de servicio en primer plano mientras la cola está activa.
- Compilar el APK mediante GitHub Actions.

## Límites importantes

- El usuario debe habilitar manualmente el servicio de Accesibilidad.
- Google Play y Android pueden requerir confirmaciones, autenticación, permisos o intervención manual. La aplicación no intenta saltarse esas protecciones.
- Un servicio en primer plano mejora la continuidad, pero Android o el fabricante pueden detener el proceso. La cola está en memoria y no sobrevive necesariamente a la terminación del proceso o al reinicio.
- La app no garantiza instalaciones silenciosas ni ejecución ininterrumpida durante toda la noche.
- El servicio de Accesibilidad está configurado para observar Google Play Store (`com.android.vending`).

## Requisitos Android

- Android 8.0 (API 26) o superior.
- Google Play Store.
- Habilitar AutoGame Installer en Ajustes > Accesibilidad.

## Uso

1. Instala y abre el APK.
2. Pulsa **Activar Accesibilidad** y habilita AutoGame Installer en los ajustes del sistema.
3. Pega uno o varios enlaces de Google Play, uno por línea.
4. Pulsa **Agregar enlace**.
5. Pulsa **Iniciar cola**.
6. Si Google Play solicita una confirmación protegida, complétala manualmente. La app seguirá comprobando el estado del paquete.

Ejemplo de enlace:

```text
https://play.google.com/store/apps/details?id=com.ejemplo.juego
```

## Compilación con GitHub Actions

El workflow `.github/workflows/android.yml` se ejecuta al hacer push o abrir un pull request hacia `main` o `master`, y también se puede iniciar manualmente.

Utiliza JDK 17, Gradle 8.9 y Android SDK 35. El APK de depuración se publica como artefacto llamado `AutoGame-Installer-debug` en la ejecución del workflow.

## Compilar localmente

Se necesita Android SDK 35, JDK 17 y Gradle 8.9.

```sh
gradle assembleDebug
```

En Termux, si el paquete Gradle está disponible para tu instalación:

```sh
pkg update
pkg install openjdk-17 gradle
gradle assembleDebug
```

El archivo APK se genera en:

```text
app/build/outputs/apk/debug/app-debug.apk
```

El archivo `gradlew` de este paquete es un lanzador que utiliza el Gradle instalado en el sistema; no es el wrapper oficial porque el ZIP recibido no incluía `gradle-wrapper.jar`.

## Tecnologías

- Kotlin 2.0.21
- Android Gradle Plugin 8.7.2
- Gradle 8.9
- Android compileSdk / targetSdk 35
- minSdk 26
- Kotlin Coroutines 1.9.0
- AndroidX y Material Components

## Seguridad y privacidad

La aplicación no solicita credenciales de Google ni intenta completar compras. El usuario conserva el control de las confirmaciones del sistema y de Google Play.

## Licencia

MIT. Consulta `LICENSE`.

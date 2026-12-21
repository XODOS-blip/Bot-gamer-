# AutoGame Installer

Aplicación Android que automatiza la instalación secuencial de juegos y aplicaciones a partir de enlaces de Google Play, usando el **servicio de Accesibilidad** del sistema. **No requiere ROOT** ni desbloquear el bootloader.

## Características

- Cola de instalación: pega varios enlaces y procesa uno tras otro.
- Automatización mediante `AccessibilityService` (solo dentro de Google Play Store).
- Controles: Iniciar, Pausar, Reanudar, Cancelar.
- Estados claros por cada juego (En espera, Instalando, Instalado, Requiere confirmación, Error…).
- Historial de actividad.
- Interfaz oscura con Material Design 3.
- Compilación automática con GitHub Actions.

## Limitaciones importantes (seguridad de Android)

Android y Google Play **exigen confirmaciones** que una aplicación normal **no puede aceptar automáticamente**:

- Diálogos de compra o pago.
- Autenticación de cuenta Google / contraseña.
- Algunas pantallas de permisos protegidas.
- Confirmaciones de “¿Deseas instalar esta aplicación?” en ciertos dispositivos o políticas.

Cuando el servicio detecta este tipo de pantallas, marca el ítem como **“Requiere confirmación”** y **espera a que el usuario complete la acción manualmente**. Después sigue comprobando si el paquete se ha instalado.

**No se intentan eludir permisos, controles de seguridad ni autenticaciones.**

## Requisitos

- Android 8.0 (API 26) o superior.
- Google Play Store instalado.
- Activar el servicio de Accesibilidad de AutoGame Installer.

## Cómo usar

1. Instala el APK.
2. Abre la app → pulsa **Activar Accesibilidad** y habilita **AutoGame Installer**.
3. Pega un enlace de Google Play (ejemplo: `https://play.google.com/store/apps/details?id=com.ejemplo.juego`).
4. Pulsa **Agregar enlace**. Repite para más juegos.
5. Pulsa **Iniciar cola**.
6. La app abrirá Google Play y, cuando sea posible, pulsará el botón Instalar.
7. Si aparece “Requiere confirmación”, completa el paso en Play Store y regresa; la cola continuará.

## Estructura del proyecto

```
AutoGame-Installer/
├── app/
│   ├── src/main/
│   │   ├── java/com/autogame/installer/
│   │   │   ├── MainActivity.kt
│   │   │   ├── InstallItem.kt
│   │   │   ├── InstallQueue.kt
│   │   │   ├── InstallManager.kt
│   │   │   ├── AccessibilityBot.kt
│   │   │   ├── InstallAccessibilityService.kt
│   │   │   └── QueueAdapter.kt
│   │   ├── res/
│   │   └── AndroidManifest.xml
│   └── build.gradle.kts
├── .github/workflows/android.yml
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── README.md
├── LICENSE
└── .gitignore
```

## Tecnologías

| Componente              | Versión / detalle          |
|-------------------------|----------------------------|
| Lenguaje                | Kotlin                     |
| Android Gradle Plugin   | 8.7.2                      |
| Kotlin                  | 2.0.21                     |
| compileSdk / targetSdk  | 35                         |
| minSdk                  | 26                         |
| Material Design         | 3 (Material3)              |
| Coroutines              | 1.9.0                      |
| Gradle                  | 8.9                        |

## Compilar en el PC

```bash
git clone <tu-repositorio>
cd AutoGame-Installer

# Generar wrapper si no existe
gradle wrapper --gradle-version 8.9

# Compilar APK de depuración
./gradlew assembleDebug

# El APK estará en:
# app/build/outputs/apk/debug/app-debug.apk
```

## Compilar e instalar desde Termux (Android)

```bash
# Actualizar e instalar dependencias
pkg update && pkg upgrade
pkg install openjdk-17 git wget unzip

# Clonar el proyecto
git clone <tu-repositorio>
cd AutoGame-Installer

# Descargar Gradle (si no hay wrapper)
# O usar el wrapper tras generarlo en un PC

# Alternativa sencilla: usar un entorno con Android SDK
# En Termux puro la compilación completa de Android es compleja.
# Recomendado: compilar en GitHub Actions o en un PC y copiar el APK.

# Instalar el APK ya compilado:
# Copia app-debug.apk a tu dispositivo y:
termux-open app-debug.apk
# o
am start -a android.intent.action.VIEW -d file:///ruta/al/app-debug.apk -t application/vnd.android.package-archive
```

**Recomendación:** usa el workflow de GitHub Actions. Cada push a `main` genera el APK como artefacto descargable.

## GitHub Actions

El archivo `.github/workflows/android.yml`:

1. Se activa en push/PR a `main` o `master`.
2. Configura JDK 17 y Android SDK.
3. Ejecuta `./gradlew assembleDebug`.
4. Sube el APK como artefacto (`AutoGame-Installer-debug`).

Descarga el artefacto desde la pestaña **Actions** del repositorio.

## Permisos

- `INTERNET` – no se usa para red propia, pero puede ser requerido por el sistema.
- `QUERY_ALL_PACKAGES` – para comprobar si un paquete ya está instalado.
- Servicio de Accesibilidad – solo escucha eventos de `com.android.vending` (Play Store).

## Licencia

MIT License. Ver archivo [LICENSE](LICENSE).

## Aviso legal

Esta aplicación está pensada para uso personal y legítimo. Respeta los términos de servicio de Google Play y las leyes de tu país. El uso indebido es responsabilidad del usuario.

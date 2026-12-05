<p align="center">
  <img src="logo.png" width="376" height="128" alt="Ray Winlator IDE C++">
</p>

<h1 align="center">Ray Winlator IDE C++</h1>

<p align="center">
  <strong>Beta 0.0.2</strong><br>
  IDE C++ para Android basada en Winlator, con compilacion Windows, ejecucion grafica y consola.
</p>

<p align="center">
  <a href="https://github.com/rayiflashtxhaker200-DEV/Ray-Winlator-IDE-Cpp/releases/tag/v0.0.2-beta">
    <img src="https://img.shields.io/badge/version-Beta%200.0.2-orange" alt="Version">
  </a>
  <img src="https://img.shields.io/badge/platform-Android%20ARM64-blue" alt="Platform">
  <img src="https://img.shields.io/badge/license-MIT-green" alt="License">
  <img src="https://img.shields.io/badge/C++17-supported-purple" alt="C++17">
</p>

---

## Que es Ray Winlator IDE C++?

**Ray Winlator IDE C++** convierte tu dispositivo Android en un entorno para crear y probar aplicaciones C y C++ para Windows, utilizando el entorno de Wine y Winlator integrado en la aplicacion.

El proyecto incluye:

- Editor de codigo con resaltado de sintaxis.
- Creacion, apertura e importacion de proyectos.
- Explorador de archivos del proyecto.
- Archivos abiertos mediante pestañas.
- Compilador TDM-GCC 9.2.0 integrado.
- Configuracion de punto de entrada, include dirs y banderas de compilacion.
- Ejecucion de aplicaciones de consola y aplicaciones graficas.
- Registro de salida y deteccion de errores del compilador.
- Compatibilidad con proyectos Consola, Raylib y Win32 GUI.
- Administracion de contenedores Winlator para ejecutar el ejecutable generado.

- [Pagina promocional](https://ray-winlator-ide.ai.studio/)


> Esta es una version beta. Algunas funciones pueden cambiar y ciertas aplicaciones o bibliotecas pueden no funcionar segun el hardware, el controlador grafico o la configuracion del contenedor.

---

## Descarga

Descarga la ultima compilacion beta desde:

- [GitHub Releases](https://github.com/rayiflashtxhaker200-DEV/Ray-Winlator-IDE-Cpp/releases)
- [Prerelease Beta 0.0.2](https://github.com/rayiflashtxhaker200-DEV/Ray-Winlator-IDE-Cpp/releases/tag/v0.0.2-beta)

---

## Requisitos

- Android con arquitectura **ARM64 (`arm64-v8a`)**.
- Android 8.0 o superior: nivel API 26.
- Almacenamiento disponible para instalar el compilador y el sistema Wine.
- Permiso de almacenamiento para crear proyectos en `Descargas/WinlatorIDE`.
- Recomendado: dispositivo con buena memoria disponible y acceso a un controlador grafico compatible.
- Los contenedores nuevos usan Turnip en GPU Adreno 6xx detectadas y VirGL como alternativa para Mali/MediaTek y otras GPU; puedes cambiarlo en la configuracion del contenedor.

El APK esta definido con `applicationId: com.winlator.ide`.

---

## Primer uso

1. Instala el APK.
2. Abre Ray Winlator IDE C++.
3. Concede el permiso de almacenamiento cuando se solicite.
4. Espera a que se prepare el sistema Winlator.
5. Espera a que se instale el compilador TDM-GCC.
6. Crea un proyecto nuevo o importa una carpeta o archivo ZIP.
7. Edita el archivo `src/main.cpp`.
8. Guarda los cambios.
9. Selecciona el contenedor y el modo de ejecucion.
10. Pulsa **Compilar y ejecutar**.

Los programas compilados se generan como `build/app.exe`.

---

## Tipos de proyecto

### Consola

Ideal para programas clasicos de C/C++ que utilizan entrada y salida por terminal.

```cpp
#include <iostream>

int main() {
    std::cout << "Hola desde Ray Winlator IDE C++!\n";
    return 0;
}
```

### Raylib

Preparado para proyectos graficos basados en Raylib. Configura las bibliotecas y los archivos necesarios segun tu proyecto. Si varias fuentes definen `main()`, desactiva **Compilar todos los `.cpp`** y selecciona una sola fuente de entrada.

### Win32 GUI

Permite configurar aplicaciones Windows con interfaz grafica y ejecucion GUI.

---

## Configuracion del proyecto

Cada proyecto puede configurarse desde el panel lateral mediante `project.json`.

| Opcion | Funcion |
|---|---|
| Nombre | Nombre visible del proyecto |
| Tipo | Consola, Raylib o Win32 GUI |
| Punto de entrada | Archivo C++ que inicia la construccion |
| Archivos include | Directorios adicionales para archivos de encabezado |
| Compilar todos los `.cpp` | Compila automaticamente todas las fuentes del proyecto |
| Flags del compilador | Ejemplo: `-std=c++17 -O2` |
| Flags del linker | Bibliotecas, rutas o opciones adicionales |
| Modo de ejecucion | Consola o interfaz grafica |

Ejemplo de `project.json`:

```json
{
  "name": "MiProyecto",
  "entryPoint": "src/main.cpp",
  "compileAllCpp": true,
  "includeDirs": ["include"],
  "compilerFlags": "-std=c++17 -O2",
  "linkerFlags": "",
  "projectType": "console",
  "runMode": "cli"
}
```

---

## Compilacion

El IDE recopila los archivos `.c`, `.cpp`, `.cc` y `.cxx` del proyecto y utiliza:

- `gcc.exe` para archivos C.
- `g++.exe` para archivos C++.
- TDM-GCC instalado en `Descargas/WinlatorIDE/compiler/TDM-GCC-64`.

Los archivos objeto temporales se guardan dentro de `build/.winlator/`.

Los errores del compilador se muestran en el panel de salida y pueden vincularse directamente con el archivo y la linea correspondientes.

---

## Ejecucion grafica y diagnosticos

En modo grafico, el IDE compila y ejecuta el programa dentro de la misma sesion XServer, usando el escritorio de Explorer del contenedor. La sesion permanece abierta mientras el programa invitado siga ejecutandose; al terminar, el IDE vuelve al editor.

Para un proyecto Raylib, selecciona el tipo **Raylib**, el modo **Grafico** y configura el punto de entrada, las bibliotecas y las banderas del linker que requiera tu distribucion de Raylib. Por ejemplo, un proyecto con `libraylib.a` en la carpeta raiz puede necesitar:

```text
-L. -lraylib -lopengl32 -lgdi32 -lwinmm
```

Cuando se ejecuta Raylib con el driver VirGL, el IDE solicita a Mesa un contexto OpenGL 3.3. Si el contenedor define `MESA_GL_VERSION_OVERRIDE`, ese valor personalizado tiene prioridad.

Los registros se guardan en `Descargas/WinlatorIDE/`:

| Archivo | Contenido |
|---|---|
| `compile_status.txt` | Estado de compilacion: `SUCCESS` o `FAILED` |
| `compile_log.txt` | Salida del compilador y del linker |
| `run_started.txt` | Indica que el script inicio el programa |
| `run_finished.txt` | Indica que el script termino la ejecucion |
| `run_log.txt` | Salida estandar y errores del programa |
| `run_exit_code.txt` | Codigo de salida del programa |
| `run_guest_status.txt` | Comando invitado iniciado y estado de terminacion |
| `run_diagnostics.txt` | Driver grafico, preset Box64 y detalles del contexto OpenGL |

Cada nueva ejecucion limpia los registros anteriores. Si la compilacion termina correctamente pero la ventana no aparece o se cierra, revisa estos archivos antes de volver a pulsar **Run**; el driver grafico y el preset Box64 del contenedor pueden afectar la compatibilidad.

---

## Herramientas incluidas

La base de Ray Winlator IDE C++ utiliza:

- [Winlator](https://github.com/brunodev85/winlator)
- [Wine](https://www.winehq.org/)
- [Box86/Box64](https://github.com/ptitSeb/box86)
- [Mesa](https://www.mesa3d.org/)
- [DXVK](https://github.com/doitsujin/dxvk)
- [VKD3D](https://gitlab.winehq.org/vkd3d/vkd3d)
- [CNC DDraw](https://github.com/FunkyFr3sh/cnc-ddraw)
- [TDM-GCC](https://jmeubank.github.io/tdm-gcc/)
- [Sora Editor](https://github.com/Rosemoe/sora-editor)

---

## Consejos de rendimiento y graficos

- Para mejorar el rendimiento, prueba el preset **Performance** de Box64 en la configuracion avanzada del contenedor.
- Para aumentar la estabilidad, prueba el preset **Stability**.
- Si una aplicacion utiliza .NET Framework, instala Wine Mono desde Inicio > Herramientas del sistema > Instaladores.
- Si un juego antiguo no inicia, prueba:

  ```text
  MESA_EXTENSION_MAX_YEAR=2003
  ```

- Para juegos con resolucion baja, activa **Force Fullscreen** en los ajustes del acceso directo.
- Para algunos juegos Unity, prueba agregar:

  ```text
  -force-gfx-direct
  ```

Los resultados pueden variar segun el contenedor, el procesador, el driver grafico y el tipo de aplicacion.

---

## Compilar el proyecto desde codigo fuente

### Requisitos de desarrollo

- Android Studio compatible con Gradle 7.6.
- Android SDK Platform 30.
- Android NDK `22.1.7171670`.
- CMake `3.22.1`.
- JDK compatible con el proyecto Android.

### Construccion

Desde Windows:

```bat
gradlew.bat assembleDebug
```

El APK generado quedara normalmente en:

```text
app\build\outputs\apk\debug\app-debug.apk
```

---

## Estructura principal

```text
app/
  src/main/
    assets/                 Recursos y TDM-GCC
    cpp/                    Modulos nativos y dependencias
    java/com/winlator/      Logica Android
      ide/                  Proyecto, compilacion e importacion
      core/                 Instaladores y utilidades
      container/            Contenedores Winlator
    res/                    Diseños, iconos y recursos Android
  build.gradle
build.gradle
settings.gradle
```

---

## Reportar problemas

Antes de abrir una incidencia, incluye:

- Modelo exacto del dispositivo.
- Version de Android.
- Arquitectura del procesador.
- Version del APK.
- Contenedor y preset Box64 utilizados.
- Tipo de proyecto.
- Pasos para reproducir el problema.
- Capturas o el contenido del registro de salida.

Puedes usar la plantilla disponible en GitHub Issues.

---

## Version Beta

**Ray Winlator IDE C++ Beta 0.0.2**

Esta beta actualiza el flujo grafico de Run y mejora la compatibilidad de Raylib con VirGL. La compatibilidad con otras bibliotecas y configuraciones graficas puede variar segun el dispositivo y el contenedor.

---

## Licencia

Este proyecto esta distribuido bajo la licencia MIT. Consulta el archivo [LICENSE](LICENSE).

Winlator y los componentes de terceros incluidos conservan sus respectivas licencias y marcas.

<p align="center">
  <img src="logo.png" width="376" height="128" alt="Ray Winlator IDE C++">
</p>

<h1 align="center">Ray Winlator IDE C++</h1>

<p align="center">
  <strong>Beta 0.0.3</strong><br>
  IDE C++ para Android basada en Winlator para crear, compilar y ejecutar aplicaciones Windows.
</p>

<p align="center">
  <a href="https://github.com/rayiflashtxhaker200-DEV/Ray-Winlator-IDE-Cpp/releases/tag/v0.0.3-beta">
    <img src="https://img.shields.io/badge/version-Beta%200.0.3-orange" alt="Version">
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
- Edicion a pantalla completa con controles para ajustar el tamano de fuente y salir del modo inmersivo.
- Creacion, apertura e importacion de proyectos.
- Explorador de archivos del proyecto.
- Archivos abiertos mediante pestañas.
- Compilador TDM-GCC 9.2.0 integrado.
- Configuracion de punto de entrada, include dirs y banderas de compilacion.
- Ejecucion de aplicaciones de consola y aplicaciones graficas.
- Registro de salida y deteccion de errores del compilador.
- Compatibilidad con proyectos Consola, Raylib y Win32 GUI.
- Administracion de contenedores Winlator para ejecutar el ejecutable generado.
- Deteccion de GPU mediante EGL y seleccion inicial del driver grafico para contenedores nuevos.
- Ejecucion grafica en el escritorio Explorer del contenedor y diagnosticos de compilacion y ejecucion.
- Interfaz oscura unificada, incluidos el selector de Win Components y el menu lateral de XServer.

- [Pagina promocional](https://ray-winlator-ide.ai.studio/)


> Esta es una version beta. Algunas funciones pueden cambiar y ciertas aplicaciones o bibliotecas pueden no funcionar segun el hardware, el controlador grafico o la configuracion del contenedor.

---

## Descarga

Descarga la ultima compilacion beta desde:

- [GitHub Releases](https://github.com/rayiflashtxhaker200-DEV/Ray-Winlator-IDE-Cpp/releases)
- [Prerelease Beta 0.0.3](https://github.com/rayiflashtxhaker200-DEV/Ray-Winlator-IDE-Cpp/releases/tag/v0.0.3-beta)

## Sitio web del proyecto

Consulta la presentacion y novedades del proyecto en [Ray Winlator IDE Web](https://ray-winlator-ide.ai.studio).

---

## Novedades en la Beta 0.0.3

- **Interfaz renovada:** tema oscuro, acentos cian, iconos por tipo de archivo y estado de cambios sin guardar en el editor.
- **Exportacion de proyectos ZIP:** guarda el proyecto desde el selector de documentos de Android. Se excluyen carpetas generadas o temporales como `build/`, `.git/`, `compiler/` y `.import-*`.
- **Mejoras de compilacion Raylib:** si no se indican opciones de enlace, se aplica `-L. -lraylib -lopengl32 -lgdi32 -lwinmm`. Las rutas de linker se normalizan para los archivos de respuesta de GCC.
- **Recursos junto al ejecutable:** al preparar la compilacion se copian `assets/`, `resources/`, `res/` y `data/` a `build/`, ademas del `opengl32.dll` local si esta presente.
- **Control de compilacion y ejecucion:** una maquina de estados evita operaciones simultaneas y ofrece diagnosticos y recuperacion del bloqueo sin terminar PRoot/XServer.

---

## Capturas de pantalla

### Interfaz del IDE, edición y gestión de proyectos

<table>
  <tr>
    <td align="center" width="33%">
      <img src="docs/images/01_editor_workspace.png" alt="Editor principal con tema oscuro, pestañas y registro de ejecución Raylib"><br>
      <sub><b>Editor y diagnóstico:</b> pestañas con iconos por tipo de archivo y salida de ejecución en tiempo real.</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/images/06_menu_lateral.png" alt="Panel lateral de archivos del proyecto geometryG"><br>
      <sub><b>Explorador de proyecto:</b> árbol de fuentes/recursos y acciones rápidas de importación y exportación.</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/images/02_modo_inmersivo.png" alt="Modo inmersivo a pantalla completa con controles flotantes de fuente"><br>
      <sub><b>Modo pantalla completa:</b> edición sin distracciones con ajuste flotante de tamaño de fuente (A- / A+).</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/images/03_build_succeeded.png" alt="Ejecución en modo consola y código de salida 0"><br>
      <sub><b>Ejecución en consola:</b> salida estándar del programa y código de retorno directamente en el panel inferior.</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/images/05_export_zip.png" alt="Exportación de proyecto a archivo ZIP desde Android SAF"><br>
      <sub><b>Exportación ZIP:</b> empaquetado limpio del proyecto (<code>geometryG.zip</code>) mediante el selector de Android.</sub>
    </td>
    <td align="center" width="33%">
      <sub><i>Todos los proyectos se organizan en <code>Descargas/WinlatorIDE/projects/</code> con soporte para C, C++, Raylib y Win32 GUI.</i></sub>
    </td>
  </tr>
</table>

### Ejecución gráfica en sesión XServer (Raylib)

<p align="center">
  <img src="docs/images/04_raylib_runtime.png" width="92%" alt="Ejecución gráfica de Geometry G compilado con Raylib dentro de Winlator"><br>
  <sub><b>Geometry G (Raylib):</b> aplicación gráfica C++ compilada con TDM-GCC 9.2.0 y ejecutada en el escritorio Explorer de Winlator.</sub>
</p>

---

## Requisitos

- Android con arquitectura **ARM64 (`arm64-v8a`)**.
- Android 8.0 o superior: nivel API 26.
- Almacenamiento disponible para instalar el compilador y el sistema Wine.
- Permiso de almacenamiento para crear proyectos en `Descargas/WinlatorIDE`.
- Recomendado: dispositivo con buena memoria disponible y acceso a un controlador grafico compatible.
- En contenedores nuevos se selecciona Turnip si EGL detecta una GPU Adreno 6xx; en los demas casos se preselecciona VirGL. Los contenedores existentes conservan su seleccion. Puedes cambiar el driver en la configuracion del contenedor.
- En GPU Mali/MediaTek y otros modelos no identificados como Adreno 6xx se usa VirGL inicialmente; esto no garantiza aceleracion ni compatibilidad para cada aplicacion. El resultado depende tambien del contenedor y del driver disponible.

El APK usa `applicationId: com.winlator.ide`. La version publica del proyecto y la version interna de Android son independientes; consulta la tabla de versionado mas abajo.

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

## Importacion y administracion de proyectos

Los proyectos nuevos e importados se guardan en `Descargas/WinlatorIDE/projects/<nombre>/`. La carpeta `Descargas/WinlatorIDE/` tambien se conserva como un Workspace compatible con archivos y proyectos anteriores.

Puedes importar una carpeta usando el selector de documentos de Android o seleccionar un archivo ZIP. Si el ZIP contiene una sola carpeta de nivel superior, su contenido se coloca directamente en el proyecto para evitar una carpeta duplicada. El importador omite carpetas de control y compilacion como `.git`, `.vs`, `.idea`, `build` y `cmake-build-*`, y valida las rutas del ZIP para impedir que archivos extraidos escapen del proyecto.

Usa **Export ZIP** en el panel **Files** para guardar una copia del proyecto. La exportacion conserva `project.json` y los archivos fuente/recursos; excluye carpetas generadas o de entorno como `build`, `.git`, `.vs`, `.idea`, `compiler`, `projects`, `.import-*` y `cmake-build-*`.

Por seguridad y para limitar el uso de almacenamiento, cada importacion admite hasta **1 GiB** y **20 000 archivos**. La importacion de carpetas limita el recorrido a 64 niveles; los ZIP se limitan a 40 000 entradas en total. Los nombres de proyectos repetidos reciben un sufijo para no sobrescribir proyectos existentes.

Si un proyecto no tiene `project.json`, se crea la configuracion y se detecta el punto de entrada en este orden: `src/main.cpp`, `main.cpp`, la primera fuente C++ (`.cpp`, `.cc` o `.cxx`) y, por ultimo, la primera fuente C (`.c`). El arbol lateral permite expandir carpetas, abrir archivos y usar acciones contextuales para crear archivos dentro de una carpeta, renombrar o eliminar elementos. El punto de entrada se puede cambiar desde **Settings**.

Las pestañas mantienen los archivos abiertos y muestran un asterisco cuando el archivo activo tiene cambios sin guardar. La barra inferior ofrece las salidas de compilacion y del programa, ademas de la configuracion del proyecto. La barra de simbolos rapidos incluye delimitadores, `Tab` y acciones de deshacer/rehacer.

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
| Tipo (`projectType`) | `console`, `raylib` o `win32` |
| Punto de entrada (`entryPoint`) | Ruta relativa al archivo que inicia la construccion |
| Archivos include | Directorios adicionales para archivos de encabezado |
| Compilar todos los `.cpp` | Compila automaticamente todas las fuentes del proyecto |
| Flags del compilador | Ejemplo: `-std=c++17 -O2` |
| Flags del linker | Bibliotecas, rutas o opciones adicionales |
| Modo de ejecucion (`runMode`) | `cli` o `gui` |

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

## Interfaz y edicion a pantalla completa

El editor ofrece un modo de pantalla completa para ampliar el area de codigo. Oculta las barras del editor y del sistema, y deja controles flotantes para reducir o aumentar el tamano del texto y salir. El boton de salida y el boton **Atras** restauran la interfaz y las barras del sistema. El tamano de fuente se puede ajustar entre 10 y 24 sp y se conserva como preferencia.

La interfaz usa una paleta oscura en el editor y en componentes como el desplegable de Win Components y el menu lateral de XServer. La apariencia puede variar en elementos que pertenecen al entorno Windows ejecutado dentro del contenedor.

---

## Compilacion

El IDE recopila los archivos `.c`, `.cpp`, `.cc` y `.cxx` del proyecto y utiliza:

- `gcc.exe` para archivos C.
- `g++.exe` para archivos C++.
- TDM-GCC instalado en `Descargas/WinlatorIDE/compiler/TDM-GCC-64`.

Con **Compilar todos los archivos C/C++** activado, se recorren las fuentes del proyecto y cada una se compila por separado antes de enlazar `build/app.exe`. Si se desactiva, se compila el punto de entrada seleccionado. Los directorios de inclusion, las opciones del compilador y las opciones del linker se guardan en `project.json` y se aplican al preparar la compilacion.

Al seleccionar el tipo Raylib se propone `-L. -lraylib -lopengl32 -lgdi32 -lwinmm`; si las opciones de enlace guardadas estan vacias, el mismo preset se usa al preparar el build. Las rutas con separadores Windows en las opciones del linker se convierten a `/` al generar el archivo de respuesta de GCC. Se mantiene el orden de enlace: primero los archivos objeto y despues las bibliotecas.

Antes de compilar, los directorios superiores `assets/`, `resources/`, `res/` y `data/` del proyecto se copian a sus ubicaciones correspondientes dentro de `build/`. Esto permite que recursos relativos esten junto a `build/app.exe`; los originales se mantienen en el proyecto. El archivo `opengl32.dll` ubicado en la raiz del proyecto tambien se copia a `build/`.

Los objetos y archivos de respuesta temporales se guardan dentro de `build/.winlator/objects/` y `build/.winlator/`. **BUILD** compila en modo `build-only` sin iniciar el ejecutable; **RUN** compila y luego lo inicia en el modo de consola o grafico seleccionado.

Los errores del compilador se muestran en el panel de salida y pueden vincularse directamente con el archivo y la linea correspondientes.

---

## Modificar un proyecto C/C++ desde el IDE

Esta ruta sirve para cambiar el programa que se compila para Windows, no el codigo de la aplicacion Android. Un proyecto tipico puede organizarse asi:

```text
MiProyecto/
  project.json
  src/
    main.cpp
    Renderer.cpp
  include/
    Renderer.h
  assets/
  build/
```

1. Crea un proyecto o importa una carpeta/ZIP desde el panel **Files**. Los proyectos se guardan bajo `Descargas/WinlatorIDE/projects/`.
2. Abre `src/main.cpp` o selecciona otro archivo desde el arbol. Usa **Settings** para elegir el `entryPoint`, los directorios de inclusion y las opciones de compilacion/enlace.
3. Para compilar varios archivos, activa **Compilar todos los archivos C/C++**. El compilador acepta `.c`, `.cpp`, `.cc` y `.cxx`; los encabezados se incluyen desde el codigo y no se compilan como unidades independientes.
4. Pulsa **BUILD** primero para compilar sin ejecutar. Si termina correctamente, usa **RUN** y selecciona consola o modo grafico.
5. Si el proyecto usa una biblioteca externa, coloca sus archivos en el proyecto y configura las rutas/opciones necesarias, por ejemplo `-Iinclude`, `-Llib` y `-lmiBiblioteca`. La disponibilidad y compatibilidad de cada biblioteca dependen de que este preparada para TDM-GCC/Wine y el contenedor elegido.

Cuando se desactiva la compilacion de todas las fuentes, se compila el punto de entrada seleccionado. Esto es util si hay fuentes de ejemplo que definen otro `main()`. `project.json` almacena `name`, `entryPoint`, `compileAllCpp`, `includeDirs`, `compilerFlags`, `linkerFlags`, `projectType` y `runMode`; se puede editar desde **Settings** o inspeccionar desde el almacenamiento del proyecto. Los objetos y archivos de respuesta se regeneran en `build/.winlator/`.

---

## Ejecucion grafica y diagnosticos

En modo grafico, el IDE compila y ejecuta el programa dentro de la misma sesion XServer, usando el escritorio de Explorer del contenedor. La sesion permanece abierta mientras el programa invitado siga ejecutandose; al terminar, el IDE vuelve al editor.

Para un proyecto Raylib, selecciona el tipo **Raylib**, el modo **Grafico** y configura el punto de entrada, las bibliotecas y las banderas del linker que requiera tu distribucion de Raylib. Por ejemplo, un proyecto con `libraylib.a` en la carpeta raiz puede necesitar:

```text
-L. -lraylib -lopengl32 -lgdi32 -lwinmm
```

Para una ejecucion grafica de un proyecto Raylib con VirGL, el IDE solicita a Mesa un contexto OpenGL 3.3. Este ajuste no se aplica a otros tipos de proyecto o drivers. Si el contenedor define `MESA_GL_VERSION_OVERRIDE`, ese valor personalizado tiene prioridad.

La informacion de renderer, vendor y version de OpenGL se consulta mediante EGL. La deteccion tiene un limite de espera de dos segundos; si no se completa, se registra el error y se continua sin bloquear la deteccion indefinidamente. Los contenedores nuevos eligen Turnip cuando el renderer coincide con Adreno 6xx y VirGL en los demas casos. El driver puede cambiarse manualmente desde la configuracion del contenedor.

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

## Control de ejecucion y recuperacion

Las operaciones BUILD/RUN se coordinan para impedir compilaciones simultaneas y observar los marcadores de compilacion y ejecucion. Los limites predeterminados son 180 segundos para compilar, 45 segundos para esperar la finalizacion de una ejecucion de consola y un maximo de seguridad de 300 segundos para la ejecucion grafica. Estos limites detectan sesiones que dejaron de responder y no son una medida del rendimiento del programa.

Si Winlator vuelve al editor antes de que se escriba el marcador de finalizacion, el estado se muestra como desconocido y se puede liberar el bloqueo desde el dialogo de recuperacion. La cancelacion y liberacion segura no terminan PRoot ni XServer; puede ser necesario cerrar manualmente el programa invitado que sigue activo.

---

## Versionado y plataforma Android

La etiqueta publica de esta beta no debe confundirse con los metadatos internos del APK:

| Dato | Valor |
|---|---|
| Release publico | `v0.0.3-beta` |
| `applicationId` | `com.winlator.ide` |
| `versionName` / `versionCode` de Android | `0.0.3` / `17` |
| ABI incluida | `arm64-v8a` |
| `minSdk` / `targetSdk` | API 26 / API 28 |
| `compileSdk` | API 30 |
| Variante del APK publicado | `debug` |

## Compilar el proyecto desde codigo fuente

### Requisitos de desarrollo

- Android Gradle Plugin 7.4.2 y Gradle Wrapper 7.6.4.
- Android SDK Platform 30.
- Android NDK `22.1.7171670`.
- CMake `3.22.1`.
- JDK 11, compatible con Android Gradle Plugin 7.4.2 y Gradle 7.6.4.
- Conexion a Internet en la primera compilacion para que Gradle descargue las dependencias Android declaradas en [`app/build.gradle`](app/build.gradle).

La aplicacion combina componentes AndroidX y Material, Sora Editor con resaltado TextMate, DocumentFile para acceso SAF y bibliotecas de compresion. El codigo nativo se construye mediante CMake y el NDK; TDM-GCC es el compilador C/C++ que se instala dentro del entorno Winlator para los proyectos del usuario.

### Construccion

Desde Windows:

```bat
.\gradlew.bat :app:assembleDebug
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
    assets/ide/textmate/    Gramaticas, configuracion y tema del editor
    cpp/                    Biblioteca nativa Android y modulos C/C++
      CMakeLists.txt        Configuracion de la biblioteca nativa
      xr/ winlator/         Integracion JNI, renderizado y XServer
      proot/ virglrenderer/ OpenXR-SDK/ midihandler/
    java/com/winlator/      Actividades, fragmentos y logica Android
      ide/                  Modelo, importador, arbol y compilador de proyectos
      core/                 Instaladores, archivos y utilidades
      container/            Modelos y gestion de contenedores
    res/layout/             Pantallas y dialogos XML
    res/values/             Textos, colores, estilos y listas
  build.gradle
build.gradle
settings.gradle
```

---

## Como modificar el codigo de la aplicacion

La app esta escrita principalmente en Java y Android XML. Los programas C/C++ del usuario se compilan dentro de Winlator; no son los mismos fuentes que forman la biblioteca nativa Android `libwinlator.so`.

| Si quieres cambiar... | Empieza por... |
|---|---|
| Editor, importacion SAF, pestañas, ajustes, ejecucion y logs | [`EditorActivity.java`](app/src/main/java/com/winlator/EditorActivity.java) |
| Formato de `project.json`, valores predeterminados y deteccion de entry point | [`IdeProject.java`](app/src/main/java/com/winlator/ide/IdeProject.java) |
| Importacion de carpetas/ZIP, validacion de rutas y limites | [`ProjectImportManager.java`](app/src/main/java/com/winlator/ide/ProjectImportManager.java) |
| Busqueda de fuentes, objetos, flags y comandos de build/run | [`ProjectBuildManager.java`](app/src/main/java/com/winlator/ide/ProjectBuildManager.java) |
| Filas del arbol lateral y expansion de carpetas | [`ProjectTreeAdapter.java`](app/src/main/java/com/winlator/ide/ProjectTreeAdapter.java) |
| Pantalla del editor | [`activity_editor.xml`](app/src/main/res/layout/activity_editor.xml) |
| Etiquetas y mensajes visibles | [`strings.xml`](app/src/main/res/values/strings.xml) |
| Paleta, estilos y opciones de listas | [`colors.xml`](app/src/main/res/values/colors.xml), [`styles.xml`](app/src/main/res/values/styles.xml), [`arrays.xml`](app/src/main/res/values/arrays.xml) |
| Editor de contenedores, preferencias y pantalla principal | [`ContainerDetailFragment.java`](app/src/main/java/com/winlator/ContainerDetailFragment.java), [`SettingsFragment.java`](app/src/main/java/com/winlator/SettingsFragment.java), [`MainActivity.java`](app/src/main/java/com/winlator/MainActivity.java) |
| Resaltado de C/C++ | [`app/src/main/assets/ide/textmate/`](app/src/main/assets/ide/textmate/) |
| Version Android, SDK, ABI, NDK, CMake y dependencias | [`app/build.gradle`](app/build.gradle) |
| Fuentes nativas y bibliotecas enlazadas | [`CMakeLists.txt`](app/src/main/cpp/CMakeLists.txt) y subdirectorios de `app/src/main/cpp/` |

Flujo recomendado para implementar un cambio:

1. Identifica si el comportamiento pertenece a la interfaz, el modelo del proyecto, el importador, el build manager o el codigo nativo. Mantén validaciones y limites cerca de la operacion que los necesita.
2. Si agregas una opcion de interfaz, actualiza el layout y conecta su comportamiento en la actividad; coloca el texto del usuario en `res/values/strings.xml` en vez de dejarlo fijo en el codigo.
3. Si cambias el formato de `project.json`, sincroniza lectura/escritura en `IdeProject`, la pantalla Settings y el uso de los valores en `ProjectBuildManager`. Considera tambien proyectos existentes que no tengan el nuevo campo.
4. Si agregas una dependencia Android, declarala en `app/build.gradle`; los repositorios configurados para el proyecto estan en `settings.gradle`. Para una biblioteca nativa, actualiza tambien el CMake correspondiente y conserva su ABI y licencias.
5. Compila desde la raiz del repositorio:

   ```bat
   .\gradlew.bat :app:assembleDebug
   ```

   El APK se genera en `app\build\outputs\apk\debug\app-debug.apk`. Si hay un dispositivo conectado y autorizado por ADB, puedes instalar la variante debug con `.\gradlew.bat :app:installDebug`.

La compilacion Gradle valida recursos, codigo Java y bibliotecas nativas, pero no sustituye las pruebas en Winlator. Para cambios de importacion prueba carpeta y ZIP; para cambios de compilacion prueba C y C++ multifichero, BUILD y RUN; para cambios graficos valida en un contenedor y driver compatibles. No hay una suite propia de pruebas Android en `app/src/test` actualmente.

La version interna del APK, los SDK/ABI y las dependencias se cambian en `app/build.gradle`. Si tambien cambia la version publica, actualiza de forma coordinada el badge, los enlaces y la tabla de versionado de este README. El arbol incluye codigo de terceros en directorios como `proot`, `virglrenderer` y `OpenXR-SDK`; modificalo solo cuando sea necesario y respeta sus licencias.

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

**Ray Winlator IDE C++ Beta 0.0.3**

Esta beta incluye el flujo grafico de Run en una sesion XServer, el ajuste OpenGL 3.3 para Raylib con VirGL, un tema oscuro renovado, exportacion de proyectos ZIP, copia de recursos a `build/`, valores predeterminados de enlace para Raylib y control de estado con watchdog para BUILD/RUN. La deteccion EGL y la seleccion inicial de driver Turnip/VirGL permanecen disponibles; esto no certifica compatibilidad para GPU, bibliotecas o aplicaciones concretas.

---

## Licencia

Este proyecto esta distribuido bajo la licencia MIT. Consulta el archivo [LICENSE](LICENSE).

Winlator y los componentes de terceros incluidos conservan sus respectivas licencias y marcas.

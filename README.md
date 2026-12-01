# Folio

Gestor de archivos para Android de **RonnDu Corp.**

## Compilar en GitHub (sin instalar nada)
1. Crea un repositorio nuevo en GitHub y sube **todo el contenido** de esta carpeta (incluida la carpeta oculta `.github`).
2. Entra en la pestaña **Actions**. La compilación arranca sola con cada subida (o pulsa *Compilar Folio → Run workflow*).
3. Cuando termine, abre la ejecución y descarga **Folio-APK** (abajo, en *Artifacts*). Dentro está el `.apk`.
4. En el teléfono instala el APK y concede "Acceso a todos los archivos" cuando Folio lo pida.

## Versión
- Se muestra en **Ajustes → Información** y en **Acerca de**, junto con el propietario.
- Cada compilación sube sola: `1.0.1`, `1.0.2`, `1.0.3`…
- Para cambiar el principio (por ejemplo `1.1`), edita `folioVersion` en `gradle.properties`.

## Nubes
Folio usa el selector del sistema: conecta Google Drive, OneDrive, Dropbox, etc. si su app está instalada en el teléfono.

## Novedades
- Iconos vectoriales propios con degradados (sin emojis).
- Aplicaciones: lista de apps instaladas (abrir, info, desinstalar, copiar o compartir APK) y archivos APK.
- Reproductor propio de audio (lista, repetir, siguiente/anterior) y de video (pantalla completa).
- Nube: Google Drive, OneDrive, Dropbox, MEGA, Box y pCloud (requieren su app instalada).
- Análisis: porcentaje, categorías, aplicaciones (con acceso de uso) y limpieza de caché.

## Versión actual
- Miniaturas en el listado: imágenes, carátulas de audio, fotogramas de video e iconos de APK.
- Vistas: lista, cuadrícula y detalles (menú ⋮ → Vista).
- Visor de imágenes propio con zoom, arrastre y deslizar para cambiar de foto.
- Orden de archivos y de aplicaciones (nombre, tamaño, fechas, tipo).

## Última versión
- Panel "Vista y orden" (icono de ajustes en la barra): lista, cuadrícula, detalles, miniaturas pequeñas/grandes, ocultar nombres, agrupar por fecha o tipo, orden y "Aplicar a todas las carpetas".
- Migas de pan clicables (Inicio › Android › data).
- Android/data y Android/obb: acceso por permiso del sistema en Android 11 y 12. En Android 13 o superior el sistema lo bloquea para todas las apps.
- Iconos premium con degradado, brillo, relieve y sombra de color.

## Cambios recientes
- Iconos: glifos de Material Design Icons (Apache-2.0) sobre los mosaicos de color.
- Android/data y Android/obb en Android 13+: lista de apps con su icono y permiso por app (el sistema pide permiso por carpeta).
- Selección como en Gestor+: contador n/m, seleccionar todo, invertir, y "Ver más" (compartir, comprimir/descomprimir ZIP, propiedades, abrir con/como, favoritos, acceso directo, ocultar, copiar ruta).
- Miniaturas de video con icono de reproducción.

## v1.1.0
- Interfaz nueva: tarjeta de almacenamiento con anillo, categorías en tarjetas, recientes con miniaturas, ubicaciones; barra inferior flotante, migas de pan en tarjeta, menú lateral con cabecera.
- Iconos tonales con glifos de Material Design Icons.
- 10 temas con degradado (Aurora, Atardecer, Océano profundo, Esmeralda, Carmesí y negro, Medianoche, Fuego, Grafito dorado, Lavanda, Amanecer) y selector con vista previa.
- Propiedades completas (tipo, ubicación, tamaño, fechas, permisos y metadatos de imagen, audio, video y APK) con botón "Abrir ubicación"; icono de propiedades en la barra al seleccionar.
- La versión de la app es la del zip: la app muestra "1.1.0" en Acerca de y en el menú lateral.

## v1.2.0
- Reproductor de audio con carátula (imagen incrustada del mp3 o cover.jpg/folder.jpg de la carpeta), título, artista y álbum; el fondo toma el color de la carátula. Las miniaturas de audio también usan la portada de la carpeta.
- Remoto: servidores FTP, SFTP y WebDAV (Nextcloud, Synology, Box, pCloud...). Explorar, abrir, descargar a Descargas/Folio, subir, crear carpetas, renombrar y eliminar.
- Acceso desde PC: servidor web local con PIN. Desde el navegador del PC se puede navegar, ver, descargar archivos o carpetas en ZIP, subir, crear, renombrar y eliminar.
- Papelera: restaurar a la ubicación original y vaciar papelera.
- Búsqueda en todo el almacenamiento (archivos y carpetas).

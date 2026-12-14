# Limpiador (Android 8 o superior)

## Descargar la app
Cada cambio en la rama `main` crea el APK automáticamente. Desde el celular,
abre la sección "Releases" de este repositorio, toca `Limpiador.apk` y permite
"instalar apps desconocidas". Para instalar una versión nueva, desinstala antes
la anterior (cada compilación usa una firma de prueba distinta).

## Uso
Analizar > dar el permiso > volver y tocar Analizar > revisar con "Ver" >
"Limpiar lo marcado".

## Qué borra
- .tmp, .temp, .log y descargas incompletas con más de 24 horas sin cambios
- miniaturas (se vuelven a generar), Thumbs.db y .DS_Store
- carpetas vacías (nunca las principales)
- APK de la carpeta Download, solo si marcas esa casilla
- caché de las apps: botón aparte, Android 11 o superior (según el fabricante)

No toca fotos, videos, documentos, copias .bak ni la carpeta `Android`.

## Límites
Android no permite que una app entre en los datos privados de otras, así que
ninguna app puede borrar "todo lo innecesario". Para publicarla en Google Play
habría que justificar el permiso de acceso a todos los archivos, y Google suele
rechazarlo en apps de limpieza.

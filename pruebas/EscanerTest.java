package com.ejemplo.limpiador;

import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

/** javac -d out app/src/main/java/com/ejemplo/limpiador/Escaner.java pruebas/EscanerTest.java
 *  java -cp out com.ejemplo.limpiador.EscanerTest */
public class EscanerTest {
    static File raiz;

    static File crear(File base, String ruta, boolean antiguo) throws Exception {
        File f = new File(base, ruta);
        f.getParentFile().mkdirs();
        Files.write(f.toPath(), new byte[10]);
        if (antiguo) f.setLastModified(System.currentTimeMillis() - 3L * 86_400_000);
        return f;
    }

    static void exigir(boolean condicion, String mensaje) {
        if (!condicion) throw new AssertionError(mensaje);
    }

    public static void main(String[] args) throws Exception {
        raiz = Files.createTempDirectory("sd").toFile();
        File fuera = Files.createTempDirectory("fuera").toFile();

        String[] basura = {"Documents/a.tmp", "Documents/b.TEMP", "Download/v.crdownload",
                "Download/w.part", "x/app.log", "DCIM/.thumbnails/1.jpg", "Pictures/Thumbs.db"};
        String[] valiosos = {"DCIM/foto.jpg", "Documents/tesis.docx", "Documents/copia.bak",
                "DCIM/.thumbnails/.nomedia", "Android/data/app/c.tmp", "Backups/app.apk"};
        for (String r : basura) crear(raiz, r, true);
        for (String r : valiosos) crear(raiz, r, true);
        File reciente = crear(raiz, "Documents/nuevo.tmp", false);
        File instalador = crear(raiz, "Download/juego.apk", true);
        File externo = crear(fuera, "secreto.tmp", true);
        Files.createSymbolicLink(new File(raiz, "enlace").toPath(), fuera.toPath());
        File vacia = new File(raiz, "x/vacia");
        vacia.mkdirs();
        File principal = new File(raiz, "Music");
        principal.mkdirs();
        File cambiado = crear(raiz, "x/cambiado.tmp", true);

        Escaner e = new Escaner(raiz);
        Map<Escaner.Categoria, List<File>> h = e.escanear();
        cambiado.setLastModified(System.currentTimeMillis()); // se usó tras el análisis

        Escaner.Resultado r = new Escaner.Resultado();
        for (Escaner.Categoria c : Escaner.Categoria.values()) {
            if (c.marcadaPorDefecto) e.borrar(c, h.get(c), r);
        }

        for (String ruta : basura) exigir(!new File(raiz, ruta).exists(), "quedó " + ruta);
        for (String ruta : valiosos) exigir(new File(raiz, ruta).exists(), "se borró " + ruta);
        exigir(reciente.exists(), "se borró un temporal reciente");
        exigir(cambiado.exists(), "se borró un archivo modificado tras analizar");
        exigir(instalador.exists(), "se borró un APK sin marcar");
        exigir(externo.exists(), "se siguió un enlace fuera del almacenamiento");
        exigir(!vacia.exists(), "quedó la carpeta vacía");
        exigir(principal.exists(), "se borró una carpeta principal");
        exigir(r.borrados == basura.length + 1 && r.fallidos == 0, "conteo: " + r.borrados);
        exigir(r.bytes == 10L * basura.length, "bytes: " + r.bytes);
        System.out.println("OK: " + r.borrados + " borrados, todo lo demás intacto");
    }
}

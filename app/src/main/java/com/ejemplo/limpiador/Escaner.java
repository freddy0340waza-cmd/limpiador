package com.ejemplo.limpiador;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Decide qué es basura y la borra. No usa nada de Android,
 * así se puede probar en cualquier computadora.
 */
public final class Escaner {

    public enum Categoria {
        TEMPORALES("Archivos temporales", true),
        DESCARGAS("Descargas incompletas", true),
        REGISTROS("Registros (.log)", true),
        MINIATURAS("Miniaturas en caché", true),
        CARPETAS_VACIAS("Carpetas vacías", true),
        // Desmarcada: quizá quieras conservar algún instalador.
        INSTALADORES("Instaladores APK en Descargas", false);

        public final String titulo;
        public final boolean marcadaPorDefecto;

        Categoria(String titulo, boolean marcada) {
            this.titulo = titulo;
            this.marcadaPorDefecto = marcada;
        }
    }

    public static final class Resultado {
        public int borrados;
        public int fallidos;
        public long bytes;
    }

    /** Un archivo reciente puede estar en uso: se espera 24 horas. */
    static final long ANTIGUEDAD_MINIMA_MS = 24L * 60 * 60 * 1000;

    private final File raiz;

    public Escaner(File raiz) {
        this.raiz = raiz;
    }

    public Map<Categoria, List<File>> escanear() {
        Map<Categoria, List<File>> hallados = new EnumMap<>(Categoria.class);
        for (Categoria c : Categoria.values()) hallados.put(c, new ArrayList<>());
        recorrer(raiz, 0, hallados);
        return hallados;
    }

    private void recorrer(File carpeta, int nivel, Map<Categoria, List<File>> hallados) {
        File[] hijos = carpeta.listFiles();
        if (hijos == null) return; // sin permiso o ya no existe
        for (File f : hijos) {
            if (Files.isSymbolicLink(f.toPath())) continue;
            // Android/ guarda datos privados de las apps: no se toca.
            if (nivel == 0 && f.getName().equalsIgnoreCase("Android")) continue;
            Categoria c = clasificar(f);
            if (c != null) hallados.get(c).add(f);
            if (f.isDirectory()) recorrer(f, nivel + 1, hallados);
        }
    }

    /** Devuelve la categoría del archivo, o null si hay que conservarlo. */
    Categoria clasificar(File f) {
        String ruta = rutaRelativa(f);
        if (ruta == null) return null;
        String[] partes = ruta.split("/");
        if (partes[0].equalsIgnoreCase("Android")) return null;

        if (f.isDirectory()) {
            // Las carpetas principales (DCIM, Download...) se conservan.
            String[] dentro = f.list();
            return partes.length > 1 && dentro != null && dentro.length == 0
                    ? Categoria.CARPETAS_VACIAS : null;
        }
        if (!f.isFile()) return null;

        String nombre = f.getName().toLowerCase(Locale.ROOT);
        // .nomedia oculta carpetas de la galería: borrarlo es un problema.
        if (nombre.equals(".nomedia")) return null;

        for (int i = 0; i < partes.length - 1; i++) {
            if (partes[i].equalsIgnoreCase(".thumbnails")) return Categoria.MINIATURAS;
        }
        if (nombre.endsWith(".apk")) {
            return partes.length > 1 && partes[0].equalsIgnoreCase("Download")
                    ? Categoria.INSTALADORES : null;
        }
        if (nombre.equals("thumbs.db") || nombre.equals(".ds_store")) return Categoria.TEMPORALES;

        if (System.currentTimeMillis() - f.lastModified() < ANTIGUEDAD_MINIMA_MS) return null;

        if (nombre.endsWith(".tmp") || nombre.endsWith(".temp")) return Categoria.TEMPORALES;
        if (nombre.endsWith(".crdownload") || nombre.endsWith(".part")
                || nombre.endsWith(".partial")) return Categoria.DESCARGAS;
        if (nombre.endsWith(".log")) return Categoria.REGISTROS;
        return null;
    }

    private String rutaRelativa(File f) {
        try {
            String base = raiz.getCanonicalPath() + File.separator;
            String ruta = f.getCanonicalPath();
            if (!ruta.startsWith(base)) return null; // fuera del almacenamiento
            return ruta.substring(base.length()).replace(File.separatorChar, '/');
        } catch (IOException e) {
            return null;
        }
    }

    /** Borra solo lo que sigue cumpliendo la regla en este momento. */
    public Resultado borrar(Categoria categoria, List<File> archivos, Resultado r) {
        for (File f : archivos) {
            if (Files.isSymbolicLink(f.toPath()) || clasificar(f) != categoria) continue;
            long tamano = f.isFile() ? f.length() : 0;
            if (f.delete()) {
                r.borrados++;
                r.bytes += tamano;
            } else {
                r.fallidos++;
            }
        }
        return r;
    }

    public static long pesoTotal(List<File> archivos) {
        long total = 0;
        for (File f : archivos) if (f.isFile()) total += f.length();
        return total;
    }
}

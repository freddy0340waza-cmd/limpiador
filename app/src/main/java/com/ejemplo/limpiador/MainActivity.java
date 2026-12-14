package com.ejemplo.limpiador;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.provider.Settings;
import android.text.format.Formatter;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final int PEDIR_PERMISO = 1;
    private static final int PEDIR_CACHE = 2;

    private final ExecutorService hilo = Executors.newSingleThreadExecutor();
    private final Map<Escaner.Categoria, CheckBox> casillas =
            new EnumMap<>(Escaner.Categoria.class);

    private Escaner escaner;
    private Map<Escaner.Categoria, List<File>> hallados;
    private TextView estado;
    private LinearLayout lista;
    private Button analizar;
    private Button limpiar;
    private Button cache;

    @Override
    protected void onCreate(Bundle guardado) {
        super.onCreate(guardado);
        escaner = new Escaner(Environment.getExternalStorageDirectory());

        LinearLayout columna = new LinearLayout(this);
        columna.setOrientation(LinearLayout.VERTICAL);
        int margen = (int) (20 * getResources().getDisplayMetrics().density);
        columna.setPadding(margen, margen, margen, margen);

        TextView titulo = new TextView(this);
        titulo.setText("Limpiador");
        titulo.setTextSize(28);
        columna.addView(titulo);

        estado = new TextView(this);
        estado.setTextSize(16);
        estado.setText("Toca Analizar. No se borra nada sin tu confirmación.");
        columna.addView(estado);

        analizar = boton(columna, "Analizar", v -> analizar());
        lista = new LinearLayout(this);
        lista.setOrientation(LinearLayout.VERTICAL);
        columna.addView(lista);
        limpiar = boton(columna, "Limpiar lo marcado", v -> confirmar());
        limpiar.setEnabled(false);
        cache = boton(columna, "Vaciar caché de las apps", v -> vaciarCache());

        ScrollView desplazable = new ScrollView(this);
        desplazable.addView(columna);
        FrameLayout marco = new FrameLayout(this);
        marco.setFitsSystemWindows(true);
        marco.addView(desplazable);
        setContentView(marco);
    }

    @Override
    protected void onDestroy() {
        hilo.shutdown();
        super.onDestroy();
    }

    private Button boton(LinearLayout padre, String texto, View.OnClickListener accion) {
        Button b = new Button(this);
        b.setText(texto);
        b.setOnClickListener(accion);
        padre.addView(b);
        return b;
    }

    // ---------- permisos ----------

    private boolean tienePermiso() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void pedirPermiso() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            estado.setText("Activa el permiso para Limpiador, vuelve y toca el botón otra vez.");
            try {
                startActivity(new Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName())));
            } catch (ActivityNotFoundException e) {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        } else {
            estado.setText("Acepta el permiso y toca el botón otra vez.");
            requestPermissions(new String[] {
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE}, PEDIR_PERMISO);
        }
    }

    // ---------- análisis y limpieza ----------

    private void ocupado(boolean si) {
        analizar.setEnabled(!si);
        cache.setEnabled(!si);
        if (si) limpiar.setEnabled(false);
    }

    private void analizar() {
        if (!tienePermiso()) {
            pedirPermiso();
            return;
        }
        ocupado(true);
        lista.removeAllViews();
        casillas.clear();
        estado.setText("Analizando…");
        hilo.execute(() -> {
            Map<Escaner.Categoria, List<File>> nuevo = escaner.escanear();
            runOnUiThread(() -> mostrar(nuevo));
        });
    }

    private void mostrar(Map<Escaner.Categoria, List<File>> nuevo) {
        if (isDestroyed()) return;
        hallados = nuevo;
        ocupado(false);
        int cantidad = 0;
        long peso = 0;
        for (Escaner.Categoria c : Escaner.Categoria.values()) {
            List<File> archivos = hallados.get(c);
            if (archivos.isEmpty()) continue;
            long bytes = Escaner.pesoTotal(archivos);
            cantidad += archivos.size();
            peso += bytes;

            CheckBox casilla = new CheckBox(this);
            casilla.setText(c.titulo + ": " + archivos.size() + " ("
                    + Formatter.formatFileSize(this, bytes) + ")");
            casilla.setChecked(c.marcadaPorDefecto);
            casillas.put(c, casilla);
            lista.addView(casilla);
            boton(lista, "Ver " + c.titulo.toLowerCase(), v -> verArchivos(c));
        }
        limpiar.setEnabled(cantidad > 0);
        estado.setText(cantidad == 0
                ? "No se encontraron archivos para borrar."
                : "Encontrados: " + cantidad + " elementos, "
                        + Formatter.formatFileSize(this, peso));
    }

    private void verArchivos(Escaner.Categoria c) {
        List<File> archivos = hallados.get(c);
        StringBuilder texto = new StringBuilder();
        int tope = Math.min(archivos.size(), 200);
        for (int i = 0; i < tope; i++) {
            texto.append(archivos.get(i).getAbsolutePath()).append("\n\n");
        }
        if (archivos.size() > tope) {
            texto.append("… y ").append(archivos.size() - tope).append(" más.");
        }
        new AlertDialog.Builder(this)
                .setTitle(c.titulo)
                .setMessage(texto.toString())
                .setPositiveButton("Cerrar", null)
                .show();
    }

    private void confirmar() {
        List<Escaner.Categoria> elegidas = new ArrayList<>();
        int cantidad = 0;
        for (Map.Entry<Escaner.Categoria, CheckBox> e : casillas.entrySet()) {
            if (e.getValue().isChecked()) {
                elegidas.add(e.getKey());
                cantidad += hallados.get(e.getKey()).size();
            }
        }
        if (elegidas.isEmpty()) {
            estado.setText("Marca al menos una categoría.");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("¿Borrar " + cantidad + " elementos?")
                .setMessage("Se borran para siempre; no van a la papelera.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Borrar", (d, w) -> borrar(elegidas))
                .show();
    }

    private void borrar(List<Escaner.Categoria> elegidas) {
        ocupado(true);
        estado.setText("Limpiando…");
        Map<Escaner.Categoria, List<File>> actual = hallados;
        hilo.execute(() -> {
            Escaner.Resultado r = new Escaner.Resultado();
            for (Escaner.Categoria c : elegidas) escaner.borrar(c, actual.get(c), r);
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                ocupado(false);
                lista.removeAllViews();
                casillas.clear();
                estado.setText("Borrados: " + r.borrados + ". Liberado: "
                        + Formatter.formatFileSize(this, r.bytes)
                        + (r.fallidos > 0 ? ". No se pudo borrar: " + r.fallidos : ""));
            });
        });
    }

    // ---------- caché de otras apps ----------

    private void vaciarCache() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!tienePermiso()) {
                pedirPermiso();
                return;
            }
            try {
                // Android muestra su propia ventana de confirmación.
                startActivityForResult(
                        new Intent(StorageManager.ACTION_CLEAR_APP_CACHE), PEDIR_CACHE);
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                // Algunos fabricantes no la incluyen: se abre Ajustes.
            }
        }
        estado.setText("Borra la caché desde los ajustes de almacenamiento.");
        startActivity(new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS));
    }

    @Override
    protected void onActivityResult(int codigo, int resultado, Intent datos) {
        super.onActivityResult(codigo, resultado, datos);
        if (codigo == PEDIR_CACHE) {
            estado.setText(resultado == RESULT_OK
                    ? "Caché de las apps vaciada."
                    : "No se vació la caché.");
        }
    }
}

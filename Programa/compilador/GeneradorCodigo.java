package compilador;

import java.io.PrintWriter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/*
 * GeneradorCodigo - Crea temporales y etiquetas y arma el archivo de codigo intermedio.
 *
 * OBJETIVO      : centralizar todo lo que necesita la generacion de codigo de tres
 *                 direcciones: nombres nuevos de temporales y de etiquetas,
 *                 la pila de ciclos abiertos y la lista final de instrucciones que se escribe en el archivo.
 * ENTRADA       : llamadas desde AnalizadorExpresiones y desde las acciones de terminales.cup.
 * SALIDA        : el archivo codigo_intermedio.txt (lo escribe Main con escribir()).
 * RESTRICCIONES : - El codigo de cada sentencia se arma como una lista de String y se va
 *                   juntando de abajo hacia arriba (el parser es LR, ascendente).
 *                 - Solo se escribe el archivo si el programa no tiene errores (Main lo decide).
 */
public class GeneradorCodigo {

    /* Contadores para que cada temporal y cada etiqueta tenga un nombre unico */
    private int contadorTemporales = 0;
    private int contadorEtiquetas = 0;

    /* Ciclos abiertos (while/for): el tope es el ciclo mas interno, al que sale un break */
    private final Deque<Ciclo> ciclos = new ArrayDeque<>();

    /* Codigo de las declaraciones globales */
    private final List<String> codigoGlobal = new ArrayList<>();

    /* Codigo de las funciones y de principal, en el orden en que aparecen */
    private final List<String> codigoFunciones = new ArrayList<>();

    // ======================================================================
    // Temporales y etiquetas
    // ======================================================================

    /* nuevoTemporal - Devuelve un nombre de temporal sin usar (t1, t2, ...) */
    public String nuevoTemporal() { return "t" + (++contadorTemporales); }

    /* nuevaEtiqueta - Devuelve un nombre de etiqueta sin usar (L1, L2, ...) */
    public String nuevaEtiqueta() { return "L" + (++contadorEtiquetas); }

    // ======================================================================
    // Ciclos (para break)
    // ======================================================================

    /*
     * abrirCiclo - Se llama al leer "while" o "for", ANTES de su condicion y su cuerpo.
     * SALIDA : el Ciclo con sus etiquetas ya creadas; queda en el tope de la pila para que
     *          un break dentro del cuerpo sepa a que etiqueta saltar.
     */
    public Ciclo abrirCiclo() {
        Ciclo ciclo = new Ciclo(nuevaEtiqueta(), nuevaEtiqueta(), nuevaEtiqueta());
        ciclos.push(ciclo);
        return ciclo;
    }

    /* cerrarCiclo - Se llama al terminar el while/for: saca el ciclo de la pila */
    public void cerrarCiclo() { if (!ciclos.isEmpty()) ciclos.pop(); }

    /* cicloActual - El ciclo mas interno, o null si no hay ninguno abierto */
    public Ciclo cicloActual() { return ciclos.peek(); }

    // ======================================================================
    // Armar el archivo
    // ======================================================================

    /* agregarGlobal - Codigo de una declaracion global (global_int x y su valor inicial) */
    public void agregarGlobal(List<String> codigo) {
        if (codigo != null) codigoGlobal.addAll(codigo);
    }

    /*
     * agregarFuncion - Agrega una funcion completa con el formato del anexo:
     *                      int_suma:
     *                      param_int a          (un param_ por cada parametro, en orden)
     *                      param_int b
     *                      ... cuerpo ...
     *                      int_suma_end:
     * ENTRADA : tipo de retorno, nombre, parametros (Simbolo con nombre y tipo) y el
     *           codigo del cuerpo (lista de instrucciones).
     */
    public void agregarFuncion(Tipo tipo, String nombre, List<Simbolo> parametros, List<String> cuerpo) {
        String etiqueta = (tipo == null ? "void" : tipo.nombre) + "_" + nombre;
        codigoFunciones.add(etiqueta + ":");
        if (parametros != null)
            for (Simbolo parametro : parametros)
                codigoFunciones.add("param_" + parametro.tipo.nombre + " " + parametro.nombre);
        if (cuerpo != null)
            for (String instruccion : cuerpo) codigoFunciones.add(instruccion);
        codigoFunciones.add(etiqueta + "_end:");
        codigoFunciones.add("");
    }

    /*
     * escribir - Escribe el codigo intermedio completo.
     * FORMATO : las etiquetas (terminan en ':') van pegadas al margen y las instrucciones
     *           con sangria, para que se lea facil.
     * NOTA    : antes de escribir se renumeran los temporales y las etiquetas en el orden
     *           en que aparecen (ver renumerar).
     */
    public void escribir(PrintWriter out) {
        List<String> todo = new ArrayList<>();
        if (!codigoGlobal.isEmpty()) {
            todo.add("global:");
            todo.addAll(codigoGlobal);
            todo.add("global_end:");
            todo.add("");
        }
        todo.addAll(codigoFunciones);

        out.println("==== CODIGO INTERMEDIO (tres direcciones) ====");
        out.println();
        for (String instruccion : renumerar(todo)) out.println(formato(instruccion));
    }

    /*
     * renumerar - Cambia los nombres de temporales (t7) y etiquetas (L3) para que queden
     *             en orden de aparicion: t1, t2, t3... y L1, L2, L3...
     * POR QUE   : el parser es ascendente y crea algunos nombres antes de tiempo. Por ejemplo,
     *             en un for la actualizacion (i++) se lee antes que el cuerpo, pero su codigo
     *             va despues del cuerpo; y la etiqueta de salida de un if se crea antes que
     *             las de sus ramas. El codigo ya era correcto (cada nombre es unico), pero asi
     *             se lee de arriba hacia abajo sin saltos raros en la numeracion.
     * ENTRADA   : todas las instrucciones del archivo.
     * SALIDA    : las mismas instrucciones con los nombres cambiados. Lo que esta dentro de
     *             comillas (cadenas y caracteres) no se toca.
     */
    private List<String> renumerar(List<String> instrucciones) {
        Map<String, String> temporales = new HashMap<>();
        Map<String, String> etiquetas = new HashMap<>();
        List<String> resultado = new ArrayList<>();
        for (String instruccion : instrucciones) {
            StringBuilder nueva = new StringBuilder();
            int i = 0;
            while (i < instruccion.length()) {
                char c = instruccion.charAt(i);
                if (c == '"' || c == '\'') {                        // literal: se copia igual
                    int cierre = instruccion.indexOf(c, i + 1);
                    if (cierre < 0) cierre = instruccion.length() - 1;
                    nueva.append(instruccion, i, cierre + 1);
                    i = cierre + 1;
                } else if (Character.isLetterOrDigit(c) || c == '_') {   // una palabra completa
                    int fin = i;
                    while (fin < instruccion.length()
                            && (Character.isLetterOrDigit(instruccion.charAt(fin)) || instruccion.charAt(fin) == '_'))
                        fin++;
                    String palabra = instruccion.substring(i, fin);
                    if (palabra.matches("t\\d+"))
                        palabra = temporales.computeIfAbsent(palabra, k -> "t" + (temporales.size() + 1));
                    else if (palabra.matches("L\\d+"))
                        palabra = etiquetas.computeIfAbsent(palabra, k -> "L" + (etiquetas.size() + 1));
                    nueva.append(palabra);
                    i = fin;
                } else {
                    nueva.append(c);
                    i++;
                }
            }
            resultado.add(nueva.toString());
        }
        return resultado;
    }

    /* Las etiquetas sin sangria, todo lo demas con 4 espacios */
    private String formato(String instruccion) {
        return (instruccion.isEmpty() || instruccion.endsWith(":")) ? instruccion : "    " + instruccion;
    }
}

package es.rafael.calcnumerica.nativa.ui.matrices

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.Math
import java.lang.System
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.ParametroId
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.linalg.Cholesky
import es.rafael.calcnumerica.core.linalg.CompararDescomposiciones
import es.rafael.calcnumerica.core.linalg.CompararSistemas
import es.rafael.calcnumerica.core.linalg.DiagnosticoSolucion
import es.rafael.calcnumerica.core.linalg.GaussSeidel
import es.rafael.calcnumerica.core.linalg.GradienteConjugado
import es.rafael.calcnumerica.core.linalg.Jacobi
import es.rafael.calcnumerica.core.linalg.OpcionesIterativas
import es.rafael.calcnumerica.core.linalg.Recomendador
import es.rafael.calcnumerica.core.linalg.SOR
import es.rafael.calcnumerica.core.linalg.SistemasLineales
import es.rafael.calcnumerica.core.linalg.EspaciosFundamentales
import es.rafael.calcnumerica.core.linalg.Estadisticas
import es.rafael.calcnumerica.core.linalg.JacobiSimetrica
import es.rafael.calcnumerica.core.linalg.MinimaNorma
import es.rafael.calcnumerica.core.linalg.Perturbacion
import es.rafael.calcnumerica.core.linalg.Proyeccion
import es.rafael.calcnumerica.core.linalg.SchurReal
import es.rafael.calcnumerica.core.linalg.ValoresPropios
import es.rafael.calcnumerica.core.linalg.Condicion
import es.rafael.calcnumerica.core.linalg.Expm
import es.rafael.calcnumerica.core.linalg.FuncionesMatriz
import es.rafael.calcnumerica.core.linalg.Generadores
import es.rafael.calcnumerica.core.linalg.LDLt
import es.rafael.calcnumerica.core.linalg.Leontief
import es.rafael.calcnumerica.core.linalg.LU
import es.rafael.calcnumerica.core.linalg.Operaciones
import es.rafael.calcnumerica.core.linalg.Pseudoinversa
import es.rafael.calcnumerica.core.linalg.QR
import es.rafael.calcnumerica.core.linalg.Rango
import es.rafael.calcnumerica.core.linalg.SVD
import es.rafael.calcnumerica.core.linalg.QRPivoteo
import es.rafael.calcnumerica.core.linalg.TipoNorma
import es.rafael.calcnumerica.nativa.ejecucion.EjecutorCalculos
import es.rafael.calcnumerica.nativa.ejecucion.EstadoTrabajo
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.InterpreteRaices
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Las operaciones del módulo Matrices en el orden del menú. */
val METODOS_MATRICES_PUBLICOS: List<MetodoId> = listOf(
    MetodoId.MATRICES_DET, MetodoId.MATRICES_INV, MetodoId.MATRICES_SUMA, MetodoId.MATRICES_RESTA, MetodoId.MATRICES_PRODUCTO,
    MetodoId.MATRICES_TRANSPUESTA, MetodoId.MATRICES_POTENCIA, MetodoId.MATRICES_TRAZA, MetodoId.MATRICES_NORMA,
    MetodoId.MATRICES_LU, MetodoId.MATRICES_QR, MetodoId.MATRICES_QR_PIVOTEO, MetodoId.MATRICES_CHOLESKY, MetodoId.MATRICES_LDLT,
    MetodoId.MATRICES_SVD, MetodoId.MATRICES_RANGO, MetodoId.MATRICES_PINV, MetodoId.MATRICES_COND, MetodoId.MATRICES_KRON, MetodoId.MATRICES_EXPM,
    MetodoId.MATRICES_SQRTM, MetodoId.MATRICES_LOGM, // fase 28D
   
    MetodoId.MATRICES_EIG_SIMETRICA, MetodoId.MATRICES_EIG_GENERAL, MetodoId.MATRICES_SCHUR, MetodoId.MATRICES_EIG_GENERALIZADA,
)

/** Las operaciones del módulo «Álgebra +» (SPEC §9) en el orden del menú. */
val METODOS_ALGEBRA_MAS_PUBLICOS: List<MetodoId> = listOf(
    MetodoId.MATRICES_ESPACIOS, MetodoId.MATRICES_PROYECCION, MetodoId.MATRICES_MINIMA_NORMA, MetodoId.MATRICES_PERTURBACION,
    MetodoId.MATRICES_COMPARAR, MetodoId.MATRICES_MAPA_CALOR, MetodoId.MATRICES_PATRON,
)

/** Las operaciones del módulo «Sistemas de ecuaciones» (SPEC §10, lineales) en el orden del menú. */
val METODOS_SISTEMAS_PUBLICOS: List<MetodoId> = listOf(
    MetodoId.SISTEMAS_LU, MetodoId.SISTEMAS_QR, MetodoId.SISTEMAS_JACOBI, MetodoId.SISTEMAS_GAUSS_SEIDEL, MetodoId.SISTEMAS_SOR,
    MetodoId.SISTEMAS_SOR_BARRIDO, MetodoId.SISTEMAS_GRADIENTE_CONJUGADO, MetodoId.SISTEMAS_RECOMENDADOR, MetodoId.SISTEMAS_COMPARAR,
    MetodoId.SISTEMAS_DIAGNOSTICO, MetodoId.MATRICES_PERTURBACION, MetodoId.SISTEMAS_LEONTIEF, // fase 28F
)

internal val METODOS_MATRICES: List<MetodoId> get() = METODOS_MATRICES_PUBLICOS

/** A, B (matriz o vector b) y C (el vector x: la aproximación inicial o la solución a diagnosticar). */
enum class Destino { A, B, C }

/**
 * Una matriz como el editor la tiene: los TEXTOS de las celdas por filas (cada celda admite una expresión: `1/3`, `pi/2`, una variable…).
 *
 * Fase 21B: una matriz mayor que el editor (importada de un archivo o cargada de una variable, hasta [MAX_IMPORTADA]×[MAX_IMPORTADA]) es
 * [fija]: se usa tal cual, sin textos, y se ve en modo lectura. [variable] es el nombre de la variable de donde viene: es lo que se guarda
 * con el formulario (una matriz de 40 000 celdas no cabe en el estado guardado), y una grilla con [variable] pero sin [fija] está
 * PENDIENTE de que el ViewModel la vuelva a leer de esa variable.
 */
data class GrillaMatriz(val filas: Int, val columnas: Int, val celdas: List<String>, val fija: Valor.Matriz? = null, val variable: String? = null) {
    init {
        if (fija != null) require(celdas.isEmpty() && fija.filas == filas && fija.columnas == columnas) { "una matriz fija no tiene textos" }
        else if (variable == null) require(celdas.size == filas * columnas) { "faltan celdas" }
        else require(celdas.isEmpty()) { "una matriz pendiente no tiene textos" }
    }

    /** Se ve en modo lectura (es mayor que el editor). */
    val soloLectura: Boolean get() = fija != null

    /** Espera a que el ViewModel la lea de [variable] (tras restaurar el formulario). */
    val pendiente: Boolean get() = fija == null && variable != null

    fun celda(i: Int, j: Int): String = fija?.let { textoEditable(it[i, j]) } ?: if (pendiente) "0" else celdas[i * columnas + j]

    /** Una celda de una matriz fija no se edita. */
    fun con(i: Int, j: Int, texto: String): GrillaMatriz = if (fija != null || pendiente) this else copy(celdas = celdas.toMutableList().also { it[i * columnas + j] = texto })

    /** El mismo contenido en otras dimensiones (hasta [maximo] por lado): lo que cabe se conserva y las celdas nuevas valen 0. */
    fun redimensionada(f: Int, c: Int, maximo: Int = MAX_LADO): GrillaMatriz {
        val nueva = f.coerceIn(1, maximo)
        val nuevaC = c.coerceIn(1, maximo)
        if (nueva == filas && nuevaC == columnas && !pendiente) return this
        return GrillaMatriz(nueva, nuevaC, List(nueva * nuevaC) { k -> val i = k / nuevaC; val j = k % nuevaC; if (i < filas && j < columnas) celda(i, j) else "0" })
    }

    companion object {
        /** Lado máximo de la matriz que se edita celda a celda (las mayores se ven en modo lectura). */
        const val MAX_LADO = 10

        /** Lado máximo de una matriz densa importada o cargada de una variable en Matrices y Sistemas (40 000 celdas). */
        const val MAX_IMPORTADA = es.rafael.calcnumerica.core.csv.MatrizCsv.MAX_LADO

        /** Para el editor: con textos si cabe en él, fija si no (hasta [MAX_IMPORTADA] por lado); `null` si es mayor. */
        fun deValor(m: Valor.Matriz, variable: String? = null): GrillaMatriz? = when {
            m.filas <= MAX_LADO && m.columnas <= MAX_LADO -> GrillaMatriz(m.filas, m.columnas, List(m.filas * m.columnas) { textoEditable(m[it / m.columnas, it % m.columnas]) })
            m.filas <= MAX_IMPORTADA && m.columnas <= MAX_IMPORTADA -> GrillaMatriz(m.filas, m.columnas, emptyList(), m, variable)
            else -> null
        }

        /** Una matriz fija pendiente de volver a leer de su [variable]. */
        fun pendienteDe(filas: Int, columnas: Int, variable: String) = GrillaMatriz(filas, columnas, emptyList(), null, variable)

        fun ceros(f: Int, c: Int) = GrillaMatriz(f, c, List(f * c) { "0" })

        /** Un número como se edita: entero sin «.0», decimal con punto y TODA su precisión. */
        fun textoEditable(x: Double): String = if (x == Math.rint(x) && Math.abs(x) < 1e15) x.toLong().toString() else x.toString()
    }
}

enum class TipoGenerador { IDENTIDAD, DIAGONAL, HILBERT, VANDERMONDE, TRIDIAGONAL, SPD, ALEATORIA }

/** Lo que se pide al generador: [n] (lado), [filas] y [columnas] (solo la aleatoria) y la [semilla] (SPD y aleatoria). Los campos son textos. */
data class PeticionGenerador(val tipo: TipoGenerador = TipoGenerador.IDENTIDAD, val n: String = "3", val filas: String = "3", val columnas: String = "3", val semilla: String = "1")

data class EntradaMatrices(
    val operacion: MetodoId = MetodoId.MATRICES_DET,
    val a: GrillaMatriz = GrillaMatriz(2, 2, listOf("1", "2", "3", "4")),
    val b: GrillaMatriz = GrillaMatriz(2, 2, listOf("5", "6", "7", "8")),
    val exponente: String = "2",
    val norma: TipoNorma = TipoNorma.UNO,
    /** Perturbación relativa ε y semilla de su dirección (la perturbación de A·x = b). */
    val epsilon: String = "1e-8",
    val semilla: String = "1",
    /** Una variable de tipo matriz de cualquier tamaño (mapa de calor y patrón de dispersión); vacío: la matriz A del editor. */
    val variableFuente: String = "",
    /** El vector x (una columna con las columnas de A): x₀ de un método iterativo o la solución que se diagnostica. */
    val c: GrillaMatriz = GrillaMatriz.ceros(2, 1),
    /** Factor de relajación de SOR, tolerancia del error hacia atrás y máximo de iteraciones de los métodos iterativos (textos). */
    val omega: String = "1.2",
    val tolerancia: String = "1e-10",
    val maxIteraciones: String = "1000",
) {
    companion object {
        /** El ejemplo con el que abre «Sistemas de ecuaciones»: [[2,1,−1],[−3,−1,2],[−2,1,2]]·x = [8,−11,−3], de solución (2, 3, −1). */
        fun ejemploSistemas(): EntradaMatrices = EntradaMatrices(
            operacion = MetodoId.SISTEMAS_LU,
            a = GrillaMatriz(3, 3, listOf("2", "1", "-1", "-3", "-1", "2", "-2", "1", "2")),
            b = GrillaMatriz(3, 1, listOf("8", "-11", "-3")),
            c = GrillaMatriz.ceros(3, 1),
        )

        /** Fase 28F: los tres sectores de Lay (§2.6), de producción exacta (6100/27, 3200/27, 700/9). */
        fun ejemploLeontief(): EntradaMatrices = EntradaMatrices(
            operacion = MetodoId.SISTEMAS_LEONTIEF,
            a = GrillaMatriz(3, 3, listOf("0.5", "0.4", "0.2", "0.2", "0.3", "0.1", "0.1", "0.1", "0.3")),
            b = GrillaMatriz(3, 1, listOf("50", "30", "20")),
            c = GrillaMatriz.ceros(3, 1),
        )
    }
}

/** Qué no se pudo interpretar: una celda de A o de B, o (con [destino] `null`) el [campo] suelto: `exponente`, `epsilon`, `semilla`, `variable`, `omega`, `tolerancia` o `maxIter`. */
data class ErrorEntradaMatriz(val destino: Destino?, val fila: Int, val columna: Int, val motivo: Motivo, val campo: String = "exponente")

sealed interface SalidaMatrices {
    data object Nada : SalidaMatrices
    data class ErrorEntrada(val error: ErrorEntradaMatriz) : SalidaMatrices
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val matriz: Valor.Matriz? = null, val entrada: EntradaMatrices? = null) : SalidaMatrices
}

data class EstadoMatrices(val entrada: EntradaMatrices = EntradaMatrices(), val salida: SalidaMatrices = SalidaMatrices.Nada, val enCurso: Boolean = false, val mensaje: String? = null)

/** Lo ya interpretado del formulario. */
internal class PlanMatrices(
    val metodo: MetodoId,
    val a: Valor.Matriz,
    val b: Valor.Matriz?,
    val k: Int,
    val norma: TipoNorma,
    val vector: DoubleArray? = null,
    val epsilon: Double = 1e-8,
    val semilla: Long = 1L,
    /** El vector x (x₀ o la solución a diagnosticar), el factor ω y las opciones de los iterativos. */
    val x: DoubleArray? = null,
    val omega: Double = 1.2,
    val tolerancia: Double = 1e-10,
    val maxIteraciones: Int = 1000,
) {
    private fun opciones() = OpcionesIterativas(x0 = x, tolerancia = tolerancia, maxIteraciones = maxIteraciones)

    fun ejecutar(ctx: ContextoCalculo): Resultado<ConSalidas> = when (metodo) {
        MetodoId.MATRICES_SUMA -> Operaciones.suma(a, b!!, ctx)
        MetodoId.MATRICES_RESTA -> Operaciones.resta(a, b!!, ctx)
        MetodoId.MATRICES_PRODUCTO -> Operaciones.producto(a, b!!, ctx)
        MetodoId.MATRICES_TRANSPUESTA -> Operaciones.transpuesta(a)
        MetodoId.MATRICES_POTENCIA -> Operaciones.potencia(a, k, ctx)
        MetodoId.MATRICES_TRAZA -> Operaciones.traza(a)
        MetodoId.MATRICES_NORMA -> Operaciones.norma(a, norma)
        MetodoId.MATRICES_DET -> LU.determinante(a, ctx)
        MetodoId.MATRICES_INV -> LU.inversa(a, ctx)
        MetodoId.MATRICES_LU -> LU.factorizar(a, ctx)
        MetodoId.MATRICES_QR -> QR.factorizar(a, ctx)
        MetodoId.MATRICES_QR_PIVOTEO -> QRPivoteo.factorizar(a, ctx)
        MetodoId.MATRICES_CHOLESKY -> Cholesky.factorizar(a, ctx)
        MetodoId.MATRICES_LDLT -> LDLt.factorizar(a, ctx)
        MetodoId.MATRICES_SVD -> SVD.factorizar(a, ctx)
        MetodoId.MATRICES_RANGO -> Rango.de(a, null, ctx)
        MetodoId.MATRICES_PINV -> Pseudoinversa.de(a, null, ctx)
        MetodoId.MATRICES_COND -> Condicion.de(a, norma, ctx)
        MetodoId.MATRICES_KRON -> Operaciones.kron(a, b!!, ctx)
        MetodoId.MATRICES_EXPM -> Expm.de(a, ctx)
        MetodoId.MATRICES_SQRTM -> FuncionesMatriz.sqrtm(a, ctx)
        MetodoId.MATRICES_LOGM -> FuncionesMatriz.logm(a, ctx)
        MetodoId.MATRICES_EIG_SIMETRICA -> JacobiSimetrica.de(a, ctx)
        MetodoId.MATRICES_EIG_GENERAL -> ValoresPropios.general(a, ctx)
        MetodoId.MATRICES_SCHUR -> SchurReal.factorizar(a, ctx)
        MetodoId.MATRICES_EIG_GENERALIZADA -> es.rafael.calcnumerica.core.linalg.Generalizado.denso(a, b!!, es.rafael.calcnumerica.core.linalg.SeleccionAutovalores.Todos, ctx)
        MetodoId.MATRICES_ESPACIOS -> EspaciosFundamentales.de(a, ctx)
        MetodoId.MATRICES_PROYECCION -> Proyeccion.de(a, vector!!, ctx)
        MetodoId.MATRICES_MINIMA_NORMA -> MinimaNorma.de(a, vector!!, ctx)
        MetodoId.MATRICES_PERTURBACION -> Perturbacion.de(a, vector!!, epsilon, semilla, ctx)
        MetodoId.MATRICES_COMPARAR -> CompararDescomposiciones.de(a, ctx)
        MetodoId.MATRICES_MAPA_CALOR -> Estadisticas.de(a, MetodoId.MATRICES_MAPA_CALOR, ctx = ctx)
        MetodoId.MATRICES_PATRON -> Estadisticas.de(a, MetodoId.MATRICES_PATRON, ctx = ctx)
        MetodoId.SISTEMAS_LU -> SistemasLineales.lu(a, vector!!, ctx)
        MetodoId.SISTEMAS_QR -> SistemasLineales.qr(a, vector!!, ctx)
        MetodoId.SISTEMAS_JACOBI -> Jacobi.resolver(a, vector!!, opciones(), ctx)
        MetodoId.SISTEMAS_GAUSS_SEIDEL -> GaussSeidel.resolver(a, vector!!, opciones(), ctx)
        MetodoId.SISTEMAS_SOR -> SOR.resolver(a, vector!!, omega, opciones(), ctx)
        MetodoId.SISTEMAS_SOR_BARRIDO -> SOR.barrido(a, vector!!, opciones(), ctx)
        MetodoId.SISTEMAS_GRADIENTE_CONJUGADO -> GradienteConjugado.resolver(a, vector!!, opciones(), ctx)
        MetodoId.SISTEMAS_RECOMENDADOR -> Recomendador.de(a, ctx)
        MetodoId.SISTEMAS_COMPARAR -> CompararSistemas.de(a, vector!!, omega, opciones(), ctx)
        MetodoId.SISTEMAS_DIAGNOSTICO -> DiagnosticoSolucion.de(a, vector!!, x!!, ctx)
        MetodoId.SISTEMAS_LEONTIEF -> Leontief.resolver(a, vector!!, ctx)
        else -> throw IllegalArgumentException("$metodo no es una operación del módulo Matrices")
    }
}

internal object InterpreteMatrices {
    class Fallo(val error: ErrorEntradaMatriz)

    private class FalloCelda(val error: ErrorEntradaMatriz) : ExcepcionLigera(null)

    /** Cada celda es una expresión numérica (`2`, `1/3`, `pi/2`, `a+1`…); una vacía o no numérica señala SU celda. */
    fun matriz(g: GrillaMatriz, destino: Destino, contexto: Contexto): Valor.Matriz {
        g.fija?.let { return it }
        if (g.pendiente) throw FalloCelda(ErrorEntradaMatriz(destino, 0, 0, Motivo.Texto("la matriz «${g.variable}» ya no existe o cambió de tamaño: vuelve a cargarla")))
        val datos = DoubleArray(g.filas * g.columnas)
        for (i in 0 until g.filas) for (j in 0 until g.columnas) {
            val t = g.celda(i, j)
            if (t.isBlank()) throw FalloCelda(ErrorEntradaMatriz(destino, i, j, Motivo.Falta))
            datos[i * g.columnas + j] = InterpreteRaices.escalar(t, contexto) ?: throw FalloCelda(ErrorEntradaMatriz(destino, i, j, Motivo.NoEsNumero))
        }
        return Valor.Matriz(g.filas, g.columnas, datos)
    }

    fun planear(e: EntradaMatrices, contexto: Contexto, valorDe: (String) -> Valor? = { null }): Pair<PlanMatrices?, Fallo?> {
        val usa = e.operacion.parametros
        try {
            val a = if (ParametroId.VARIABLE_FUENTE in usa && e.variableFuente.isNotBlank()) {
                val nombre = e.variableFuente.trim()
                valorDe(nombre) as? Valor.Matriz ?: throw FalloCelda(ErrorEntradaMatriz(null, 0, 0, Motivo.Texto("«$nombre» no es una variable de tipo matriz"), "variable"))
            } else matriz(e.a, Destino.A, contexto)
            val b = if (ParametroId.MATRIZ_B in usa) matriz(e.b, Destino.B, contexto) else null
            val vector = if (ParametroId.VECTOR_B in usa) matriz(e.b, Destino.B, contexto).let { m -> DoubleArray(m.filas) { m[it, 0] } } else null
            var k = 0
            if (ParametroId.EXPONENTE_MATRIZ in usa) {
                if (e.exponente.isBlank()) throw FalloCelda(ErrorEntradaMatriz(null, 0, 0, Motivo.Falta))
                k = e.exponente.trim().toIntOrNull() ?: throw FalloCelda(ErrorEntradaMatriz(null, 0, 0, Motivo.NoEsEntero))
            }
            var epsilon = 1e-8
            if (ParametroId.PERTURBACION in usa) {
                if (e.epsilon.isBlank()) throw FalloCelda(ErrorEntradaMatriz(null, 0, 0, Motivo.Falta, "epsilon"))
                epsilon = InterpreteRaices.escalar(e.epsilon, contexto) ?: throw FalloCelda(ErrorEntradaMatriz(null, 0, 0, Motivo.NoEsNumero, "epsilon"))
                if (!(epsilon > 0.0 && epsilon < 1.0)) throw FalloCelda(ErrorEntradaMatriz(null, 0, 0, Motivo.Texto("debe estar entre 0 y 1 (por ejemplo 1e-8)"), "epsilon"))
            }
            var semilla = 1L
            if (ParametroId.SEMILLA in usa) {
                if (e.semilla.isBlank()) throw FalloCelda(ErrorEntradaMatriz(null, 0, 0, Motivo.Falta, "semilla"))
                semilla = e.semilla.trim().toLongOrNull() ?: throw FalloCelda(ErrorEntradaMatriz(null, 0, 0, Motivo.NoEsEntero, "semilla"))
            }
            val x = if (ParametroId.VECTOR_X in usa) matriz(e.c, Destino.C, contexto).let { m -> DoubleArray(m.filas) { m[it, 0] } } else null
            var omega = 1.2
            if (e.operacion.parametros.contains(ParametroId.OMEGA)) {
                if (e.omega.isBlank()) throw FalloCelda(ErrorEntradaMatriz(null, 0, 0, Motivo.Falta, "omega"))
                omega = InterpreteRaices.escalar(e.omega, contexto) ?: throw FalloCelda(ErrorEntradaMatriz(null, 0, 0, Motivo.NoEsNumero, "omega"))
            }
            var tolerancia = 1e-10
            if (ParametroId.TOLERANCIA_RELATIVA in usa) {
                if (e.tolerancia.isBlank()) throw FalloCelda(ErrorEntradaMatriz(null, 0, 0, Motivo.Falta, "tolerancia"))
                tolerancia = InterpreteRaices.escalar(e.tolerancia, contexto) ?: throw FalloCelda(ErrorEntradaMatriz(null, 0, 0, Motivo.NoEsNumero, "tolerancia"))
            }
            var maxIteraciones = 1000
            if (ParametroId.MAX_ITERACIONES in usa) {
                if (e.maxIteraciones.isBlank()) throw FalloCelda(ErrorEntradaMatriz(null, 0, 0, Motivo.Falta, "maxIter"))
                maxIteraciones = e.maxIteraciones.trim().toIntOrNull() ?: throw FalloCelda(ErrorEntradaMatriz(null, 0, 0, Motivo.NoEsEntero, "maxIter"))
            }
            return PlanMatrices(e.operacion, a, b, k, e.norma, vector, epsilon, semilla, x, omega, tolerancia, maxIteraciones) to null
        } catch (f: FalloCelda) {
            return null to Fallo(f.error)
        }
    }

    /** Genera una matriz; devuelve el error del campo mal escrito como texto. */
    fun generar(p: PeticionGenerador): Pair<Valor.Matriz?, String?> {
        fun entero(texto: String, nombre: String, min: Int, max: Int): Int? = texto.trim().toIntOrNull()?.takeIf { it in min..max }
        val lado = GrillaMatriz.MAX_LADO
        val semilla = p.semilla.trim().toLongOrNull()
        return when (p.tipo) {
            TipoGenerador.ALEATORIA -> {
                val f = entero(p.filas, "filas", 1, lado) ?: return null to "las filas deben ser un entero de 1 a $lado"
                val c = entero(p.columnas, "columnas", 1, lado) ?: return null to "las columnas deben ser un entero de 1 a $lado"
                Generadores.aleatoria(f, c, semilla ?: return null to "la semilla debe ser un número entero") to null
            }
            else -> {
                val n = entero(p.n, "n", 1, lado) ?: return null to "n debe ser un entero de 1 a $lado"
                val m = when (p.tipo) {
                    TipoGenerador.IDENTIDAD -> Generadores.identidad(n)
                    TipoGenerador.DIAGONAL -> Generadores.diagonal(DoubleArray(n) { it + 1.0 })
                    TipoGenerador.HILBERT -> Generadores.hilbert(n)
                    TipoGenerador.VANDERMONDE -> Generadores.vandermonde(DoubleArray(n) { it + 1.0 })
                    TipoGenerador.TRIDIAGONAL -> Generadores.tridiagonal(n, -1.0, 2.0, -1.0)
                    TipoGenerador.SPD -> Generadores.spd(n, semilla ?: return null to "la semilla debe ser un número entero")
                    TipoGenerador.ALEATORIA -> throw IllegalStateException()
                }
                m to null
            }
        }
    }
}

/**
 * Una operación con «vector b» (proyección, mínimos cuadrados, perturbación) necesita b como UNA columna con tantas filas como A: la grilla de B se
 * ajusta a eso (conserva lo escrito) al elegir la operación o al cambiar las filas de A.
 */
internal fun normalizar(e: EntradaMatrices): EntradaMatrices {
    var r = e
    if (ParametroId.VECTOR_B in e.operacion.parametros && !(e.b.columnas == 1 && e.b.filas == e.a.filas)) r = r.copy(b = e.b.redimensionada(e.a.filas, 1, GrillaMatriz.MAX_IMPORTADA))
    if (ParametroId.VECTOR_X in e.operacion.parametros && !(e.c.columnas == 1 && e.c.filas == e.a.columnas)) r = r.copy(c = e.c.redimensionada(e.a.columnas, 1, GrillaMatriz.MAX_IMPORTADA))
    return r
}

/** Módulo Matrices (SPEC §9) y Sistemas lineales (SPEC §10): editor por celdas, generadores, operaciones; el resultado se guarda como variable. */
class MatricesViewModel(
    private val sesion: SesionCalculo = SesionCalculo(),
    operacionInicial: MetodoId = MetodoId.MATRICES_DET,
    entradaInicial: EntradaMatrices = EntradaMatrices(),
) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoMatrices(normalizar(entradaInicial.copy(operacion = operacionInicial))))
    val estado: StateFlow<EstadoMatrices> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaMatrices) = _estado.update { it.copy(entrada = normalizar(resolverPendientes(entrada)), mensaje = null) }

    /** Pone un ejemplo de la línea de ejemplos; lo calcula también si así se pide en Ajustes («Rellena y calcula»), como en los demás módulos. */
    fun ejemplo(ej: EjemploMatrices) {
        _estado.update { it.copy(entrada = ej.entrada(), mensaje = null) }
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** Fase 29B: el método elegido en la búsqueda para la pantalla de [modulo] (Matrices, Álgebra + o Sistemas), una sola vez. */
    fun recibirMetodo(modulo: es.rafael.calcnumerica.nativa.dominio.Modulo, operaciones: List<MetodoId>) {
        val m = sesion.tomarMetodo(modulo) ?: return
        if (m in operaciones) cambiar(_estado.value.entrada.copy(operacion = m))
    }

    /** Una grilla restaurada con el formulario que remite a una variable (una matriz importada grande) se vuelve a leer de ella. */
    private fun resolverPendientes(e: EntradaMatrices): EntradaMatrices {
        fun resolver(g: GrillaMatriz): GrillaMatriz {
            if (!g.pendiente) return g
            val m = sesion.interprete.valorDe(checkNotNull(g.variable)) as? Valor.Matriz
            return m?.takeIf { it.filas == g.filas && it.columnas == g.columnas }?.let { GrillaMatriz.deValor(it, g.variable) }
                ?: GrillaMatriz.ceros(g.filas.coerceAtMost(GrillaMatriz.MAX_LADO), g.columnas.coerceAtMost(GrillaMatriz.MAX_LADO))
        }
        return e.copy(a = resolver(e.a), b = resolver(e.b), c = resolver(e.c))
    }

    private fun grilla(e: EntradaMatrices, d: Destino) = when (d) { Destino.A -> e.a; Destino.B -> e.b; Destino.C -> e.c }
    private fun conGrilla(e: EntradaMatrices, d: Destino, g: GrillaMatriz) = when (d) { Destino.A -> e.copy(a = g); Destino.B -> e.copy(b = g); Destino.C -> e.copy(c = g) }

    fun cambiarCelda(d: Destino, i: Int, j: Int, texto: String) = _estado.update { it.copy(entrada = conGrilla(it.entrada, d, grilla(it.entrada, d).con(i, j, texto)), mensaje = null) }

    fun redimensionar(d: Destino, filas: Int, columnas: Int) = _estado.update { it.copy(entrada = normalizar(conGrilla(it.entrada, d, grilla(it.entrada, d).redimensionada(filas, columnas))), mensaje = null) }

    /** Rellena A o B con una matriz generada; devuelve el error (en español) si la petición no vale. */
    fun generar(d: Destino, p: PeticionGenerador): String? {
        val (m, error) = InterpreteMatrices.generar(p)
        if (m == null) return error
        _estado.update { it.copy(entrada = normalizar(conGrilla(it.entrada, d, GrillaMatriz.deValor(m)!!)), mensaje = null, salida = SalidaMatrices.Nada) }
        return null
    }

    /** Las matrices guardadas como variables que caben en el editor, con su nombre. */
    fun variablesMatriz(): List<Pair<String, Valor.Matriz>> =
        sesion.definiciones.value.variables.mapNotNull { v -> (v.valor as? Valor.Matriz)?.let { m -> v.nombre to m } }

    /** Copia una variable de tipo matriz al editor (en modo lectura si es mayor que 10×10); devuelve el motivo si no cabe o no existe. */
    fun cargarVariable(d: Destino, nombre: String): String? {
        val m = sesion.interprete.valorDe(nombre) as? Valor.Matriz ?: return "«$nombre» no es una matriz"
        return cargarMatriz(d, m, nombre)
    }

    /** Pone [m] en A, B o x; [variable] es la variable de donde viene (la que se recuerda si es una matriz grande). */
    fun cargarMatriz(d: Destino, m: Valor.Matriz, variable: String? = null): String? {
        val g = GrillaMatriz.deValor(m, variable) ?: return demasiadoGrande(m)
        _estado.update { it.copy(entrada = normalizar(conGrilla(it.entrada, d, g)), mensaje = null, salida = SalidaMatrices.Nada) }
        return null
    }

    private fun demasiadoGrande(m: Valor.Matriz) =
        "la matriz es de ${m.filas}×${m.columnas}: aquí se admiten hasta ${GrillaMatriz.MAX_IMPORTADA}×${GrillaMatriz.MAX_IMPORTADA}; las mayores se usan en la calculadora o, si son dispersas, en Álgebra dispersa"

    /** Pone un resultado (matriz) como A. Devuelve el motivo si no cabe. */
    fun usarComoA(m: Valor.Matriz): String? {
        val g = GrillaMatriz.deValor(m) ?: return demasiadoGrande(m)
        _estado.update { it.copy(entrada = normalizar(it.entrada.copy(a = g)), mensaje = null) }
        return null
    }

    /** La matriz del editor (A, B o x) ya interpretada, para exportarla; el motivo si alguna celda no es un número. */
    fun matrizDe(d: Destino): Pair<Valor.Matriz?, String?> = try {
        InterpreteMatrices.matriz(grilla(_estado.value.entrada, d), d, sesion.interprete.contexto) to null
    } catch (e: RuntimeException) {
        null to "hay una celda vacía o que no es un número"
    }

    /** Pone un vector (la solución de un sistema…) como x. Devuelve el motivo si no cabe en el editor. */
    fun usarComoX(v: Valor.Vector): String? {
        val columnasA = _estado.value.entrada.a.columnas
        if (v.tamano != columnasA) return "el vector tiene ${v.tamano} elementos y A tiene $columnasA columnas"
        val m = Valor.Matriz(v.tamano, 1, DoubleArray(v.tamano) { v[it] })
        val g = GrillaMatriz.deValor(m) ?: return demasiadoGrande(m)
        _estado.update { it.copy(entrada = normalizar(it.entrada.copy(c = g)), mensaje = null) }
        return null
    }

    fun nombreSugerido(): String = sesion.nombreLibre("M")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    /** Guarda la matriz del editor (A o B) como variable; una celda vacía o que no es un número es un error del diálogo. */
    fun guardarGrilla(d: Destino, nombre: String, alTerminar: (ErrorNumerico?) -> Unit) {
        val m = try {
            InterpreteMatrices.matriz(grilla(_estado.value.entrada, d), d, sesion.interprete.contexto)
        } catch (e: RuntimeException) {
            alTerminar(ErrorNumerico.ParametroInvalido("matriz ${d.name}", "hay una celda vacía o que no es un número"))
            return
        }
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, m)) }
    }

    fun cancelar() = ejecutor.cancelar()

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteMatrices.planear(entrada, sesion.interprete.contexto, sesion.interprete::valorDe)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaMatrices.ErrorEntrada(fallo!!.error), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        _estado.update { it.copy(salida = SalidaMatrices.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            _estado.update { it.copy(salida = SalidaMatrices.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, plan.a, entrada = entrada), enCurso = false) }
        }
    }
}

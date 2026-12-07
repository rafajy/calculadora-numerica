package es.rafael.calcnumerica.nativa.ui.dispersos

import es.rafael.calcnumerica.core.plataforma.ExcepcionLigera
import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ContextoCalculo
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Limites
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Trabajo
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.linalg.SolucionSistema
import es.rafael.calcnumerica.core.sparse.BiCgStab
import es.rafael.calcnumerica.core.sparse.CompararDispersos
import es.rafael.calcnumerica.core.sparse.Construccion
import es.rafael.calcnumerica.core.sparse.Coo
import es.rafael.calcnumerica.core.sparse.Csr
import es.rafael.calcnumerica.core.sparse.Dispersas
import es.rafael.calcnumerica.core.sparse.Gmres
import es.rafael.calcnumerica.core.sparse.Minres
import es.rafael.calcnumerica.core.sparse.OpcionesDispersas
import es.rafael.calcnumerica.core.sparse.Pcg
import es.rafael.calcnumerica.core.sparse.TipoPrecondicionador
import es.rafael.calcnumerica.nativa.R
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
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.max

/** Las operaciones de «Álgebra dispersa» (SPEC §10, dispersos) en el orden del menú. */
val METODOS_DISPERSOS_PUBLICOS: List<MetodoId> = listOf(
    MetodoId.SPARSE_PCG, MetodoId.SPARSE_MINRES, MetodoId.SPARSE_GMRES, MetodoId.SPARSE_BICGSTAB, MetodoId.SPARSE_COMPARAR, MetodoId.SPARSE_COMPARAR_PREC, MetodoId.SPARSE_EIGS,
)

/** Los métodos que se pueden elegir para comparar precondicionadores. */
val METODOS_BASE_DISPERSOS: List<MetodoId> = listOf(MetodoId.SPARSE_PCG, MetodoId.SPARSE_MINRES, MetodoId.SPARSE_GMRES, MetodoId.SPARSE_BICGSTAB)

enum class TipoEntradaDispersa { GENERADOR, TRIDIAGONAL, COO, ARCHIVO }

enum class TipoGeneradorDisperso { POISSON_1D, POISSON_2D, CONV_DIFUSION }

enum class OrigenB { UNOS, SOLUCION_UNOS, LISTA }

/** El formulario de «Álgebra dispersa»: todos los campos son textos tal como los escribe el usuario. */
data class EntradaDispersa(
    val operacion: MetodoId = MetodoId.SPARSE_PCG,
    val metodoBase: MetodoId = MetodoId.SPARSE_PCG,
    val tipoEntrada: TipoEntradaDispersa = TipoEntradaDispersa.GENERADOR,
    val generador: TipoGeneradorDisperso = TipoGeneradorDisperso.POISSON_2D,
    val tamano: String = "50",
    val peclet: String = "0.5",
    val n: String = "1000",
    val inferior: String = "-1",
    val diagonal: String = "2",
    val superior: String = "-1",
    val coo: String = "1 1 4\n1 2 -1\n2 1 -1\n2 2 4\n2 3 -1\n3 2 -1\n3 3 4",
    val cooFilas: String = "",
    val cooColumnas: String = "",
    val origenB: OrigenB = OrigenB.SOLUCION_UNOS,
    val listaB: String = "",
    val precondicionador: TipoPrecondicionador = TipoPrecondicionador.NINGUNO,
    val tolerancia: String = "1e-10",
    val maxIteraciones: String = "1000",
    val reinicio: String = "30",
    /** Fase 21B: el nombre del archivo importado (la matriz en sí la guarda el ViewModel; tras un cierre de la app hay que volver a elegirlo). */
    val nombreArchivo: String = "",
    /** Fase 23A: cuántos valores propios calcula Lanczos y cerca de qué σ (vacío: los menores). */
    val numeroAutovalores: String = "6",
    val sigma: String = "",
)

enum class CampoDisperso(@StringRes val nombre: Int) {
    TAMANO(R.string.dp_campo_tamano), PECLET(R.string.dp_campo_peclet), N(R.string.dp_campo_n), INFERIOR(R.string.dp_campo_inferior),
    DIAGONAL(R.string.dp_campo_diagonal), SUPERIOR(R.string.dp_campo_superior), COO(R.string.dp_campo_coo), COO_FILAS(R.string.dp_campo_coo_filas),
    COO_COLUMNAS(R.string.dp_campo_coo_columnas), LISTA_B(R.string.dp_campo_lista_b), TOLERANCIA(R.string.dp_campo_tolerancia),
    MAX_ITER(R.string.dp_campo_max_iter), REINICIO(R.string.dp_campo_reinicio), ARCHIVO(R.string.dp_campo_archivo),
    NUM_AUTOVALORES(R.string.dp_campo_num_autovalores), SIGMA(R.string.dp_campo_sigma),
}

/** Qué campo no se pudo interpretar y por qué; [linea] (desde 1) solo en la lista COO. */
data class ErrorEntradaDispersa(val campo: CampoDisperso, val motivo: Motivo, val linea: Int? = null)

/** El tamaño de la matriz con la que se calculó, para enseñar cuánta memoria ocupa frente a una densa. */
data class InfoDispersa(val filas: Int, val columnas: Int, val nnz: Int, val celdas: Long)

sealed interface SalidaDispersa {
    data object Nada : SalidaDispersa
    data class ErrorEntrada(val error: ErrorEntradaDispersa) : SalidaDispersa
    data class Terminada(val metodo: MetodoId, val resultado: Resultado<ConSalidas>, val duracionMs: Long, val info: InfoDispersa?, val errorConocido: Double?, val entrada: EntradaDispersa? = null) : SalidaDispersa
}

/** Una matriz importada de un archivo (fase 21B), ya en CSR, con su vista previa. */
class ArchivoDisperso(val nombre: String, val csr: Csr, val vista: es.rafael.calcnumerica.nativa.ui.matrices.VistaPreviaMatriz)

data class EstadoDispersos(
    val entrada: EntradaDispersa = EntradaDispersa(),
    val salida: SalidaDispersa = SalidaDispersa.Nada,
    val enCurso: Boolean = false,
    val archivo: ArchivoDisperso? = null,
)

/** Una diagonal de la tridiagonal: un número que se repite o una lista de valores. */
internal sealed interface Diagonal {
    class Constante(val valor: Double) : Diagonal
    class Lista(val valores: DoubleArray) : Diagonal
}

/** Lo ya interpretado del formulario. */
internal class PlanDispersa(
    val metodo: MetodoId,
    val metodoBase: MetodoId,
    val construir: (ContextoCalculo) -> Construccion,
    val origenB: OrigenB,
    val listaB: DoubleArray?,
    val opciones: OpcionesDispersas,
    /** Fase 23A: la selección de Lanczos (solo con [MetodoId.SPARSE_EIGS]). */
    val seleccion: es.rafael.calcnumerica.core.linalg.SeleccionAutovalores? = null,
) {
    fun ejecutar(ctx: ContextoCalculo, alConocerMatriz: (InfoDispersa) -> Unit): Resultado<ConSalidas> {
        val c = construir(ctx)
        val a: Csr = c.csr ?: return Resultado.fallo(c.error ?: ErrorNumerico.ErrorInterno("no se pudo construir la matriz", null))
        alConocerMatriz(InfoDispersa(a.filas, a.columnas, a.nnz, a.celdas()))
        if (metodo == MetodoId.SPARSE_EIGS) return es.rafael.calcnumerica.core.sparse.Lanczos.resolver(a, null, seleccion!!, ctx)
        val b = when (origenB) {
            OrigenB.UNOS -> DoubleArray(a.filas) { 1.0 }
            OrigenB.SOLUCION_UNOS -> a.multiplicar(DoubleArray(a.columnas) { 1.0 })
            OrigenB.LISTA -> listaB ?: DoubleArray(0)
        }
        return when (metodo) {
            MetodoId.SPARSE_PCG -> Pcg.resolver(a, b, opciones, ctx)
            MetodoId.SPARSE_MINRES -> Minres.resolver(a, b, opciones, ctx)
            MetodoId.SPARSE_GMRES -> Gmres.resolver(a, b, opciones, ctx)
            MetodoId.SPARSE_BICGSTAB -> BiCgStab.resolver(a, b, opciones, ctx)
            MetodoId.SPARSE_COMPARAR -> CompararDispersos.metodos(a, b, opciones, ctx)
            MetodoId.SPARSE_COMPARAR_PREC -> CompararDispersos.precondicionadores(metodoBase, a, b, opciones, ctx)
            else -> throw IllegalArgumentException("$metodo no es una operación de Álgebra dispersa")
        }
    }
}

internal object InterpreteDispersos {
    private class FalloCampo(val error: ErrorEntradaDispersa) : ExcepcionLigera(null)

    private fun fallo(campo: CampoDisperso, motivo: Motivo, linea: Int? = null): Nothing = throw FalloCampo(ErrorEntradaDispersa(campo, motivo, linea))

    private fun numero(texto: String, campo: CampoDisperso, contexto: Contexto): Double {
        if (texto.isBlank()) fallo(campo, Motivo.Falta)
        return InterpreteRaices.escalar(texto, contexto) ?: fallo(campo, Motivo.NoEsNumero)
    }

    private fun entero(texto: String, campo: CampoDisperso, minimo: Int): Int {
        if (texto.isBlank()) fallo(campo, Motivo.Falta)
        val v = texto.trim().toIntOrNull() ?: fallo(campo, Motivo.NoEsEntero)
        if (v < minimo) fallo(campo, Motivo.Texto("debe ser al menos $minimo"))
        return v
    }

    private fun lista(texto: String, campo: CampoDisperso, contexto: Contexto): DoubleArray =
        texto.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.map { numero(it, campo, contexto) }.toDoubleArray()

    private fun expandir(d: Diagonal, largo: Int): DoubleArray = when (d) {
        is Diagonal.Constante -> DoubleArray(largo.coerceAtLeast(0)) { d.valor }
        is Diagonal.Lista -> d.valores
    }

    private fun diagonal(texto: String, campo: CampoDisperso, contexto: Contexto): Diagonal =
        if (texto.contains(',')) Diagonal.Lista(lista(texto, campo, contexto)) else Diagonal.Constante(numero(texto, campo, contexto))

    /** Las líneas «fila columna valor» (desde 1; separadas por espacios, comas, punto y coma o tabuladores); `#` empieza un comentario. */
    private fun coo(e: EntradaDispersa, contexto: Contexto): Coo {
        val filas = ArrayList<Int>()
        val columnas = ArrayList<Int>()
        val valores = ArrayList<Double>()
        for ((k, linea) in e.coo.lines().withIndex()) {
            val texto = linea.substringBefore('#').trim()
            if (texto.isEmpty()) continue
            val partes = texto.split(Regex("[\\s,;]+")).filter { it.isNotEmpty() }
            if (partes.size != 3) fallo(CampoDisperso.COO, Motivo.Texto("hacen falta tres datos (fila columna valor) y hay ${partes.size}"), k + 1)
            val i = partes[0].toIntOrNull() ?: fallo(CampoDisperso.COO, Motivo.Texto("la fila «${partes[0]}» no es un entero"), k + 1)
            val j = partes[1].toIntOrNull() ?: fallo(CampoDisperso.COO, Motivo.Texto("la columna «${partes[1]}» no es un entero"), k + 1)
            val v = InterpreteRaices.escalar(partes[2], contexto) ?: fallo(CampoDisperso.COO, Motivo.Texto("el valor «${partes[2]}» no es un número"), k + 1)
            filas.add(i - 1); columnas.add(j - 1); valores.add(v)
        }
        if (filas.isEmpty()) fallo(CampoDisperso.COO, Motivo.Falta)
        val nf = if (e.cooFilas.isBlank()) filas.max() + 1 else entero(e.cooFilas, CampoDisperso.COO_FILAS, 1)
        val nc = if (e.cooColumnas.isBlank()) columnas.max() + 1 else entero(e.cooColumnas, CampoDisperso.COO_COLUMNAS, 1)
        return Coo(nf, nc, filas.toIntArray(), columnas.toIntArray(), valores.toDoubleArray())
    }

    fun planear(e: EntradaDispersa, contexto: Contexto, archivo: ArchivoDisperso? = null): Pair<PlanDispersa?, ErrorEntradaDispersa?> {
        try {
            val construir: (ContextoCalculo) -> Construccion = when (e.tipoEntrada) {
                TipoEntradaDispersa.GENERADOR -> {
                    val tam = entero(e.tamano, CampoDisperso.TAMANO, 1)
                    when (e.generador) {
                        TipoGeneradorDisperso.POISSON_1D -> { ctx -> Dispersas.poisson1D(tam, ctx) }
                        TipoGeneradorDisperso.POISSON_2D -> { ctx -> Dispersas.poisson2D(tam, ctx) }
                        TipoGeneradorDisperso.CONV_DIFUSION -> {
                            val c = numero(e.peclet, CampoDisperso.PECLET, contexto)
                            val f: (ContextoCalculo) -> Construccion = { ctx -> Dispersas.convDifusion(tam, c, ctx) }
                            f
                        }
                    }
                }
                TipoEntradaDispersa.TRIDIAGONAL -> {
                    val n = entero(e.n, CampoDisperso.N, 1)
                    val inf = diagonal(e.inferior, CampoDisperso.INFERIOR, contexto)
                    val dia = diagonal(e.diagonal, CampoDisperso.DIAGONAL, contexto)
                    val sup = diagonal(e.superior, CampoDisperso.SUPERIOR, contexto)
                    val f: (ContextoCalculo) -> Construccion = if (inf is Diagonal.Constante && dia is Diagonal.Constante && sup is Diagonal.Constante) {
                        { ctx -> Dispersas.tridiagonal(n, inf.valor, dia.valor, sup.valor, ctx) }
                    } else {
                        { ctx -> Dispersas.tridiagonal(expandir(inf, n - 1), expandir(dia, n), expandir(sup, n - 1), ctx) }
                    }
                    f
                }
                TipoEntradaDispersa.COO -> {
                    val c = coo(e, contexto)
                    val f: (ContextoCalculo) -> Construccion = { ctx -> c.aCsr(ctx) }
                    f
                }
                TipoEntradaDispersa.ARCHIVO -> {
                    val a = archivo?.csr ?: fallo(
                        CampoDisperso.ARCHIVO,
                        if (e.nombreArchivo.isBlank()) Motivo.Falta else Motivo.Texto("«${e.nombreArchivo}» ya no está cargado (la app se cerró): vuelve a elegirlo"),
                    )
                    val f: (ContextoCalculo) -> Construccion = { _ -> Construccion(a, null) }
                    f
                }
            }
            if (e.operacion == MetodoId.SPARSE_EIGS) {
                val k = entero(e.numeroAutovalores, CampoDisperso.NUM_AUTOVALORES, 1)
                if (k > es.rafael.calcnumerica.core.sparse.Lanczos.MAX_PEDIDOS) fallo(CampoDisperso.NUM_AUTOVALORES, Motivo.Texto("como mucho ${es.rafael.calcnumerica.core.sparse.Lanczos.MAX_PEDIDOS}"))
                val sel = if (e.sigma.isBlank()) es.rafael.calcnumerica.core.linalg.SeleccionAutovalores.Menores(k)
                else es.rafael.calcnumerica.core.linalg.SeleccionAutovalores.CercaDe(numero(e.sigma, CampoDisperso.SIGMA, contexto), k)
                return PlanDispersa(e.operacion, e.metodoBase, construir, e.origenB, null, OpcionesDispersas(1e-10, 1000, 30, e.precondicionador), sel) to null
            }
            val listaB = if (e.origenB == OrigenB.LISTA) lista(e.listaB, CampoDisperso.LISTA_B, contexto).also { if (it.isEmpty()) fallo(CampoDisperso.LISTA_B, Motivo.Falta) } else null
            val usaOpciones = e.operacion
            val tolerancia = numero(e.tolerancia, CampoDisperso.TOLERANCIA, contexto)
            val maxIter = entero(e.maxIteraciones, CampoDisperso.MAX_ITER, 1)
            val gmres = usaOpciones == MetodoId.SPARSE_GMRES || usaOpciones == MetodoId.SPARSE_COMPARAR ||
                (usaOpciones == MetodoId.SPARSE_COMPARAR_PREC && e.metodoBase == MetodoId.SPARSE_GMRES)
            val reinicio = if (gmres) entero(e.reinicio, CampoDisperso.REINICIO, 1) else 30
            val opciones = OpcionesDispersas(tolerancia, maxIter, reinicio, e.precondicionador)
            return PlanDispersa(e.operacion, e.metodoBase, construir, e.origenB, listaB, opciones) to null
        } catch (f: FalloCampo) {
            return null to f.error
        }
    }
}

/** Álgebra dispersa (SPEC §10): matrices en CSR, métodos de Krylov, precondicionadores y comparaciones, con cancelación y los límites de memoria y de tiempo. */
class DispersosViewModel(private val sesion: SesionCalculo = SesionCalculo(), operacionInicial: MetodoId = MetodoId.SPARSE_PCG) : ViewModel() {
    private val ejecutor = EjecutorCalculos(viewModelScope)
    private val _estado = MutableStateFlow(EstadoDispersos(EntradaDispersa(operacion = operacionInicial)))
    val estado: StateFlow<EstadoDispersos> = _estado
    private var observador: Job? = null

    fun cambiar(entrada: EntradaDispersa) = _estado.update { it.copy(entrada = entrada) }

    /** Pone un ejemplo de la línea de ejemplos; lo calcula también si así se pide en Ajustes («Rellena y calcula»), como en los demás módulos. */
    fun ejemplo(ej: EjemploDisperso) {
        cambiar(ej.entrada())
        if (sesion.ajustes.value.ejemploCalcula) calcular()
    }

    /** Fase 29B: el método elegido en la búsqueda (una sola vez, al abrir el módulo). */
    fun recibirMetodo() {
        sesion.tomarMetodo(es.rafael.calcnumerica.nativa.dominio.Modulo.ALGEBRA_DISPERSA)?.let { m -> cambiar(_estado.value.entrada.copy(operacion = m)) }
    }

    fun cancelar() = ejecutor.cancelar()

    /** Usa como A una matriz importada (fase 21B) y elige la entrada «Archivo». */
    fun usarArchivo(nombre: String, csr: Csr, vista: es.rafael.calcnumerica.nativa.ui.matrices.VistaPreviaMatriz) = _estado.update {
        it.copy(archivo = ArchivoDisperso(nombre, csr, vista), entrada = it.entrada.copy(tipoEntrada = TipoEntradaDispersa.ARCHIVO, nombreArchivo = nombre), salida = SalidaDispersa.Nada)
    }

    /**
     * La matriz A del formulario como Matrix Market (fase 21B), para exportarla: simétrica (solo el triángulo inferior) si lo es exactamente.
     * Devuelve el texto, o el error de la construcción (en español); si un campo está mal escrito, `null` y `null` y el error queda en el formulario.
     */
    suspend fun textoMtx(): Pair<String?, String?> {
        val estado = _estado.value
        val (plan, fallo) = InterpreteDispersos.planear(estado.entrada, sesion.interprete.contexto, estado.archivo)
        if (plan == null) {
            // el campo mal escrito se señala en el formulario, como al calcular
            _estado.update { it.copy(salida = SalidaDispersa.ErrorEntrada(checkNotNull(fallo))) }
            return null to null
        }
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val c = try {
                plan.construir(es.rafael.calcnumerica.core.common.ContextoLimitado(sesion.limites))
            } catch (e: es.rafael.calcnumerica.core.common.InterrupcionCalculo) {
                return@withContext null to e.error.mensaje
            }
            val a = c.csr ?: return@withContext null to (c.error?.mensaje ?: "no se pudo construir la matriz")
            val simetria = if (a.esSimetrica(0.0)) es.rafael.calcnumerica.core.csv.SimetriaMM.SIMETRICA else es.rafael.calcnumerica.core.csv.SimetriaMM.GENERAL
            es.rafael.calcnumerica.core.csv.MatrixMarket.escribir(a, simetria) to null
        }
    }

    fun nombreSugerido(): String = sesion.nombreLibre("x")

    fun guardarComoVariable(nombre: String, valor: es.rafael.calcnumerica.core.common.Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun calcular() {
        val entrada = _estado.value.entrada
        val (plan, fallo) = InterpreteDispersos.planear(entrada, sesion.interprete.contexto, _estado.value.archivo)
        if (plan == null) {
            _estado.update { it.copy(salida = SalidaDispersa.ErrorEntrada(checkNotNull(fallo)), enCurso = false) }
            return
        }
        val inicio = System.nanoTime()
        val info = AtomicReference<InfoDispersa?>(null)
        _estado.update { it.copy(salida = SalidaDispersa.Nada, enCurso = true) }
        val flujo = ejecutor.lanzar(Trabajo<ConSalidas> { ctx -> plan.ejecutar(ctx) { info.set(it) } }, sesion.limites, largo = false)
        observador?.cancel()
        observador = viewModelScope.launch {
            val fin = flujo.first { it is EstadoTrabajo.Terminado } as EstadoTrabajo.Terminado<ConSalidas>
            val conocido = if (plan.origenB == OrigenB.SOLUCION_UNOS) errorFrenteAUnos(fin.resultado) else null
            _estado.update { it.copy(salida = SalidaDispersa.Terminada(plan.metodo, fin.resultado, (System.nanoTime() - inicio) / 1_000_000L, info.get(), conocido, entrada = entrada), enCurso = false) }
        }
    }

    /** max|xᵢ − 1| de la solución, o `null` si el resultado no es la solución de un solo método. */
    private fun errorFrenteAUnos(r: Resultado<ConSalidas>): Double? {
        val x = ((r as? Resultado.Exito)?.valor as? SolucionSistema)?.x ?: return null
        var m = 0.0
        for (i in 0 until x.tamano) m = max(m, abs(x[i] - 1.0))
        return m
    }
}

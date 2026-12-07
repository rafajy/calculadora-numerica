package es.rafael.calcnumerica.nativa.ui.conversor

import java.lang.System
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import es.rafael.calcnumerica.core.common.ConSalidas
import es.rafael.calcnumerica.core.common.ErrorNumerico
import es.rafael.calcnumerica.core.common.Resultado
import es.rafael.calcnumerica.core.common.Valor
import es.rafael.calcnumerica.core.expr.Analizado
import es.rafael.calcnumerica.core.expr.CompiladorReal
import es.rafael.calcnumerica.core.expr.Contexto
import es.rafael.calcnumerica.core.units.Conversor
import es.rafael.calcnumerica.core.units.Magnitud
import es.rafael.calcnumerica.core.units.Unidad
import es.rafael.calcnumerica.nativa.R
import es.rafael.calcnumerica.nativa.sesion.SesionCalculo
import es.rafael.calcnumerica.nativa.ui.raices.Motivo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** El nombre visible de cada magnitud (un `when` exhaustivo: una magnitud nueva sin nombre no compila). */
@StringRes
fun Magnitud.nombreRes(): Int = when (this) {
    Magnitud.LONGITUD -> R.string.mag_longitud
    Magnitud.SUPERFICIE -> R.string.mag_superficie
    Magnitud.VOLUMEN -> R.string.mag_volumen
    Magnitud.MASA -> R.string.mag_masa
    Magnitud.TEMPERATURA -> R.string.mag_temperatura
    Magnitud.DIFERENCIA_TEMPERATURA -> R.string.mag_diferencia_temperatura
    Magnitud.TIEMPO -> R.string.mag_tiempo
    Magnitud.VELOCIDAD -> R.string.mag_velocidad
    Magnitud.ACELERACION -> R.string.mag_aceleracion
    Magnitud.FUERZA -> R.string.mag_fuerza
    Magnitud.PRESION -> R.string.mag_presion
    Magnitud.ENERGIA -> R.string.mag_energia
    Magnitud.POTENCIA -> R.string.mag_potencia
    Magnitud.ANGULO -> R.string.mag_angulo
    Magnitud.FRECUENCIA -> R.string.mag_frecuencia
    Magnitud.INFORMACION -> R.string.mag_informacion
    Magnitud.DENSIDAD -> R.string.mag_densidad
    Magnitud.CAUDAL -> R.string.mag_caudal
    Magnitud.CONCENTRACION_MOLAR -> R.string.mag_concentracion_molar
    Magnitud.CORRIENTE -> R.string.mag_corriente
    Magnitud.TENSION -> R.string.mag_tension
    Magnitud.RESISTENCIA -> R.string.mag_resistencia
    Magnitud.CARGA -> R.string.mag_carga
}

/** El formulario: la magnitud, el valor (una expresión) y las unidades de partida y de llegada por su id. */
data class EntradaConversor(
    val magnitud: Magnitud = Magnitud.LONGITUD,
    val valor: String = "1",
    val de: String = "mi",
    val a: String = "km",
) {
    val unidadDe: Unidad get() = magnitud.unidad(de) ?: magnitud.base
    val unidadA: Unidad get() = magnitud.unidad(a) ?: magnitud.unidades[1]
}

/** Una fila de «en todas las unidades»: el valor, o el motivo por el que no lo hay. */
data class FilaConversion(val unidad: Unidad, val valor: Double?)

sealed interface SalidaConversor {
    data object Nada : SalidaConversor
    data class ErrorEntrada(val motivo: Motivo) : SalidaConversor
    data class Terminada(
        val valor: Double,
        val de: Unidad,
        val a: Unidad,
        val resultado: Resultado<ConSalidas>,
        val todas: List<FilaConversion>,
        val duracionMs: Long,
    ) : SalidaConversor
}

data class EstadoConversor(val entrada: EntradaConversor = EntradaConversor(), val salida: SalidaConversor = SalidaConversor.Nada)

internal object InterpreteConversor {
    /** El valor escrito (admite expresiones, variables y funciones de la sesión) o el motivo por el que no vale. */
    fun valor(texto: String, contexto: Contexto): Pair<Double?, Motivo?> {
        if (texto.isBlank()) return null to Motivo.Falta
        return when (val r = CompiladorReal.compilar(texto.trim(), emptyList(), contexto)) {
            is Analizado.Error -> null to Motivo.Texto(r.error.mensaje)
            is Analizado.Ok -> r.valor.evaluar(DoubleArray(0)).takeIf { it.isFinite() }?.let { it to null } ?: (null to Motivo.NoEsNumero)
        }
    }
}

/** Conversor de unidades (SPEC §15): 23 magnitudes; el valor admite expresiones. La conversión es instantánea (en el hilo principal). */
class ConversorViewModel(private val sesion: SesionCalculo = SesionCalculo()) : ViewModel() {
    private val _estado = MutableStateFlow(EstadoConversor())
    val estado: StateFlow<EstadoConversor> = _estado

    fun cambiar(entrada: EntradaConversor) = _estado.update { it.copy(entrada = entrada) }

    /** Otra magnitud: de la unidad base a la segunda de la lista. */
    fun magnitud(m: Magnitud) = _estado.update { it.copy(entrada = it.entrada.copy(magnitud = m, de = m.base.id, a = m.unidades[1].id), salida = SalidaConversor.Nada) }

    /** Pone el ejemplo [ej] en el formulario y, con el ajuste «Rellena y calcula», convierte; si no, espera a «Convertir». */
    fun ejemplo(ej: EjemploConversor) {
        _estado.update { it.copy(entrada = ej.entrada(), salida = SalidaConversor.Nada) }
        if (sesion.ajustes.value.ejemploCalcula) convertir()
    }

    fun intercambiar() = _estado.update { it.copy(entrada = it.entrada.copy(de = it.entrada.a, a = it.entrada.de)) }

    fun nombreSugerido(): String = sesion.nombreLibre("conv")

    fun guardarComoVariable(nombre: String, valor: Valor, alTerminar: (ErrorNumerico?) -> Unit) {
        viewModelScope.launch { alTerminar(sesion.guardarComoVariable(nombre, valor)) }
    }

    fun convertir() {
        val e = _estado.value.entrada
        val inicio = System.nanoTime()
        val (v, motivo) = InterpreteConversor.valor(e.valor, sesion.interprete.contexto)
        if (v == null) {
            _estado.update { it.copy(salida = SalidaConversor.ErrorEntrada(motivo ?: Motivo.NoEsNumero)) }
            return
        }
        val de = e.unidadDe
        val a = e.unidadA
        val resultado = Conversor.convertir(v, de, a)
        val todas = if (resultado is Resultado.Exito) {
            e.magnitud.unidades.map { u -> FilaConversion(u, (Conversor.convertir(v, de, u) as? Resultado.Exito)?.valor?.valor) }
        } else {
            emptyList()
        }
        _estado.update { it.copy(salida = SalidaConversor.Terminada(v, de, a, resultado, todas, (System.nanoTime() - inicio) / 1_000_000L)) }
    }
}

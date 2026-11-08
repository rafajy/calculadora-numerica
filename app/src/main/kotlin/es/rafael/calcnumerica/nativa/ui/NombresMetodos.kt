package es.rafael.calcnumerica.nativa.ui

import androidx.annotation.StringRes
import es.rafael.calcnumerica.core.common.MetodoId
import es.rafael.calcnumerica.nativa.R

/**
 * Nombre visible de cada método. El `when` es exhaustivo: añadir un [MetodoId] sin su nombre no compila.
 */
@StringRes
fun MetodoId.nombreRes(): Int = when (this) {
    MetodoId.SUMA_COMPENSADA -> R.string.metodo_suma_compensada
    MetodoId.EVALUAR_EXPRESION -> R.string.metodo_evaluar_expresion
    MetodoId.BISECCION -> R.string.metodo_biseccion
    MetodoId.ILLINOIS -> R.string.metodo_illinois
    MetodoId.SECANTE -> R.string.metodo_secante
    MetodoId.NEWTON -> R.string.metodo_newton
    MetodoId.NEWTON_NUMERICO -> R.string.metodo_newton_numerico
    MetodoId.PUNTO_FIJO -> R.string.metodo_punto_fijo
    MetodoId.BRENT -> R.string.metodo_brent
    MetodoId.TOMS748 -> R.string.metodo_toms748
    MetodoId.HALLEY -> R.string.metodo_halley
    MetodoId.NEWTON_MODIFICADO -> R.string.metodo_newton_modificado
    MetodoId.RAICES_AUTOMATICO -> R.string.metodo_raices_automatico
    MetodoId.TODAS_LAS_RAICES -> R.string.metodo_todas_las_raices
    MetodoId.COMPARACION_RAICES -> R.string.metodo_comparacion_raices
    MetodoId.REGIONES_ATRACCION -> R.string.metodo_regiones_atraccion
    MetodoId.SENSIBILIDAD_RAIZ -> R.string.metodo_sensibilidad_raiz
    MetodoId.DERIV_DIFERENCIAS -> R.string.metodo_deriv_diferencias
    MetodoId.DERIV_RICHARDSON -> R.string.metodo_deriv_richardson
    MetodoId.DERIV_PASO_COMPLEJO -> R.string.metodo_deriv_paso_complejo
    MetodoId.DERIV_BARRIDO_H -> R.string.metodo_deriv_barrido_h
    MetodoId.DERIV_ESQUINAS -> R.string.metodo_deriv_esquinas
    MetodoId.DERIV_DATOS -> R.string.metodo_deriv_datos
    MetodoId.DERIV_JACOBIANO -> R.string.metodo_deriv_jacobiano
    MetodoId.DERIV_HESSIANA -> R.string.metodo_deriv_hessiana
    MetodoId.INTEG_RECT_IZQUIERDO -> R.string.metodo_integ_rect_izquierdo
    MetodoId.INTEG_RECT_DERECHO -> R.string.metodo_integ_rect_derecho
    MetodoId.INTEG_PUNTO_MEDIO -> R.string.metodo_integ_punto_medio
    MetodoId.INTEG_TRAPECIO -> R.string.metodo_integ_trapecio
    MetodoId.INTEG_SIMPSON_13 -> R.string.metodo_integ_simpson_13
    MetodoId.INTEG_SIMPSON_38 -> R.string.metodo_integ_simpson_38
    MetodoId.INTEG_GAUSS_LEGENDRE5 -> R.string.metodo_integ_gauss_legendre5
    MetodoId.INTEG_SIMPSON_ADAPTATIVO -> R.string.metodo_integ_simpson_adaptativo
    MetodoId.INTEG_ROMBERG -> R.string.metodo_integ_romberg
    MetodoId.INTEG_GK_ADAPTATIVO -> R.string.metodo_integ_gk_adaptativo
    MetodoId.INTEG_GK_GLOBAL -> R.string.metodo_integ_gk_global
    MetodoId.INTEG_TANH_SINH -> R.string.metodo_integ_tanh_sinh
    MetodoId.INTEG_INFINITOS -> R.string.metodo_integ_infinitos
    MetodoId.INTEG_FILON -> R.string.metodo_integ_filon
    MetodoId.INTEG_VALOR_PRINCIPAL -> R.string.metodo_integ_valor_principal
    MetodoId.INTEG_ACUMULADA -> R.string.metodo_integ_acumulada
    MetodoId.OPT_SECCION_AUREA -> R.string.metodo_opt_seccion_aurea
    MetodoId.OPT_BRENT_1D -> R.string.metodo_opt_brent_1d
    MetodoId.EXPLORADOR_RAICES -> R.string.metodo_explorador_raices
    MetodoId.EXPLORADOR_EXTREMOS -> R.string.metodo_explorador_extremos
    MetodoId.EXPLORADOR_INTERSECCIONES -> R.string.metodo_explorador_intersecciones
    MetodoId.MATRICES_SUMA -> R.string.metodo_matrices_suma
    MetodoId.MATRICES_RESTA -> R.string.metodo_matrices_resta
    MetodoId.MATRICES_PRODUCTO -> R.string.metodo_matrices_producto
    MetodoId.MATRICES_TRANSPUESTA -> R.string.metodo_matrices_transpuesta
    MetodoId.MATRICES_POTENCIA -> R.string.metodo_matrices_potencia
    MetodoId.MATRICES_TRAZA -> R.string.metodo_matrices_traza
    MetodoId.MATRICES_NORMA -> R.string.metodo_matrices_norma
    MetodoId.MATRICES_DET -> R.string.metodo_matrices_det
    MetodoId.MATRICES_INV -> R.string.metodo_matrices_inv
    MetodoId.MATRICES_LU -> R.string.metodo_matrices_lu
    MetodoId.MATRICES_QR -> R.string.metodo_matrices_qr
    MetodoId.MATRICES_QR_PIVOTEO -> R.string.metodo_matrices_qr_pivoteo
    MetodoId.MATRICES_CHOLESKY -> R.string.metodo_matrices_cholesky
    MetodoId.MATRICES_LDLT -> R.string.metodo_matrices_ldlt
    MetodoId.MATRICES_THOMAS -> R.string.metodo_matrices_thomas
    MetodoId.MATRICES_SVD -> R.string.metodo_matrices_svd
    MetodoId.MATRICES_RANGO -> R.string.metodo_matrices_rango
    MetodoId.MATRICES_PINV -> R.string.metodo_matrices_pinv
    MetodoId.MATRICES_COND -> R.string.metodo_matrices_cond
    MetodoId.MATRICES_KRON -> R.string.metodo_matrices_kron
    MetodoId.MATRICES_EXPM -> R.string.metodo_matrices_expm
    MetodoId.MATRICES_EIG_SIMETRICA -> R.string.metodo_matrices_eig_simetrica
    MetodoId.MATRICES_EIG_GENERAL -> R.string.metodo_matrices_eig_general
    MetodoId.MATRICES_SCHUR -> R.string.metodo_matrices_schur
    MetodoId.MATRICES_ESPACIOS -> R.string.metodo_matrices_espacios
    MetodoId.MATRICES_PROYECCION -> R.string.metodo_matrices_proyeccion
    MetodoId.MATRICES_MINIMA_NORMA -> R.string.metodo_matrices_minima_norma
    MetodoId.MATRICES_PERTURBACION -> R.string.metodo_matrices_perturbacion
    MetodoId.MATRICES_COMPARAR -> R.string.metodo_matrices_comparar
    MetodoId.MATRICES_MAPA_CALOR -> R.string.metodo_matrices_mapa_calor
    MetodoId.MATRICES_PATRON -> R.string.metodo_matrices_patron
    MetodoId.SISTEMAS_LU -> R.string.metodo_sistemas_lu
    MetodoId.SISTEMAS_QR -> R.string.metodo_sistemas_qr
    MetodoId.SISTEMAS_JACOBI -> R.string.metodo_sistemas_jacobi
    MetodoId.SISTEMAS_GAUSS_SEIDEL -> R.string.metodo_sistemas_gauss_seidel
    MetodoId.SISTEMAS_SOR -> R.string.metodo_sistemas_sor
    MetodoId.SISTEMAS_SOR_BARRIDO -> R.string.metodo_sistemas_sor_barrido
    MetodoId.SISTEMAS_GRADIENTE_CONJUGADO -> R.string.metodo_sistemas_gradiente_conjugado
    MetodoId.SISTEMAS_RECOMENDADOR -> R.string.metodo_sistemas_recomendador
    MetodoId.SISTEMAS_COMPARAR -> R.string.metodo_sistemas_comparar
    MetodoId.SISTEMAS_DIAGNOSTICO -> R.string.metodo_sistemas_diagnostico
    MetodoId.SPARSE_PCG -> R.string.metodo_sparse_pcg
    MetodoId.SPARSE_MINRES -> R.string.metodo_sparse_minres
    MetodoId.SPARSE_GMRES -> R.string.metodo_sparse_gmres
    MetodoId.SPARSE_BICGSTAB -> R.string.metodo_sparse_bicgstab
    MetodoId.SPARSE_COMPARAR -> R.string.metodo_sparse_comparar
    MetodoId.SPARSE_COMPARAR_PREC -> R.string.metodo_sparse_comparar_prec
    MetodoId.NOLINEAL_NEWTON -> R.string.metodo_nolineal_newton
    MetodoId.NOLINEAL_BROYDEN -> R.string.metodo_nolineal_broyden
    MetodoId.NOLINEAL_LM -> R.string.metodo_nolineal_lm
    MetodoId.NOLINEAL_DOGLEG -> R.string.metodo_nolineal_dogleg
    MetodoId.NOLINEAL_COMPARAR -> R.string.metodo_nolineal_comparar
    MetodoId.NOLINEAL_CONTINUACION -> R.string.metodo_nolineal_continuacion
    MetodoId.OPT_GRADIENTE -> R.string.metodo_opt_gradiente
    MetodoId.OPT_NEWTON -> R.string.metodo_opt_newton
    MetodoId.OPT_BFGS -> R.string.metodo_opt_bfgs
    MetodoId.OPT_NELDER_MEAD -> R.string.metodo_opt_nelder_mead
    MetodoId.OPT_COORDENADAS -> R.string.metodo_opt_coordenadas
    MetodoId.OPT_COMPARAR -> R.string.metodo_opt_comparar
    MetodoId.OPT_PENALIZACION -> R.string.metodo_opt_penalizacion
    MetodoId.OPT_LAGRANGIANO -> R.string.metodo_opt_lagrangiano
    MetodoId.OPT_LBFGSB -> R.string.metodo_opt_lbfgsb
    MetodoId.OPT_SQP -> R.string.metodo_opt_sqp
    MetodoId.OPT_REGION_CONFIANZA -> R.string.metodo_opt_region_confianza
    MetodoId.OPT_COMPARAR_RESTRINGIDO -> R.string.metodo_opt_comparar_restringido
    MetodoId.OPT_MULTINICIO -> R.string.metodo_opt_multinicio
    MetodoId.OPT_PARETO_PONDERADA -> R.string.metodo_opt_pareto_ponderada
    MetodoId.OPT_PARETO_EPSILON -> R.string.metodo_opt_pareto_epsilon
    MetodoId.OPT_CLASIFICAR -> R.string.metodo_opt_clasificar
    MetodoId.OPT_SENSIBILIDAD -> R.string.metodo_opt_sensibilidad
}

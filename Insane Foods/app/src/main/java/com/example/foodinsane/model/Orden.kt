package com.example.foodinsane.model
enum class MetodoPago { EFECTIVO, TARJETA, TRANSFERENCIA }
enum class TipoConsumo { LOCAL, LLEVAR }
enum class EstadoOrden { PENDIENTE, LISTO, REEMBOLSADO }

data class ItemOrden(
    val productoId: String = "",
    val nombreProducto: String = "",
    val cantidad: Int = 1,
    val precioUnitarioBase: Double = 0.0,
    val variacionesSeleccionadas: List<OpcionVariacion> = emptyList(),
    val notaEspecial: String = ""
) {
    // Calcula el total de este renglón incluyendo variaciones extras
    fun calcularSubtotal(): Double {
        val extraVariaciones = variacionesSeleccionadas.sumOf { it.precioExtra }
        return (precioUnitarioBase + extraVariaciones) * cantidad
    }
}

data class Orden(
    val id: String = "",
    val tenantId: String = "",
    val folioDia: Int = 1,
    val fechaStr: String = "", // Formato dd/MM/yyyy para cortes diarios rápidos
    val timestamp: Long = System.currentTimeMillis(),
    val tipoConsumo: TipoConsumo = TipoConsumo.LOCAL,
    val cargoEmpaque: Double = 0.0,
    val metodoPago: MetodoPago = MetodoPago.EFECTIVO,
    val estado: EstadoOrden = EstadoOrden.PENDIENTE,
    val items: List<ItemOrden> = emptyList(),
    val total: Double = 0.0
)
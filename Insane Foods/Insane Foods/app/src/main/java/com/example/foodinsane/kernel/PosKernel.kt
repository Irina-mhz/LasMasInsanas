package com.example.foodinsane.kernel

import com.example.foodinsane.model.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


object PosKernel {

    fun obtenerFechaHoy(): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        return sdf.format(Date())
    }

    // Calcula el total final aplicando la regla del kernel para "Para llevar"
    fun calcularTotalOrden(
        items: List<ItemOrden>,
        tipoConsumo: TipoConsumo,
        config: TenantConfig
    ): Pair<Double, Double> { // Retorna Pair(cargoEmpaque, totalFinal)
        val subtotalProductos = items.sumOf { it.calcularSubtotal() }
        val cargoEmpaque = if (tipoConsumo == TipoConsumo.LLEVAR) config.cargoParaLlevar else 0.0
        return Pair(cargoEmpaque, subtotalProductos + cargoEmpaque)
    }

    // Genera el texto limpio del ticket (sin datos fiscales)
    fun generarTextoTicket(orden: Orden, config: TenantConfig): String {
        val sb = StringBuilder()
        sb.appendLine("================================")
        sb.appendLine("   ${config.nombreNegocio.uppercase()}")
        sb.appendLine("================================")
        sb.appendLine("Folio: #${String.format("%03d", orden.folioDia)}")
        sb.appendLine("Fecha: ${orden.fechaStr}")
        sb.appendLine("Servicio: ${if (orden.tipoConsumo == TipoConsumo.LLEVAR) "PARA LLEVAR" else "COMER EN LOCAL"}")
        sb.appendLine("Pago: ${orden.metodoPago.name}")
        sb.appendLine("--------------------------------")

        orden.items.forEach { item ->
            sb.appendLine("${item.cantidad}x ${item.nombreProducto}  $${String.format("%.2f", item.calcularSubtotal())}")
            item.variacionesSeleccionadas.forEach { v ->
                val extra = if (v.precioExtra > 0) " (+$${String.format("%.2f", v.precioExtra)})" else ""
                sb.appendLine("   • ${v.nombreOpcion}$extra")
            }
            if (item.notaEspecial.isNotBlank()) {
                sb.appendLine("   * Nota: ${item.notaEspecial}")
            }
        }

        sb.appendLine("--------------------------------")
        if (orden.cargoEmpaque > 0) {
            sb.appendLine("${config.etiquetaParaLlevar}: $${String.format("%.2f", orden.cargoEmpaque)}")
        }
        sb.appendLine("TOTAL: $${String.format("%.2f", orden.total)}")
        sb.appendLine("================================")
        sb.appendLine("    ¡Gracias por su compra!")
        return sb.toString()
    }

    // Calcula estadísticas del día (excluyendo órdenes reembolsadas)
    data class EstadisticasDia(
        val totalVendido: Double,
        val totalEfectivo: Double,
        val totalTarjeta: Double,
        val totalTransferencia: Double,
        val totalReembolsado: Double,
        val masVendidos: List<Pair<String, Int>>,
        val menosVendidos: List<Pair<String, Int>>
    )

    fun calcularEstadisticas(ordenesHoy: List<Orden>, catalogoProductos: List<Producto>): EstadisticasDia {
        val validas = ordenesHoy.filter { it.estado != EstadoOrden.REEMBOLSADO }
        val reembolsadas = ordenesHoy.filter { it.estado == EstadoOrden.REEMBOLSADO }

        val efectivo = validas.filter { it.metodoPago == MetodoPago.EFECTIVO }.sumOf { it.total }
        val tarjeta = validas.filter { it.metodoPago == MetodoPago.TARJETA }.sumOf { it.total }
        val transferencia = validas.filter { it.metodoPago == MetodoPago.TRANSFERENCIA }.sumOf { it.total }
        val montoReembolsos = reembolsadas.sumOf { it.total }

        // Inicializamos todos los productos disponibles en 0 para detectar también los que tuvieron 0 ventas
        val conteoProductos = mutableMapOf<String, Int>()
        catalogoProductos.filter { it.disponible }.forEach { prod ->
            conteoProductos[prod.nombre] = 0
        }

        validas.flatMap { it.items }.forEach { item ->
            conteoProductos[item.nombreProducto] = (conteoProductos[item.nombreProducto] ?: 0) + item.cantidad
        }

        val ordenadosDesc = conteoProductos.toList().sortedByDescending { it.second }
        val ordenadosAsc = conteoProductos.toList().sortedBy { it.second }

        return EstadisticasDia(
            totalVendido = efectivo + tarjeta + transferencia,
            totalEfectivo = efectivo,
            totalTarjeta = tarjeta,
            totalTransferencia = transferencia,
            totalReembolsado = montoReembolsos,
            masVendidos = ordenadosDesc.take(5),
            menosVendidos = ordenadosAsc.take(5)
        )
    }
}
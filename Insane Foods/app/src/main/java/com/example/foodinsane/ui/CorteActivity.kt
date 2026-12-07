package com.example.foodinsane.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.foodinsane.databinding.ActivityCorteBinding
import com.example.foodinsane.kernel.PosKernel
import com.example.foodinsane.model.EstadoOrden
import com.example.foodinsane.model.MetodoPago
import com.example.foodinsane.repository.PosRepository
import kotlinx.coroutines.launch

class CorteActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCorteBinding
    private val repository = PosRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCorteBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val tenantId = intent.getStringExtra("TENANT_ID") ?: ""
        val fechaHoy = PosKernel.obtenerFechaHoy()
        binding.tvFechaCorte.text = "Fecha: $fechaHoy"

        binding.btnVolverCorte.setOnClickListener { finish() }

        lifecycleScope.launch {
            val ordenes = repository.obtenerOrdenesDelDia(tenantId, fechaHoy)
            val activas = ordenes.filter { it.estado != EstadoOrden.REEMBOLSADO }
            val reembolsadas = ordenes.filter { it.estado == EstadoOrden.REEMBOLSADO }

            val totalNeto = activas.sumOf { it.total }
            val efectivo = activas.filter { it.metodoPago == MetodoPago.EFECTIVO }.sumOf { it.total }
            val tarjeta = activas.filter { it.metodoPago == MetodoPago.TARJETA }.sumOf { it.total }
            val transferencia = activas.filter { it.metodoPago == MetodoPago.TRANSFERENCIA }.sumOf { it.total }
            val totalReembolsado = reembolsadas.sumOf { it.total }

            binding.tvTotalNetoCorte.text = "$${String.format("%.2f", totalNeto)}"
            binding.tvResumenOrdenesCorte.text =
                "${activas.size} órdenes válidas  •  ${reembolsadas.size} reembolsos (-$${String.format("%.2f", totalReembolsado)})"

            binding.tvDetalleMetodos.text = """
                • Efectivo: $${String.format("%.2f", efectivo)}
                • Tarjeta: $${String.format("%.2f", tarjeta)}
                • Transferencia: $${String.format("%.2f", transferencia)}
            """.trimIndent()

            val conteoProductos = mutableMapOf<String, Int>()
            activas.forEach { orden ->
                orden.items.forEach { item ->
                    conteoProductos[item.nombreProducto] =
                        (conteoProductos[item.nombreProducto] ?: 0) + item.cantidad
                }
            }

            val top = conteoProductos.entries.sortedByDescending { it.value }.take(5)
            binding.tvTopProductosCorte.text = if (top.isEmpty()) {
                "Sin ventas registradas hoy"
            } else {
                top.mapIndexed { idx, entry -> "${idx + 1}. ${entry.key} (${entry.value} uds.)" }
                    .joinToString("\n")
            }
        }
    }
}
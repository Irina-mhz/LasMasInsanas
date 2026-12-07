package com.example.foodinsane.ui

import android.graphics.Color
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.foodinsane.R
import com.example.foodinsane.databinding.ActivityReembolsosBinding
import com.example.foodinsane.kernel.PosKernel
import com.example.foodinsane.model.EstadoOrden
import com.example.foodinsane.repository.PosRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ReembolsosActivity : AppCompatActivity() {

    private lateinit var binding: ActivityReembolsosBinding
    private val repository = PosRepository()
    private var tenantId = ""
    private val formatoHora = SimpleDateFormat("HH:mm", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityReembolsosBinding.inflate(layoutInflater)
        setContentView(binding.root)

        tenantId = intent.getStringExtra("TENANT_ID") ?: ""
        binding.btnVolverReembolsos.setOnClickListener { finish() }

        cargarOrdenes()
    }

    private fun cargarOrdenes() {
        lifecycleScope.launch {
            val ordenes = repository.obtenerOrdenesDelDia(tenantId, PosKernel.obtenerFechaHoy())
            binding.contenedorOrdenesReembolso.removeAllViews()

            if (ordenes.isEmpty()) {
                binding.tvSubtituloReembolsos.text = "No hay órdenes registradas hoy."
                return@launch
            }

            for (orden in ordenes.sortedByDescending { it.folioDia }) {
                val card = LinearLayout(this@ReembolsosActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = ContextCompat.getDrawable(this@ReembolsosActivity, R.drawable.bg_sarten_card)
                    setPadding(44, 36, 44, 36)
                    val params = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    params.bottomMargin = 24
                    layoutParams = params
                }

                val yaReembolsada = orden.estado == EstadoOrden.REEMBOLSADO
                val horaTexto = formatoHora.format(Date(orden.timestamp))

                val tvFolio = TextView(this@ReembolsosActivity).apply {
                    text = "Orden #${String.format("%03d", orden.folioDia)}  •  $${String.format("%.2f", orden.total)}"
                    textSize = 18f
                    setTextColor(Color.parseColor("#F2F0E2"))
                    setTypeface(null, android.graphics.Typeface.BOLD)
                }

                val resumenItems = orden.items.joinToString("\n") { "• ${it.cantidad}x ${it.nombreProducto}" }
                val tvDetalle = TextView(this@ReembolsosActivity).apply {
                    text = "${orden.metodoPago.name}  •  $horaTexto\n$resumenItems"
                    textSize = 14f
                    setTextColor(Color.parseColor("#CFCBC0"))
                    setPadding(0, 12, 0, 18)
                }

                card.addView(tvFolio)
                card.addView(tvDetalle)

                if (yaReembolsada) {
                    val tvEstado = TextView(this@ReembolsosActivity).apply {
                        text = "REEMBOLSADA"
                        textSize = 13f
                        setTextColor(Color.parseColor("#F8AD9D"))
                        setTypeface(null, android.graphics.Typeface.BOLD)
                    }
                    card.addView(tvEstado)
                } else {
                    val btnReembolsar = AppCompatButton(this@ReembolsosActivity).apply {
                        text = "Reembolsar Orden"
                        isAllCaps = false
                        background = ContextCompat.getDrawable(this@ReembolsosActivity, R.drawable.bg_input_crema)
                        setTextColor(Color.parseColor("#B91C1C"))
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setOnClickListener {
                            InsaneDialog.mostrar(
                                context = this@ReembolsosActivity,
                                titulo = "Confirmar Reembolso #${String.format("%03d", orden.folioDia)}",
                                subtitulo = "¿Deseas marcar esta orden de $${String.format("%.2f", orden.total)} como reembolsada?",
                                textoConfirmar = "Reembolsar",
                                colorConfirmar = Color.parseColor("#B91C1C")
                            ) {
                                lifecycleScope.launch {
                                    repository.actualizarEstadoOrden(orden.id, EstadoOrden.REEMBOLSADO)
                                    Toast.makeText(this@ReembolsosActivity, "Orden reembolsada", Toast.LENGTH_SHORT).show()
                                    cargarOrdenes()
                                }
                            }
                        }
                    }
                    card.addView(btnReembolsar)
                }

                binding.contenedorOrdenesReembolso.addView(card)
            }
        }
    }
}
package com.example.foodinsane.ui

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.foodinsane.databinding.ActivityCocinaBinding
import com.example.foodinsane.model.EstadoOrden
import com.example.foodinsane.repository.PosRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

class CocinaActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCocinaBinding
    private val repository = PosRepository()
    private lateinit var adapter: CocinaAdapter
    private var tenantId: String = "negocio_demo"

    // Control para detectar solo órdenes recién llegadas
    private val idsOrdenesConocidas = mutableSetOf<String>()
    private var cargaInicialCompleta = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Mantener pantalla encendida mientras Cocina esté abierta
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        binding = ActivityCocinaBinding.inflate(layoutInflater)
        setContentView(binding.root)

        tenantId = intent.getStringExtra("TENANT_ID") ?: "negocio_demo"
        val nombreNegocio = intent.getStringExtra("NOMBRE_NEGOCIO") ?: "Cocina"
        binding.tvHeaderCocina.text = "$nombreNegocio - COCINA"

        adapter = CocinaAdapter { orden ->
            marcarOrdenComoLista(orden.id, orden.folioDia)
        }

        binding.rvOrdenesCocina.layoutManager = LinearLayoutManager(this)
        binding.rvOrdenesCocina.adapter = adapter

        binding.btnSalirCocina.setOnClickListener { finish() }

        escucharOrdenesEnTiempoReal()
    }

    private fun escucharOrdenesEnTiempoReal() {
        lifecycleScope.launch {
            repository.escucharOrdenesCocina(tenantId)
                .catch { e ->
                    Toast.makeText(
                        this@CocinaActivity,
                        "Error al escuchar órdenes: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
                .collect { ordenes ->
                    val idsActuales = ordenes.map { it.id }.toSet()

                    // Si ya pasó la carga inicial y hay al menos un ID nuevo, disparar alerta
                    if (cargaInicialCompleta) {
                        val hayOrdenNueva = idsActuales.any { it !in idsOrdenesConocidas }
                        if (hayOrdenNueva) {
                            notificarNuevaComanda()
                        }
                    }

                    idsOrdenesConocidas.clear()
                    idsOrdenesConocidas.addAll(idsActuales)
                    cargaInicialCompleta = true

                    binding.tvHeaderCocina.text = "COCINA - PENDIENTES (${ordenes.size})"
                    binding.tvSinOrdenes.visibility = if (ordenes.isEmpty()) View.VISIBLE else View.GONE
                    binding.rvOrdenesCocina.visibility = if (ordenes.isEmpty()) View.GONE else View.VISIBLE
                    adapter.actualizarLista(ordenes)
                }
        }
    }

    private fun notificarNuevaComanda() {
        // 1. Vibración corta doble
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                manager.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 250, 120, 250), -1)
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(400)
            }
        } catch (_: Exception) { }

        // 2. Doble timbre acústico claro
        lifecycleScope.launch {
            try {
                val toneGen = ToneGenerator(AudioManager.STREAM_ALARM, 100)
                toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 350)
                delay(400)
                toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 350)
                delay(450)
                toneGen.release()
            } catch (_: Exception) { }
        }
    }

    private fun marcarOrdenComoLista(ordenId: String, folio: Int) {
        lifecycleScope.launch {
            try {
                repository.actualizarEstadoOrden(ordenId, EstadoOrden.LISTO)
                Toast.makeText(this@CocinaActivity, "Orden #$folio marcada como lista", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this@CocinaActivity, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
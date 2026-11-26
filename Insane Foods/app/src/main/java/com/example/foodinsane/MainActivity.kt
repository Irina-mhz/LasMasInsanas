package com.example.foodinsane

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.foodinsane.databinding.ActivityMainBinding
import com.example.foodinsane.repository.PosRepository
import com.example.foodinsane.ui.CajaActivity
import com.example.foodinsane.ui.CocinaActivity
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val repository = PosRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Cargar último tenantId guardado en el dispositivo
        val prefs = getSharedPreferences("pos_prefs", Context.MODE_PRIVATE)
        val ultimoTenant = prefs.getString("tenant_id", "negocio_demo")
        binding.etTenantId.setText(ultimoTenant)

        binding.btnIngresar.setOnClickListener {
            validarAcceso()
        }
    }

    private fun validarAcceso() {
        val tenantId = binding.etTenantId.text.toString().trim().lowercase()
        val pinIngresado = binding.etPin.text.toString().trim()
        val esCaja = binding.rbCaja.isChecked

        if (tenantId.isEmpty()) {
            binding.tilTenantId.error = "Ingresa el ID del negocio"
            return
        }
        if (pinIngresado.length < 4) {
            binding.tilPin.error = "Ingresa un PIN de 4 dígitos"
            return
        }

        binding.tilTenantId.error = null
        binding.tilPin.error = null
        mostrarCarga(true)

        lifecycleScope.launch {
            try {
                // Obtiene la config del negocio o crea una nueva en Firestore si no existe
                val config = repository.obtenerConfigNegocio(tenantId)

                val pinValido = if (esCaja) {
                    pinIngresado == config.pinAdmin
                } else {
                    pinIngresado == config.pinCocina
                }

                if (!pinValido) {
                    mostrarCarga(false)
                    binding.tilPin.error = "PIN incorrecto para este rol"
                    return@launch
                }

                // Guardar tenantId en preferencias locales
                getSharedPreferences("pos_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putString("tenant_id", tenantId)
                    .apply()

                mostrarCarga(false)

                val destino = if (esCaja) CajaActivity::class.java else CocinaActivity::class.java
                val intent = Intent(this@MainActivity, destino).apply {
                    putExtra("TENANT_ID", tenantId)
                    putExtra("NOMBRE_NEGOCIO", config.nombreNegocio)
                }
                startActivity(intent)

            } catch (e: Exception) {
                mostrarCarga(false)
                Toast.makeText(
                    this@MainActivity,
                    "Error de conexión con Firebase: ${e.message}",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun mostrarCarga(cargando: Boolean) {
        binding.progressBar.visibility = if (cargando) View.VISIBLE else View.GONE
        binding.btnIngresar.isEnabled = !cargando
    }
}
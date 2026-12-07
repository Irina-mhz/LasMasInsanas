package com.example.foodinsane.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.foodinsane.databinding.ActivityRegistroNegocioBinding
import com.example.foodinsane.repository.PosRepository
import kotlinx.coroutines.launch

class RegistroNegocioActivity : AppCompatActivity() {

    private lateinit var binding: ActivityRegistroNegocioBinding
    private val repository = PosRepository()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegistroNegocioBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnVolverLogin.setOnClickListener {
            finish()
        }

        binding.btnRegistrarNegocio.setOnClickListener {
            registrar()
        }
    }

    private fun registrar() {
        val negocio = binding.etNombreNegocio.text.toString().trim()
        val admin = binding.etNombreAdmin.text.toString().trim()
        val correo = binding.etCorreoRegistro.text.toString().trim()
        val pass = binding.etPasswordRegistro.text.toString().trim()

        if (negocio.isEmpty() || admin.isEmpty() || correo.isEmpty() || pass.length < 6) {
            Toast.makeText(
                this,
                "Completa todos los campos (contraseña mín. 6 caracteres)",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        mostrarCarga(true)
        lifecycleScope.launch {
            try {
                val nuevoAdmin = repository.registrarNuevoNegocioConAdmin(negocio, admin, correo, pass)
                mostrarCarga(false)
                Toast.makeText(this@RegistroNegocioActivity, "¡Bienvenido a $negocio!", Toast.LENGTH_SHORT).show()

                val intent = Intent(this@RegistroNegocioActivity, CajaActivity::class.java).apply {
                    putExtra("TENANT_ID", nuevoAdmin.tenantId)
                    putExtra("USER_UID", nuevoAdmin.uid)
                    putExtra("USER_NOMBRE", nuevoAdmin.nombre)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(intent)
            } catch (e: Exception) {
                mostrarCarga(false)
                Toast.makeText(this@RegistroNegocioActivity, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun mostrarCarga(cargando: Boolean) {
        binding.progressRegistro.visibility = if (cargando) View.VISIBLE else View.GONE
        binding.btnRegistrarNegocio.isEnabled = !cargando
        binding.btnVolverLogin.isEnabled = !cargando
    }
}
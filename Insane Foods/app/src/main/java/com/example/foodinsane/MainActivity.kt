package com.example.foodinsane

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.foodinsane.databinding.ActivityMainBinding
import com.example.foodinsane.model.RolUsuario
import com.example.foodinsane.model.Usuario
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

        binding.btnIngresar.setOnClickListener { iniciarSesion() }
        binding.btnCrearCuenta.setOnClickListener {
            startActivity(Intent(this, com.example.foodinsane.ui.RegistroNegocioActivity::class.java))
        }
    }

    private fun iniciarSesion() {
        val correo = binding.etCorreo.text.toString().trim()
        val pass = binding.etPassword.text.toString().trim()

        if (correo.isEmpty() || pass.isEmpty()) {
            Toast.makeText(this, "Ingresa tu correo y contraseña", Toast.LENGTH_SHORT).show()
            return
        }

        mostrarCarga(true)
        lifecycleScope.launch {
            try {
                val usuario = repository.iniciarSesion(correo, pass)
                mostrarCarga(false)
                redirigirSegunRol(usuario)
            } catch (e: Exception) {
                mostrarCarga(false)
                Toast.makeText(this@MainActivity, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun mostrarDialogoCrearCuenta() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }

        val etNegocio = EditText(this).apply { hint = "Nombre de tu negocio (ej. Crepas Luna)" }
        val etNombreAdmin = EditText(this).apply { hint = "Tu nombre (Administrador)" }
        val etCorreoNuevo = EditText(this).apply {
            hint = "Correo electrónico"
            inputType = InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }
        val etPassNueva = EditText(this).apply {
            hint = "Contraseña (mínimo 6 caracteres)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }

        layout.addView(etNegocio)
        layout.addView(etNombreAdmin)
        layout.addView(etCorreoNuevo)
        layout.addView(etPassNueva)

        AlertDialog.Builder(this)
            .setTitle("Registrar Negocio y Cuenta")
            .setView(layout)
            .setPositiveButton("Crear Cuenta") { _, _ ->
                val negocio = etNegocio.text.toString().trim()
                val admin = etNombreAdmin.text.toString().trim()
                val correo = etCorreoNuevo.text.toString().trim()
                val pass = etPassNueva.text.toString().trim()

                if (negocio.isEmpty() || admin.isEmpty() || correo.isEmpty() || pass.length < 6) {
                    Toast.makeText(this, "Completa todos los campos (contraseña mín. 6 caracteres)", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }

                mostrarCarga(true)
                lifecycleScope.launch {
                    try {
                        val nuevoAdmin = repository.registrarNuevoNegocioConAdmin(negocio, admin, correo, pass)
                        mostrarCarga(false)
                        Toast.makeText(this@MainActivity, "¡Bienvenido, $admin!", Toast.LENGTH_SHORT).show()
                        redirigirSegunRol(nuevoAdmin)
                    } catch (e: Exception) {
                        mostrarCarga(false)
                        Toast.makeText(this@MainActivity, "Error al registrar: ${e.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun redirigirSegunRol(usuario: Usuario) {
        val destino = if (usuario.rol == RolUsuario.ADMIN_CAJA) {
            CajaActivity::class.java
        } else {
            CocinaActivity::class.java
        }

        val intent = Intent(this, destino).apply {
            putExtra("TENANT_ID", usuario.tenantId)
            putExtra("USER_UID", usuario.uid)
            putExtra("USER_NOMBRE", usuario.nombre)
        }
        startActivity(intent)
        finish()
    }

    private fun mostrarCarga(cargando: Boolean) {
        binding.progressBar.visibility = if (cargando) View.VISIBLE else View.GONE
        binding.btnIngresar.isEnabled = !cargando
        binding.btnCrearCuenta.setOnClickListener {
            startActivity(Intent(this, com.example.foodinsane.ui.RegistroNegocioActivity::class.java))
        }
    }
}
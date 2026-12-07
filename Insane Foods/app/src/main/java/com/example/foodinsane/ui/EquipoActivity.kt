package com.example.foodinsane.ui

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.foodinsane.R
import com.example.foodinsane.databinding.ActivityEquipoBinding
import com.example.foodinsane.model.RolUsuario
import com.example.foodinsane.repository.PosRepository
import kotlinx.coroutines.launch

class EquipoActivity : AppCompatActivity() {

    private lateinit var binding: ActivityEquipoBinding
    private val repository = PosRepository()
    private var tenantId = ""
    private var miUid = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityEquipoBinding.inflate(layoutInflater)
        setContentView(binding.root)

        tenantId = intent.getStringExtra("TENANT_ID") ?: ""
        miUid = intent.getStringExtra("USER_UID") ?: ""

        binding.btnVolverEquipo.setOnClickListener { finish() }
        binding.btnGuardarEmpleado.setOnClickListener { guardarEmpleado() }

        cargarUsuarios()
    }

    private fun guardarEmpleado() {
        val nombre = binding.etNombreEmpleado.text.toString().trim()
        val correo = binding.etCorreoEmpleado.text.toString().trim()
        val pass = binding.etPassEmpleado.text.toString().trim()
        val rol = if (binding.rbRolAdmin.isChecked) RolUsuario.ADMIN_CAJA else RolUsuario.COCINERO

        if (nombre.isEmpty() || correo.isEmpty() || pass.length < 6) {
            Toast.makeText(this, "Completa todos los campos (contraseña mín. 6 caracteres)", Toast.LENGTH_LONG).show()
            return
        }

        binding.btnGuardarEmpleado.isEnabled = false
        lifecycleScope.launch {
            try {
                repository.crearUsuarioEmpleado(this@EquipoActivity, tenantId, nombre, correo, pass, rol)
                binding.etNombreEmpleado.text.clear()
                binding.etCorreoEmpleado.text.clear()
                binding.etPassEmpleado.text.clear()
                Toast.makeText(this@EquipoActivity, "Usuario '$nombre' registrado", Toast.LENGTH_SHORT).show()
                cargarUsuarios()
            } catch (e: Exception) {
                Toast.makeText(this@EquipoActivity, "Error: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                binding.btnGuardarEmpleado.isEnabled = true
            }
        }
    }

    private fun cargarUsuarios() {
        lifecycleScope.launch {
            val usuarios = repository.obtenerUsuariosNegocio(tenantId)
            binding.contenedorListaUsuarios.removeAllViews()

            for (u in usuarios) {
                val card = LinearLayout(this@EquipoActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = ContextCompat.getDrawable(this@EquipoActivity, R.drawable.bg_input_crema)
                    setPadding(36, 28, 36, 28)
                    val params = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    params.bottomMargin = 20
                    layoutParams = params
                }

                val infoLayout = LinearLayout(this@EquipoActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                val rolTexto = if (u.rol == RolUsuario.ADMIN_CAJA) "Admin / Caja" else "Cocinero"
                val tuTag = if (u.uid == miUid) " (Tú)" else ""

                val tvNombre = TextView(this@EquipoActivity).apply {
                    text = "${u.nombre}$tuTag  •  $rolTexto"
                    textSize = 16f
                    setTextColor(Color.parseColor("#1C1C1A"))
                    setTypeface(null, android.graphics.Typeface.BOLD)
                }

                val tvCorreo = TextView(this@EquipoActivity).apply {
                    text = u.correo
                    textSize = 13f
                    setTextColor(Color.parseColor("#593E23"))
                }

                infoLayout.addView(tvNombre)
                infoLayout.addView(tvCorreo)
                card.addView(infoLayout)

                if (u.uid != miUid) {
                    val btnEliminar = TextView(this@EquipoActivity).apply {
                        text = "Eliminar"
                        textSize = 13f
                        setTextColor(Color.parseColor("#B91C1C"))
                        setTypeface(null, android.graphics.Typeface.BOLD)
                        setPadding(20, 12, 8, 12)
                        setOnClickListener {
                            InsaneDialog.mostrar(
                                context = this@EquipoActivity,
                                titulo = "Revocar acceso a ${u.nombre}",
                                subtitulo = "Este empleado ya no podrá iniciar sesión en el negocio.",
                                textoConfirmar = "Eliminar",
                                colorConfirmar = Color.parseColor("#B91C1C")
                            ) {
                                lifecycleScope.launch {
                                    repository.eliminarUsuarioNegocio(u.uid)
                                    Toast.makeText(this@EquipoActivity, "Acceso revocado", Toast.LENGTH_SHORT).show()
                                    cargarUsuarios()
                                }
                            }
                        }
                    }
                    card.addView(btnEliminar)
                }

                binding.contenedorListaUsuarios.addView(card)
            }
        }
    }
}
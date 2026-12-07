package com.example.foodinsane.ui

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.foodinsane.R
import com.example.foodinsane.databinding.ActivityGestionMenuBinding
import com.example.foodinsane.model.Categoria
import com.example.foodinsane.model.GrupoVariacion
import com.example.foodinsane.model.OpcionVariacion
import com.example.foodinsane.model.Producto
import com.example.foodinsane.repository.PosRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class GestionMenuActivity : AppCompatActivity() {

    private lateinit var binding: ActivityGestionMenuBinding
    private val repository = PosRepository()
    private var tenantId = ""
    private var listaCategorias = listOf<Categoria>()
    private val gruposNuevoProducto = mutableListOf<GrupoVariacion>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityGestionMenuBinding.inflate(layoutInflater)
        setContentView(binding.root)

        tenantId = intent.getStringExtra("TENANT_ID") ?: ""

        binding.btnVolverMenu.setOnClickListener { finish() }
        binding.btnGuardarCategoria.setOnClickListener { crearCategoria() }
        binding.btnAgregarGrupoNuevo.setOnClickListener {
            dialogoNuevoGrupoVariacion(gruposNuevoProducto) {
                renderizarConstructorVariaciones(binding.contenedorGruposNuevos, gruposNuevoProducto)
            }
        }
        binding.btnGuardarProducto.setOnClickListener { crearProducto() }

        renderizarConstructorVariaciones(binding.contenedorGruposNuevos, gruposNuevoProducto)
        cargarDatosMenu()
    }

    // Dibuja los grupos (ej. "Tipo de leche", "Tamaño") y sus opciones con botones + y ×
    private fun renderizarConstructorVariaciones(
        contenedor: LinearLayout,
        listaGrupos: MutableList<GrupoVariacion>
    ) {
        contenedor.removeAllViews()

        if (listaGrupos.isEmpty()) {
            val tvVacio = TextView(this).apply {
                text = "Sin variaciones (toca '+ Grupo' si lleva opciones como leche, tamaño o toppings)"
                textSize = 12f
                setTextColor(Color.parseColor("#CFCBC0"))
                setPadding(4, 4, 4, 8)
            }
            contenedor.addView(tvVacio)
            return
        }

        listaGrupos.forEachIndexed { idxGrupo, grupo ->
            val cardGrupo = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = ContextCompat.getDrawable(this@GestionMenuActivity, R.drawable.bg_input_crema)
                setPadding(28, 22, 28, 22)
                val params = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                params.bottomMargin = 14
                layoutParams = params
            }

            // Cabecera del grupo
            val headerGrupo = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val tipoSel = if (grupo.seleccionMultiple) "Múltiple" else "Una opción"
            val tvTituloGrupo = TextView(this).apply {
                text = "${grupo.nombreGrupo} ($tipoSel)"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#593E23"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val btnAddOpcion = TextView(this).apply {
                text = "+ Opción"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#2E7D32"))
                setPadding(16, 8, 16, 8)
                setOnClickListener {
                    dialogoNuevaOpcion(listaGrupos, idxGrupo) {
                        renderizarConstructorVariaciones(contenedor, listaGrupos)
                    }
                }
            }

            val btnQuitarGrupo = TextView(this).apply {
                text = "×"
                textSize = 18f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#B91C1C"))
                setPadding(12, 4, 4, 4)
                setOnClickListener {
                    listaGrupos.removeAt(idxGrupo)
                    renderizarConstructorVariaciones(contenedor, listaGrupos)
                }
            }

            headerGrupo.addView(tvTituloGrupo)
            headerGrupo.addView(btnAddOpcion)
            headerGrupo.addView(btnQuitarGrupo)
            cardGrupo.addView(headerGrupo)

            // Lista de opciones dentro de este grupo
            if (grupo.opciones.isEmpty()) {
                val tvSinOpc = TextView(this).apply {
                    text = "Toca '+ Opción' para agregar elementos (ej. Deslactosada, Soya...)"
                    textSize = 12f
                    setTextColor(Color.parseColor("#6E6B5F"))
                    setPadding(0, 8, 0, 0)
                }
                cardGrupo.addView(tvSinOpc)
            } else {
                grupo.opciones.forEachIndexed { idxOpc, opc ->
                    val filaOpc = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(8, 10, 0, 4)
                    }

                    val extraStr = if (opc.precioExtra > 0) " (+$${String.format("%.2f", opc.precioExtra)})" else " (Incluido)"
                    val tvOpc = TextView(this).apply {
                        text = "• ${opc.nombreOpcion}$extraStr"
                        textSize = 13f
                        setTextColor(Color.parseColor("#1C1C1A"))
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    }

                    val btnEliminarOpc = TextView(this).apply {
                        text = "Quitar"
                        textSize = 12f
                        setTextColor(Color.parseColor("#B91C1C"))
                        setPadding(14, 4, 4, 4)
                        setOnClickListener {
                            val nuevasOpciones = grupo.opciones.toMutableList().apply { removeAt(idxOpc) }
                            listaGrupos[idxGrupo] = grupo.copy(opciones = nuevasOpciones)
                            renderizarConstructorVariaciones(contenedor, listaGrupos)
                        }
                    }

                    filaOpc.addView(tvOpc)
                    filaOpc.addView(btnEliminarOpc)
                    cardGrupo.addView(filaOpc)
                }
            }

            contenedor.addView(cardGrupo)
        }
    }

    private fun dialogoNuevoGrupoVariacion(
        listaGrupos: MutableList<GrupoVariacion>,
        onAgregado: () -> Unit
    ) {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val etNombreGrupo = EditText(this).apply {
            hint = "Nombre del grupo (ej. Tipo de leche, Tamaño)"
            background = ContextCompat.getDrawable(this@GestionMenuActivity, R.drawable.bg_input_crema)
            setTextColor(Color.parseColor("#1C1C1A"))
            setHintTextColor(Color.parseColor("#6E6B5F"))
            setPadding(36, 28, 36, 28)
        }

        val cbMultiple = CheckBox(this).apply {
            text = "Permitir elegir varias opciones (ej. Toppings)"
            setTextColor(Color.parseColor("#F2F0E2"))
            setPadding(8, 24, 8, 8)
        }

        layout.addView(etNombreGrupo)
        layout.addView(cbMultiple)

        InsaneDialog.mostrar(
            context = this,
            titulo = "Nuevo Grupo de Variación",
            contenido = layout,
            textoConfirmar = "Agregar Grupo"
        ) {
            val nombre = etNombreGrupo.text.toString().trim()
            if (nombre.isNotEmpty()) {
                listaGrupos.add(
                    GrupoVariacion(
                        nombreGrupo = nombre,
                        obligatorio = !cbMultiple.isChecked,
                        seleccionMultiple = cbMultiple.isChecked,
                        opciones = emptyList()
                    )
                )
                onAgregado()
            }
        }
    }

    private fun dialogoNuevaOpcion(
        listaGrupos: MutableList<GrupoVariacion>,
        idxGrupo: Int,
        onAgregado: () -> Unit
    ) {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val etNombreOpc = EditText(this).apply {
            hint = "Opción (ej. Deslactosada, Grande, Con crema)"
            background = ContextCompat.getDrawable(this@GestionMenuActivity, R.drawable.bg_input_crema)
            setTextColor(Color.parseColor("#1C1C1A"))
            setHintTextColor(Color.parseColor("#6E6B5F"))
            setPadding(36, 28, 36, 28)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.bottomMargin = 20
            layoutParams = params
        }

        val etExtra = EditText(this).apply {
            hint = "Precio extra (0 si no cuesta más)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            background = ContextCompat.getDrawable(this@GestionMenuActivity, R.drawable.bg_input_crema)
            setTextColor(Color.parseColor("#1C1C1A"))
            setHintTextColor(Color.parseColor("#6E6B5F"))
            setPadding(36, 28, 36, 28)
        }

        layout.addView(etNombreOpc)
        layout.addView(etExtra)

        InsaneDialog.mostrar(
            context = this,
            titulo = "Nueva Opción en ${listaGrupos[idxGrupo].nombreGrupo}",
            contenido = layout,
            textoConfirmar = "Agregar"
        ) {
            val nombreOpc = etNombreOpc.text.toString().trim()
            val extra = etExtra.text.toString().toDoubleOrNull() ?: 0.0
            if (nombreOpc.isNotEmpty()) {
                val grupoActual = listaGrupos[idxGrupo]
                val nuevas = grupoActual.opciones.toMutableList().apply {
                    add(OpcionVariacion(nombreOpcion = nombreOpc, precioExtra = extra))
                }
                listaGrupos[idxGrupo] = grupoActual.copy(opciones = nuevas)
                onAgregado()
            }
        }
    }

    private fun crearSpinnerAdapterCrema(items: List<String>): ArrayAdapter<String> {
        return object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getView(position, convertView, parent) as TextView
                v.setTextColor(Color.parseColor("#1C1C1A"))
                v.textSize = 15f
                return v
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                val v = super.getDropDownView(position, convertView, parent) as TextView
                v.setTextColor(Color.parseColor("#1C1C1A"))
                v.setBackgroundColor(Color.parseColor("#F2F0E2"))
                v.setPadding(32, 24, 32, 24)
                return v
            }
        }
    }

    private fun cargarDatosMenu() {
        lifecycleScope.launch {
            listaCategorias = repository.escucharCategorias(tenantId).first()
            val nombresCat = if (listaCategorias.isEmpty()) {
                listOf("Primero crea una categoría arriba")
            } else {
                listaCategorias.map { it.nombre }
            }

            binding.spinnerCategoriasMenu.adapter = crearSpinnerAdapterCrema(nombresCat)

            val productos = repository.escucharProductos(tenantId).first()
            binding.contenedorProductosMenu.removeAllViews()

            for (prod in productos) {
                val catNombre = listaCategorias.find { it.id == prod.categoriaId }?.nombre ?: "Sin categoría"

                val card = LinearLayout(this@GestionMenuActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = ContextCompat.getDrawable(this@GestionMenuActivity, R.drawable.bg_input_crema)
                    setPadding(36, 26, 36, 26)
                    val params = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    params.bottomMargin = 16
                    layoutParams = params
                }

                val infoCol = LinearLayout(this@GestionMenuActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                val tvInfo = TextView(this@GestionMenuActivity).apply {
                    text = "${prod.nombre}  —  $${String.format("%.2f", prod.precioBase)}"
                    textSize = 15f
                    setTextColor(Color.parseColor("#1C1C1A"))
                    setTypeface(null, Typeface.BOLD)
                }

                val numGrupos = prod.gruposVariaciones.size
                val varInfo = if (numGrupos > 0) " • $numGrupos grupo(s) de variación" else ""
                val tvCat = TextView(this@GestionMenuActivity).apply {
                    text = "Categoría: $catNombre$varInfo"
                    textSize = 12f
                    setTextColor(Color.parseColor("#593E23"))
                }

                infoCol.addView(tvInfo)
                infoCol.addView(tvCat)

                val tvEstado = TextView(this@GestionMenuActivity).apply {
                    text = if (prod.disponible) "Disponible" else "AGOTADO"
                    textSize = 13f
                    setTextColor(
                        if (prod.disponible) Color.parseColor("#2E7D32")
                        else Color.parseColor("#B91C1C")
                    )
                    setTypeface(null, Typeface.BOLD)
                }

                card.addView(infoCol)
                card.addView(tvEstado)
                card.setOnClickListener { mostrarOpcionesProducto(prod) }

                binding.contenedorProductosMenu.addView(card)
            }
        }
    }

    private fun mostrarOpcionesProducto(prod: Producto) {
        val contenedor = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        fun crearBotonOpcion(texto: String, colorTexto: Int = Color.parseColor("#1C1C1A"), accion: () -> Unit): TextView {
            return TextView(this).apply {
                text = texto
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(colorTexto)
                background = ContextCompat.getDrawable(this@GestionMenuActivity, R.drawable.bg_input_crema)
                setPadding(36, 28, 36, 28)
                val params = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                params.bottomMargin = 18
                layoutParams = params
                setOnClickListener { accion() }
            }
        }

        var modalOpciones: androidx.appcompat.app.AlertDialog? = null

        contenedor.addView(crearBotonOpcion("✏Editar producto, categoría y variaciones") {
            modalOpciones?.dismiss()
            dialogoEditarProducto(prod)
        })

        val textoDisp = if (prod.disponible) "Marcar como AGOTADO" else "Marcar como DISPONIBLE"
        contenedor.addView(crearBotonOpcion(textoDisp) {
            modalOpciones?.dismiss()
            lifecycleScope.launch {
                repository.guardarProducto(prod.copy(disponible = !prod.disponible))
                cargarDatosMenu()
            }
        })

        contenedor.addView(crearBotonOpcion("Eliminar producto", Color.parseColor("#B91C1C")) {
            modalOpciones?.dismiss()
            InsaneDialog.mostrar(
                context = this,
                titulo = "¿Eliminar '${prod.nombre}'?",
                subtitulo = "Se borrará permanentemente del catálogo.",
                textoConfirmar = "Eliminar",
                colorConfirmar = Color.parseColor("#B91C1C")
            ) {
                lifecycleScope.launch {
                    repository.eliminarProducto(prod.id)
                    Toast.makeText(this@GestionMenuActivity, "Producto eliminado", Toast.LENGTH_SHORT).show()
                    cargarDatosMenu()
                }
            }
        })

        modalOpciones = InsaneDialog.mostrar(
            context = this,
            titulo = prod.nombre,
            contenido = contenedor,
            textoConfirmar = null,
            textoCancelar = "Cerrar"
        )
    }

    private fun dialogoEditarProducto(prod: Producto) {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val spCat = Spinner(this).apply {
            background = ContextCompat.getDrawable(this@GestionMenuActivity, R.drawable.bg_input_crema)
            adapter = crearSpinnerAdapterCrema(listaCategorias.map { it.nombre })
            val idxActual = listaCategorias.indexOfFirst { it.id == prod.categoriaId }
            if (idxActual >= 0) setSelection(idxActual)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                125
            )
            params.bottomMargin = 18
            layoutParams = params
        }

        val etNombre = EditText(this).apply {
            hint = "Nombre del producto"
            setText(prod.nombre)
            background = ContextCompat.getDrawable(this@GestionMenuActivity, R.drawable.bg_input_crema)
            setTextColor(Color.parseColor("#1C1C1A"))
            setPadding(36, 26, 36, 26)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.bottomMargin = 18
            layoutParams = params
        }

        val etPrecio = EditText(this).apply {
            hint = "Precio base"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(prod.precioBase.toString())
            background = ContextCompat.getDrawable(this@GestionMenuActivity, R.drawable.bg_input_crema)
            setTextColor(Color.parseColor("#1C1C1A"))
            setPadding(36, 26, 36, 26)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.bottomMargin = 20
            layoutParams = params
        }

        val gruposEditables = prod.gruposVariaciones.toMutableList()
        val contenedorVarsEdit = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val btnAddGrupoEdit = TextView(this).apply {
            text = "+ Agregar grupo de variación"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#F2D096"))
            setPadding(4, 8, 4, 14)
            setOnClickListener {
                dialogoNuevoGrupoVariacion(gruposEditables) {
                    renderizarConstructorVariaciones(contenedorVarsEdit, gruposEditables)
                }
            }
        }

        renderizarConstructorVariaciones(contenedorVarsEdit, gruposEditables)

        layout.addView(spCat)
        layout.addView(etNombre)
        layout.addView(etPrecio)
        layout.addView(btnAddGrupoEdit)
        layout.addView(contenedorVarsEdit)

        InsaneDialog.mostrar(
            context = this,
            titulo = "Editar Producto",
            contenido = layout,
            textoConfirmar = "Guardar Cambios"
        ) {
            val nuevoNombre = etNombre.text.toString().trim()
            val nuevoPrecio = etPrecio.text.toString().toDoubleOrNull()
            if (nuevoNombre.isEmpty() || nuevoPrecio == null || nuevoPrecio <= 0.0) {
                Toast.makeText(this, "Nombre o precio inválido", Toast.LENGTH_SHORT).show()
                return@mostrar
            }

            val nuevaCatId = if (listaCategorias.isNotEmpty()) {
                listaCategorias[spCat.selectedItemPosition].id
            } else prod.categoriaId

            val gruposValidados = gruposEditables.filter { it.opciones.isNotEmpty() }

            lifecycleScope.launch {
                repository.guardarProducto(
                    prod.copy(
                        nombre = nuevoNombre,
                        precioBase = nuevoPrecio,
                        categoriaId = nuevaCatId,
                        gruposVariaciones = gruposValidados
                    )
                )
                Toast.makeText(this@GestionMenuActivity, "Producto actualizado", Toast.LENGTH_SHORT).show()
                cargarDatosMenu()
            }
        }
    }

    private fun crearCategoria() {
        val nombre = binding.etNuevaCategoria.text.toString().trim()
        if (nombre.isEmpty()) {
            Toast.makeText(this, "Escribe el nombre de la categoría", Toast.LENGTH_SHORT).show()
            return
        }

        lifecycleScope.launch {
            repository.guardarCategoria(Categoria(tenantId = tenantId, nombre = nombre, activa = true))
            binding.etNuevaCategoria.text.clear()
            Toast.makeText(this@GestionMenuActivity, "Categoría agregada", Toast.LENGTH_SHORT).show()
            cargarDatosMenu()
        }
    }

    private fun crearProducto() {
        if (listaCategorias.isEmpty()) {
            Toast.makeText(this, "Crea primero una categoría", Toast.LENGTH_SHORT).show()
            return
        }

        val nombre = binding.etNombreProducto.text.toString().trim()
        val precio = binding.etPrecioProducto.text.toString().toDoubleOrNull()
        if (nombre.isEmpty() || precio == null || precio <= 0.0) {
            Toast.makeText(this, "Ingresa nombre y precio válido", Toast.LENGTH_SHORT).show()
            return
        }

        val categoriaSel = listaCategorias[binding.spinnerCategoriasMenu.selectedItemPosition]
        val gruposValidados = gruposNuevoProducto.filter { it.opciones.isNotEmpty() }

        val nuevoProducto = Producto(
            tenantId = tenantId,
            categoriaId = categoriaSel.id,
            nombre = nombre,
            precioBase = precio,
            disponible = true,
            gruposVariaciones = gruposValidados
        )

        lifecycleScope.launch {
            repository.guardarProducto(nuevoProducto)
            binding.etNombreProducto.text.clear()
            binding.etPrecioProducto.text.clear()
            gruposNuevoProducto.clear()
            renderizarConstructorVariaciones(binding.contenedorGruposNuevos, gruposNuevoProducto)
            Toast.makeText(this@GestionMenuActivity, "Producto '$nombre' agregado", Toast.LENGTH_SHORT).show()
            cargarDatosMenu()
        }
    }
}
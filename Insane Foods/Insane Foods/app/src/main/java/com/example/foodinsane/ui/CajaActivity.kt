package com.example.foodinsane.ui

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.example.foodinsane.databinding.ActivityCajaBinding
import com.example.foodinsane.kernel.PosKernel
import com.example.foodinsane.model.*
import com.example.foodinsane.repository.PosRepository
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch

class CajaActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCajaBinding
    private val repository = PosRepository()
    private lateinit var adapter: ProductoCajaAdapter

    private var tenantId: String = "negocio_demo"
    private var configNegocio = TenantConfig()

    private var todasCategorias: List<Categoria> = emptyList()
    private var todosProductos: List<Producto> = emptyList()
    private var categoriaSeleccionadaId: String? = null

    private val carrito = mutableListOf<ItemOrden>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCajaBinding.inflate(layoutInflater)
        setContentView(binding.root)

        tenantId = intent.getStringExtra("TENANT_ID") ?: "negocio_demo"

        adapter = ProductoCajaAdapter { producto ->
            manejarSeleccionProducto(producto)
        }
        binding.rvProductosCaja.layoutManager = GridLayoutManager(this, 2)
        binding.rvProductosCaja.adapter = adapter

        configurarBotones()
        cargarConfiguracionYDatos()
    }

    private fun cargarConfiguracionYDatos() {
        lifecycleScope.launch {
            configNegocio = repository.obtenerConfigNegocio(tenantId)
            aplicarConfiguracionKernel()
        }

        lifecycleScope.launch {
            repository.escucharCategorias(tenantId).collect { cats ->
                todasCategorias = cats
                renderizarChipsCategorias()
            }
        }

        lifecycleScope.launch {
            repository.escucharProductos(tenantId).collect { prods ->
                todosProductos = prods
                filtrarProductos()
            }
        }
    }

    private fun aplicarConfiguracionKernel() {
        binding.tvTituloCaja.text = configNegocio.nombreNegocio
        binding.rbLlevar.text = "Para llevar (+$${String.format("%.2f", configNegocio.cargoParaLlevar)})"
        // Mostrar u ocultar botón de reembolsos según configuración del dueño
        binding.btnReembolsos.visibility = if (configNegocio.habilitarReembolsos) View.VISIBLE else View.GONE
        actualizarTotalesUI()
    }

    private fun configurarBotones() {
        binding.rgTipoConsumo.setOnCheckedChangeListener { _, _ -> actualizarTotalesUI() }

        binding.btnVerCarrito.setOnClickListener { mostrarDetalleCarrito() }
        binding.btnCobrar.setOnClickListener {
            if (carrito.isEmpty()) {
                Toast.makeText(this, "Agrega al menos un producto", Toast.LENGTH_SHORT).show()
            } else {
                mostrarDialogoCobro()
            }
        }

        binding.btnAdminMenu.setOnClickListener { mostrarMenuGestionCatalogo() }
        binding.btnEstadisticas.setOnClickListener { mostrarEstadisticasDelDia() }
        binding.btnReembolsos.setOnClickListener { mostrarDialogoReembolsos() }
        binding.btnAjustesKernel.setOnClickListener { mostrarAjustesKernel() }
    }

    private fun renderizarChipsCategorias() {
        binding.chipGroupCategorias.removeAllViews()

        val chipTodas = Chip(this).apply {
            text = "Todas"
            isCheckable = true
            isChecked = categoriaSeleccionadaId == null
            setOnClickListener {
                categoriaSeleccionadaId = null
                filtrarProductos()
            }
        }
        binding.chipGroupCategorias.addView(chipTodas)

        todasCategorias.forEach { cat ->
            val chip = Chip(this).apply {
                text = cat.nombre
                isCheckable = true
                isChecked = categoriaSeleccionadaId == cat.id
                setOnClickListener {
                    categoriaSeleccionadaId = cat.id
                    filtrarProductos()
                }
            }
            binding.chipGroupCategorias.addView(chip)
        }
    }

    private fun filtrarProductos() {
        val filtrados = todosProductos.filter { prod ->
            prod.disponible && (categoriaSeleccionadaId == null || prod.categoriaId == categoriaSeleccionadaId)
        }
        binding.tvSinProductos.visibility = if (filtrados.isEmpty()) View.VISIBLE else View.GONE
        binding.rvProductosCaja.visibility = if (filtrados.isEmpty()) View.GONE else View.VISIBLE
        adapter.actualizarLista(filtrados)
    }

    // --- SELECCIÓN DE PRODUCTO Y VARIACIONES ---
    private fun manejarSeleccionProducto(producto: Producto) {
        if (producto.gruposVariaciones.isEmpty()) {
            agregarAlCarrito(producto, emptyList(), "")
            return
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }

        val seleccionesUnicas = mutableMapOf<Int, RadioGroup>()
        val seleccionesMultiples = mutableListOf<Pair<CheckBox, OpcionVariacion>>()

        producto.gruposVariaciones.forEachIndexed { index, grupo ->
            val tvGrupo = TextView(this).apply {
                text = "${grupo.nombreGrupo}${if (grupo.obligatorio) " *" else ""}"
                textSize = 15f
                setPadding(0, 16, 0, 8)
            }
            layout.addView(tvGrupo)

            if (!grupo.seleccionMultiple) {
                val rg = RadioGroup(this)
                grupo.opciones.forEachIndexed { opIdx, opcion ->
                    val rb = RadioButton(this).apply {
                        id = View.generateViewId()
                        val extra = if (opcion.precioExtra > 0) " (+$${opcion.precioExtra})" else ""
                        text = "${opcion.nombreOpcion}$extra"
                        tag = opcion
                        if (opIdx == 0 && grupo.obligatorio) isChecked = true
                    }
                    rg.addView(rb)
                }
                seleccionesUnicas[index] = rg
                layout.addView(rg)
            } else {
                grupo.opciones.forEach { opcion ->
                    val cb = CheckBox(this).apply {
                        val extra = if (opcion.precioExtra > 0) " (+$${opcion.precioExtra})" else ""
                        text = "${opcion.nombreOpcion}$extra"
                    }
                    seleccionesMultiples.add(Pair(cb, opcion))
                    layout.addView(cb)
                }
            }
        }

        val etNota = EditText(this).apply {
            hint = "Nota especial para cocina (opcional)"
        }
        layout.addView(etNota)

        AlertDialog.Builder(this)
            .setTitle(producto.nombre)
            .setView(ScrollView(this).apply { addView(layout) })
            .setPositiveButton("Agregar") { _, _ ->
                val elegidas = mutableListOf<OpcionVariacion>()
                seleccionesUnicas.values.forEach { rg ->
                    val checkedId = rg.checkedRadioButtonId
                    if (checkedId != -1) {
                        val rb = rg.findViewById<RadioButton>(checkedId)
                        (rb.tag as? OpcionVariacion)?.let { elegidas.add(it) }
                    }
                }
                seleccionesMultiples.forEach { (cb, opcion) ->
                    if (cb.isChecked) elegidas.add(opcion)
                }
                agregarAlCarrito(producto, elegidas, etNota.text.toString().trim())
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun agregarAlCarrito(producto: Producto, variaciones: List<OpcionVariacion>, nota: String) {
        carrito.add(
            ItemOrden(
                productoId = producto.id,
                nombreProducto = producto.nombre,
                cantidad = 1,
                precioUnitarioBase = producto.precioBase,
                variacionesSeleccionadas = variaciones,
                notaEspecial = nota
            )
        )
        actualizarTotalesUI()
    }

    private fun actualizarTotalesUI() {
        val tipo = if (binding.rbLlevar.isChecked) TipoConsumo.LLEVAR else TipoConsumo.LOCAL
        val (_, total) = PosKernel.calcularTotalOrden(carrito, tipo, configNegocio)
        binding.tvResumenCarrito.text = "Orden actual (${carrito.size} art.)"
        binding.btnCobrar.text = "COBRAR $${String.format("%.2f", total)}"
    }

    private fun mostrarDetalleCarrito() {
        if (carrito.isEmpty()) {
            Toast.makeText(this, "La orden está vacía", Toast.LENGTH_SHORT).show()
            return
        }
        val resumen = carrito.mapIndexed { idx, item ->
            val vars = if (item.variacionesSeleccionadas.isNotEmpty())
                " (${item.variacionesSeleccionadas.joinToString { it.nombreOpcion }})" else ""
            "${idx + 1}. ${item.nombreProducto}$vars - $${String.format("%.2f", item.calcularSubtotal())}"
        }.joinToString("\n")

        AlertDialog.Builder(this)
            .setTitle("Detalle de Orden")
            .setMessage(resumen)
            .setPositiveButton("Cerrar", null)
            .setNegativeButton("Vaciar Orden") { _, _ ->
                carrito.clear()
                actualizarTotalesUI()
            }
            .show()
    }

    // --- COBRO, ENVÍO A COCINA Y TICKET OPCIONAL ---
    private fun mostrarDialogoCobro() {
        val tipo = if (binding.rbLlevar.isChecked) TipoConsumo.LLEVAR else TipoConsumo.LOCAL
        val (cargoEmpaque, total) = PosKernel.calcularTotalOrden(carrito, tipo, configNegocio)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }

        val tvTotal = TextView(this).apply {
            text = "Total a cobrar: $${String.format("%.2f", total)}"
            textSize = 20f
            setPadding(0, 0, 0, 16)
        }
        layout.addView(tvTotal)

        val rgPago = RadioGroup(this)
        val rbEfectivo = RadioButton(this).apply { text = "Efectivo"; isChecked = true }
        val rbTarjeta = RadioButton(this).apply { text = "Tarjeta" }
        val rbTransferencia = RadioButton(this).apply { text = "Transferencia" }
        rgPago.addView(rbEfectivo)
        rgPago.addView(rbTarjeta)
        rgPago.addView(rbTransferencia)
        layout.addView(rgPago)

        val cbTicket = CheckBox(this).apply {
            text = "Generar ticket para el cliente (sin factura)"
            isChecked = false
        }
        layout.addView(cbTicket)

        AlertDialog.Builder(this)
            .setTitle("Registrar Pago")
            .setView(layout)
            .setPositiveButton("Confirmar y Enviar a Cocina") { _, _ ->
                val metodo = when {
                    rbTarjeta.isChecked -> MetodoPago.TARJETA
                    rbTransferencia.isChecked -> MetodoPago.TRANSFERENCIA
                    else -> MetodoPago.EFECTIVO
                }
                procesarOrden(tipo, cargoEmpaque, total, metodo, cbTicket.isChecked)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun procesarOrden(
        tipo: TipoConsumo,
        cargoEmpaque: Double,
        total: Double,
        metodo: MetodoPago,
        imprimirTicket: Boolean
    ) {
        lifecycleScope.launch {
            try {
                val nuevaOrden = Orden(
                    tenantId = tenantId,
                    tipoConsumo = tipo,
                    cargoEmpaque = cargoEmpaque,
                    metodoPago = metodo,
                    items = carrito.toList(),
                    total = total
                )
                val ordenGuardada = repository.registrarNuevaOrden(nuevaOrden)
                carrito.clear()
                binding.rbLocal.isChecked = true
                actualizarTotalesUI()

                Toast.makeText(
                    this@CajaActivity,
                    "Orden #${String.format("%03d", ordenGuardada.folioDia)} enviada a cocina",
                    Toast.LENGTH_SHORT
                ).show()

                if (imprimirTicket) {
                    mostrarVistaPreviaTicket(ordenGuardada)
                }
            } catch (e: Exception) {
                Toast.makeText(this@CajaActivity, "Error al cobrar: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun mostrarVistaPreviaTicket(orden: Orden) {
        val textoTicket = PosKernel.generarTextoTicket(orden, configNegocio)
        AlertDialog.Builder(this)
            .setTitle("Recibo de Compra #${String.format("%03d", orden.folioDia)}")
            .setMessage(textoTicket)
            .setPositiveButton("Enviar Imagen") { _, _ ->
                compartirArchivoTicket(orden, esPdf = false)
            }
            .setNeutralButton("Enviar PDF") { _, _ ->
                compartirArchivoTicket(orden, esPdf = true)
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    private fun compartirArchivoTicket(orden: Orden, esPdf: Boolean) {
        try {
            val uri = if (esPdf) {
                com.example.foodinsane.kernel.TicketGenerator.generarPdfUri(this, orden, configNegocio)
            } else {
                com.example.foodinsane.kernel.TicketGenerator.generarImagenUri(this, orden, configNegocio)
            }
            val mime = if (esPdf) "application/pdf" else "image/png"

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Enviar recibo al cliente"))
        } catch (e: Exception) {
            Toast.makeText(this, "Error al generar recibo: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // --- GESTIÓN DE CATÁLOGO (CATEGORÍAS, PRODUCTOS Y VARIACIONES) ---
    private fun mostrarMenuGestionCatalogo() {
        val opciones = arrayOf("Agregar Categoría", "Agregar Producto (con Variaciones)", "Editar / Agotar Producto")
        AlertDialog.Builder(this)
            .setTitle("Gestión del Menú")
            .setItems(opciones) { _, which ->
                when (which) {
                    0 -> dialogoNuevaCategoria()
                    1 -> dialogoNuevoProducto()
                    2 -> dialogoEditarProducto()
                }
            }
            .show()
    }

    private fun dialogoNuevaCategoria() {
        val etNombre = EditText(this).apply { hint = "Nombre (ej. Malteadas, Tortas, Crepas)" }
        AlertDialog.Builder(this)
            .setTitle("Nueva Categoría")
            .setView(etNombre)
            .setPositiveButton("Guardar") { _, _ ->
                val nombre = etNombre.text.toString().trim()
                if (nombre.isNotEmpty()) {
                    lifecycleScope.launch {
                        repository.guardarCategoria(Categoria(tenantId = tenantId, nombre = nombre))
                        Toast.makeText(this@CajaActivity, "Categoría agregada", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun dialogoNuevoProducto(productoEditar: Producto? = null) {
        if (todasCategorias.isEmpty()) {
            Toast.makeText(this, "Primero crea al menos una categoría", Toast.LENGTH_SHORT).show()
            return
        }

        val layoutPrincipal = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }

        val spCategoria = Spinner(this)
        val nombresCats = todasCategorias.map { it.nombre }
        spCategoria.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, nombresCats)
        productoEditar?.let { prod ->
            val idx = todasCategorias.indexOfFirst { it.id == prod.categoriaId }
            if (idx >= 0) spCategoria.setSelection(idx)
        }

        val etNombre = EditText(this).apply {
            hint = "Nombre del producto (ej. Malteada Especial)"
            setText(productoEditar?.nombre ?: "")
        }
        val etPrecio = EditText(this).apply {
            hint = "Precio base (ej. 65.00)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(productoEditar?.precioBase?.toString() ?: "")
        }

        val cbDisponible = CheckBox(this).apply {
            text = "Producto disponible a la venta"
            isChecked = productoEditar?.disponible ?: true
        }

        layoutPrincipal.addView(spCategoria)
        layoutPrincipal.addView(etNombre)
        layoutPrincipal.addView(etPrecio)
        layoutPrincipal.addView(cbDisponible)

        // Contenedor dinámico para múltiples grupos de variaciones
        val tvTituloVar = TextView(this).apply {
            text = "Grupos de Variaciones:"
            textSize = 15f
            setPadding(0, 20, 0, 8)
        }
        layoutPrincipal.addView(tvTituloVar)

        val contenedorGrupos = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        layoutPrincipal.addView(contenedorGrupos)

        // Lista de referencias a los bloques visuales de cada grupo
        data class GrupoFormView(
            val vistaRaiz: View,
            val etNombreGrupo: EditText,
            val etOpciones: EditText,
            val cbMultiple: CheckBox,
            val cbObligatorio: CheckBox
        )
        val formulariosGrupos = mutableListOf<GrupoFormView>()

        fun agregarFilaGrupo(grupoExistente: GrupoVariacion? = null) {
            val cardGrupo = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(24, 16, 24, 16)
                setBackgroundColor(android.graphics.Color.parseColor("#EDF2F7"))
                val params = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 16) }
                layoutParams = params
            }

            val etNomGrupo = EditText(this).apply {
                hint = "Nombre del grupo (ej. Tipo de leche, Toppings)"
                setText(grupoExistente?.nombreGrupo ?: "")
            }
            val etOps = EditText(this).apply {
                hint = "Opciones Nombre:Extra (ej. Entera:0, Almendra:15)"
                val prev = grupoExistente?.opciones
                    ?.joinToString(", ") { "${it.nombreOpcion}:${it.precioExtra}" } ?: ""
                setText(prev)
            }
            val cbMult = CheckBox(this).apply {
                text = "Permitir elegir varias opciones (ej. Toppings)"
                isChecked = grupoExistente?.seleccionMultiple ?: false
            }
            val cbOblig = CheckBox(this).apply {
                text = "Selección obligatoria"
                isChecked = grupoExistente?.obligatorio ?: true
            }
            val btnQuitar = Button(this, null, android.R.attr.borderlessButtonStyle).apply {
                text = "Eliminar este grupo"
                setTextColor(android.graphics.Color.parseColor("#E53E3E"))
            }

            cardGrupo.addView(etNomGrupo)
            cardGrupo.addView(etOps)
            cardGrupo.addView(cbMult)
            cardGrupo.addView(cbOblig)
            cardGrupo.addView(btnQuitar)

            val formRef = GrupoFormView(cardGrupo, etNomGrupo, etOps, cbMult, cbOblig)
            formulariosGrupos.add(formRef)
            contenedorGrupos.addView(cardGrupo)

            btnQuitar.setOnClickListener {
                contenedorGrupos.removeView(cardGrupo)
                formulariosGrupos.remove(formRef)
            }
        }

        // Precargar grupos existentes si estamos editando un producto
        productoEditar?.gruposVariaciones?.forEach { agregarFilaGrupo(it) }

        val btnAgregarGrupo = Button(this).apply {
            text = "+ Agregar Grupo de Variación"
            setOnClickListener { agregarFilaGrupo() }
        }
        layoutPrincipal.addView(btnAgregarGrupo)

        AlertDialog.Builder(this)
            .setTitle(if (productoEditar == null) "Nuevo Producto" else "Modificar Producto")
            .setView(ScrollView(this).apply { addView(layoutPrincipal) })
            .setPositiveButton("Guardar") { _, _ ->
                val nombre = etNombre.text.toString().trim()
                val precio = etPrecio.text.toString().toDoubleOrNull() ?: 0.0
                val catId = todasCategorias[spCategoria.selectedItemPosition].id

                val gruposFinales = formulariosGrupos.mapNotNull { form ->
                    val nomG = form.etNombreGrupo.text.toString().trim()
                    val rawOps = form.etOpciones.text.toString().trim()
                    if (nomG.isEmpty() || rawOps.isEmpty()) return@mapNotNull null

                    val opcionesList = rawOps.split(",").mapNotNull { token ->
                        val partes = token.trim().split(":")
                        val nomOp = partes.getOrNull(0)?.trim() ?: ""
                        val extra = partes.getOrNull(1)?.trim()?.toDoubleOrNull() ?: 0.0
                        if (nomOp.isNotEmpty()) OpcionVariacion(nomOp, extra) else null
                    }
                    if (opcionesList.isEmpty()) null
                    else GrupoVariacion(
                        nombreGrupo = nomG,
                        obligatorio = form.cbObligatorio.isChecked,
                        seleccionMultiple = form.cbMultiple.isChecked,
                        opciones = opcionesList
                    )
                }

                if (nombre.isNotEmpty()) {
                    lifecycleScope.launch {
                        val prodFinal = Producto(
                            id = productoEditar?.id ?: "",
                            tenantId = tenantId,
                            categoriaId = catId,
                            nombre = nombre,
                            precioBase = precio,
                            disponible = cbDisponible.isChecked,
                            gruposVariaciones = gruposFinales
                        )
                        repository.guardarProducto(prodFinal)
                        Toast.makeText(this@CajaActivity, "Producto guardado", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun dialogoEditarProducto() {
        if (todosProductos.isEmpty()) return
        val nombres = todosProductos.map { "${it.nombre} ($${it.precioBase}) ${if (!it.disponible) "[AGOTADO]" else ""}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Selecciona producto a modificar")
            .setItems(nombres) { _, which ->
                dialogoNuevoProducto(todosProductos[which])
            }
            .show()
    }

    // --- ESTADÍSTICAS DEL DÍA ---
    private fun mostrarEstadisticasDelDia() {
        lifecycleScope.launch {
            val ordenesHoy = repository.obtenerOrdenesDelDia(tenantId)
            val stats = PosKernel.calcularEstadisticas(ordenesHoy, todosProductos)

            val sb = StringBuilder()
            sb.appendLine("Fecha: ${PosKernel.obtenerFechaHoy()}")
            sb.appendLine("VENTAS NETAS: $${String.format("%.2f", stats.totalVendido)}")
            sb.appendLine(" • Efectivo: $${String.format("%.2f", stats.totalEfectivo)}")
            sb.appendLine(" • Tarjeta: $${String.format("%.2f", stats.totalTarjeta)}")
            sb.appendLine(" • Transferencia: $${String.format("%.2f", stats.totalTransferencia)}")
            if (configNegocio.habilitarReembolsos) {
                sb.appendLine(" • Reembolsos: -$${String.format("%.2f", stats.totalReembolsado)}")
            }
            sb.appendLine("\n🏆 MÁS VENDIDOS:")
            stats.masVendidos.forEach { sb.appendLine(" • ${it.first}: ${it.second} uds") }

            sb.appendLine("\n📉 MENOS VENDIDOS:")
            stats.menosVendidos.forEach { sb.appendLine(" • ${it.first}: ${it.second} uds") }

            AlertDialog.Builder(this@CajaActivity)
                .setTitle("Corte y Estadísticas del Día")
                .setMessage(sb.toString())
                .setPositiveButton("Cerrar", null)
                .show()
        }
    }

    // --- REEMBOLSOS (CONDICIONAL AL KERNEL) ---
    private fun mostrarDialogoReembolsos() {
        lifecycleScope.launch {
            val ordenesValidas = repository.obtenerOrdenesDelDia(tenantId)
                .filter { it.estado != EstadoOrden.REEMBOLSADO }
                .sortedByDescending { it.folioDia }

            if (ordenesValidas.isEmpty()) {
                Toast.makeText(this@CajaActivity, "No hay órdenes elegibles hoy", Toast.LENGTH_SHORT).show()
                return@launch
            }

            val etiquetas = ordenesValidas.map {
                "Folio #${String.format("%03d", it.folioDia)} - $${String.format("%.2f", it.total)} (${it.metodoPago.name})"
            }.toTypedArray()

            AlertDialog.Builder(this@CajaActivity)
                .setTitle("Reembolsar Orden")
                .setItems(etiquetas) { _, which ->
                    val ordenSeleccionada = ordenesValidas[which]
                    lifecycleScope.launch {
                        repository.actualizarEstadoOrden(ordenSeleccionada.id, EstadoOrden.REEMBOLSADO)
                        Toast.makeText(this@CajaActivity, "Orden #${ordenSeleccionada.folioDia} reembolsada", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }
    }

    // --- CONFIGURACIÓN DEL KERNEL POR NEGOCIO ---
    private fun mostrarAjustesKernel() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 12)
        }
        val etNombreNeg = EditText(this).apply {
            hint = "Nombre del negocio"
            setText(configNegocio.nombreNegocio)
        }
        val etCargoLlevar = EditText(this).apply {
            hint = "Costo para llevar (ej. 10.0)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(configNegocio.cargoParaLlevar.toString())
        }
        val swReembolsos = Switch(this).apply {
            text = "Habilitar módulo de reembolsos"
            isChecked = configNegocio.habilitarReembolsos
        }

        layout.addView(etNombreNeg)
        layout.addView(etCargoLlevar)
        layout.addView(swReembolsos)

        AlertDialog.Builder(this)
            .setTitle("Configuración del Negocio")
            .setView(layout)
            .setPositiveButton("Guardar") { _, _ ->
                val nuevaConfig = configNegocio.copy(
                    nombreNegocio = etNombreNeg.text.toString().trim().ifEmpty { configNegocio.nombreNegocio },
                    cargoParaLlevar = etCargoLlevar.text.toString().toDoubleOrNull() ?: 10.0,
                    habilitarReembolsos = swReembolsos.isChecked
                )
                lifecycleScope.launch {
                    repository.actualizarConfigNegocio(nuevaConfig)
                    configNegocio = nuevaConfig
                    aplicarConfiguracionKernel()
                    Toast.makeText(this@CajaActivity, "Configuración actualizada", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
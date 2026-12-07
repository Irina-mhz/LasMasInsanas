package com.example.foodinsane.ui

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import com.example.foodinsane.MainActivity
import com.example.foodinsane.R
import com.example.foodinsane.databinding.ActivityCajaBinding
import com.example.foodinsane.kernel.PosKernel
import com.example.foodinsane.kernel.TicketGenerator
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
    private var ordenesHoyLista: List<Orden> = emptyList()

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

    override fun onResume() {
        super.onResume()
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
        lifecycleScope.launch {
            repository.escucharOrdenesDelDia(tenantId).collect { ordenes ->
                ordenesHoyLista = ordenes
                val pendientes = ordenes.count { it.estado == EstadoOrden.PENDIENTE }
                binding.btnOrdenesCaja.text = if (pendientes > 0) "Órdenes ($pendientes)" else "Órdenes"
            }
        }
    }

    private fun aplicarConfiguracionKernel() {
        binding.tvTituloCaja.text = configNegocio.nombreNegocio
        binding.rbLlevar.text = "Para llevar (+$${String.format("%.2f", configNegocio.cargoParaLlevar)})"
        binding.btnReembolsos.visibility = if (configNegocio.habilitarReembolsos) View.VISIBLE else View.GONE
        actualizarTotalesUI()
    }

    private fun configurarBotones() {
        binding.rgTipoConsumo.setOnCheckedChangeListener { _, _ -> actualizarTotalesUI() }

        binding.btnVerCarrito.setOnClickListener {
            mostrarEditorCarritoIndividual()
        }

        binding.btnCobrar.setOnClickListener {
            if (carrito.isEmpty()) {
                Toast.makeText(this, "Agrega al menos un producto", Toast.LENGTH_SHORT).show()
            } else {
                mostrarDialogoCobro()
            }
        }

        binding.btnAjustesKernel.setOnClickListener { mostrarAjustesKernel() }

        binding.btnUsuarios.setOnClickListener {
            val intent = Intent(this, EquipoActivity::class.java).apply {
                putExtra("TENANT_ID", tenantId)
                putExtra("USER_UID", intent.getStringExtra("USER_UID") ?: "")
            }
            startActivity(intent)
        }

        binding.btnEstadisticas.setOnClickListener {
            val intent = Intent(this, CorteActivity::class.java).apply {
                putExtra("TENANT_ID", tenantId)
            }
            startActivity(intent)
        }

        binding.btnAdminMenu.setOnClickListener {
            val intent = Intent(this, GestionMenuActivity::class.java).apply {
                putExtra("TENANT_ID", tenantId)
            }
            startActivity(intent)
        }

        binding.btnReembolsos.setOnClickListener {
            val intent = Intent(this, ReembolsosActivity::class.java).apply {
                putExtra("TENANT_ID", tenantId)
            }
            startActivity(intent)
        }

        binding.btnSalirCaja.setOnClickListener {
            repository.cerrarSesion()
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
        }

        binding.btnOrdenesCaja.setOnClickListener {
            mostrarMonitorOrdenesDia()
        }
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

    // --- SELECCIÓN DE PRODUCTO Y VARIACIONES (ESTILO SARTÉN) ---
    private fun manejarSeleccionProducto(producto: Producto) {
        if (producto.gruposVariaciones.isEmpty()) {
            agregarAlCarrito(producto, emptyList(), "")
            return
        }

        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val gruposRadio = mutableMapOf<GrupoVariacion, RadioGroup>()
        val gruposCheck = mutableMapOf<GrupoVariacion, List<Pair<CheckBox, OpcionVariacion>>>()

        for (grupo in producto.gruposVariaciones) {
            val tvGrupo = TextView(this).apply {
                text = grupo.nombreGrupo + if (grupo.obligatorio) " *" else ""
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#F2D096"))
                setPadding(0, 18, 0, 8)
            }
            layout.addView(tvGrupo)

            if (!grupo.seleccionMultiple) {
                val rg = RadioGroup(this).apply {
                    background = ContextCompat.getDrawable(this@CajaActivity, R.drawable.bg_input_crema)
                    setPadding(24, 16, 24, 16)
                }
                grupo.opciones.forEachIndexed { idx, opcion ->
                    val extra = if (opcion.precioExtra > 0) " (+$${String.format("%.2f", opcion.precioExtra)})" else ""
                    val rb = RadioButton(this).apply {
                        text = "${opcion.nombreOpcion}$extra"
                        id = idx + 1000
                        setTextColor(Color.parseColor("#1C1C1A"))
                        if (idx == 0) isChecked = true
                    }
                    rg.addView(rb)
                }
                gruposRadio[grupo] = rg
                layout.addView(rg)
            } else {
                val cajaChecks = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = ContextCompat.getDrawable(this@CajaActivity, R.drawable.bg_input_crema)
                    setPadding(24, 16, 24, 16)
                }
                val listaCb = mutableListOf<Pair<CheckBox, OpcionVariacion>>()
                for (opcion in grupo.opciones) {
                    val extra = if (opcion.precioExtra > 0) " (+$${String.format("%.2f", opcion.precioExtra)})" else ""
                    val cb = CheckBox(this).apply {
                        text = "${opcion.nombreOpcion}$extra"
                        setTextColor(Color.parseColor("#1C1C1A"))
                    }
                    listaCb.add(cb to opcion)
                    cajaChecks.addView(cb)
                }
                gruposCheck[grupo] = listaCb
                layout.addView(cajaChecks)
            }
        }

        val etNota = EditText(this).apply {
            hint = "Nota especial (ej. Sin hielo, bien cocido)"
            background = ContextCompat.getDrawable(this@CajaActivity, R.drawable.bg_input_crema)
            setTextColor(Color.parseColor("#1C1C1A"))
            setHintTextColor(Color.parseColor("#6E6B5F"))
            setPadding(32, 24, 32, 24)
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.topMargin = 22
            layoutParams = params
        }
        layout.addView(etNota)

        InsaneDialog.mostrar(
            context = this,
            titulo = producto.nombre,
            subtitulo = "Precio base: $${String.format("%.2f", producto.precioBase)}",
            contenido = layout,
            textoConfirmar = "Agregar al Carrito"
        ) {
            val seleccionadas = mutableListOf<OpcionVariacion>()

            gruposRadio.forEach { (grupo, rg) ->
                val checkedId = rg.checkedRadioButtonId
                if (checkedId != -1) {
                    val idx = checkedId - 1000
                    if (idx in grupo.opciones.indices) {
                        seleccionadas.add(grupo.opciones[idx])
                    }
                }
            }

            gruposCheck.forEach { (_, lista) ->
                lista.forEach { (cb, opcion) ->
                    if (cb.isChecked) seleccionadas.add(opcion)
                }
            }

            agregarAlCarrito(producto, seleccionadas, etNota.text.toString().trim())
        }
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
        val totalArticulos = carrito.sumOf { it.cantidad }
        binding.tvResumenCarrito.text = "Orden actual ($totalArticulos art.)"
        binding.btnCobrar.text = "COBRAR $${String.format("%.2f", total)}"
    }

    // --- EDITOR INDIVIDUAL DE CARRITO (+1, -1, BORRAR UNO) ---
    private fun mostrarEditorCarritoIndividual() {
        if (carrito.isEmpty()) {
            Toast.makeText(this, "El carrito está vacío", Toast.LENGTH_SHORT).show()
            return
        }

        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        var dialogRef: androidx.appcompat.app.AlertDialog? = null

        fun refrescarListaDialogo() {
            layout.removeAllViews()
            if (carrito.isEmpty()) {
                dialogRef?.dismiss()
                actualizarTotalesUI()
                return
            }

            carrito.forEachIndexed { index, item ->
                val fila = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = ContextCompat.getDrawable(this@CajaActivity, R.drawable.bg_input_crema)
                    setPadding(28, 20, 20, 20)
                    val params = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    params.bottomMargin = 14
                    layoutParams = params
                }

                val varsTexto = if (item.variacionesSeleccionadas.isNotEmpty()) {
                    "\n(${item.variacionesSeleccionadas.joinToString { it.nombreOpcion }})"
                } else ""
                val notaTexto = if (item.notaEspecial.isNotBlank()) "\nNota: ${item.notaEspecial}" else ""

                val tvNombre = TextView(this).apply {
                    text = "${item.cantidad}x ${item.nombreProducto}$varsTexto$notaTexto\n$${String.format("%.2f", item.calcularSubtotal())}"
                    textSize = 13f
                    setTextColor(Color.parseColor("#1C1C1A"))
                    setTypeface(null, Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                fun crearMiniBtn(simbolo: String, colorTexto: Int, accion: () -> Unit): TextView {
                    return TextView(this).apply {
                        text = simbolo
                        textSize = 16f
                        gravity = Gravity.CENTER
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(colorTexto)
                        setPadding(20, 12, 20, 12)
                        setOnClickListener { accion() }
                    }
                }

                val btnMenos = crearMiniBtn("−", Color.parseColor("#593E23")) {
                    if (item.cantidad > 1) {
                        carrito[index] = item.copy(cantidad = item.cantidad - 1)
                    } else {
                        carrito.removeAt(index)
                    }
                    actualizarTotalesUI()
                    refrescarListaDialogo()
                }

                val btnMas = crearMiniBtn("+", Color.parseColor("#2E7D32")) {
                    carrito[index] = item.copy(cantidad = item.cantidad + 1)
                    actualizarTotalesUI()
                    refrescarListaDialogo()
                }

                val btnBorrar = crearMiniBtn("🗑", Color.parseColor("#B91C1C")) {
                    carrito.removeAt(index)
                    actualizarTotalesUI()
                    refrescarListaDialogo()
                }

                fila.addView(tvNombre)
                fila.addView(btnMenos)
                fila.addView(btnMas)
                fila.addView(btnBorrar)
                layout.addView(fila)
            }
        }

        refrescarListaDialogo()
        dialogRef = InsaneDialog.mostrar(
            context = this,
            titulo = "Editar Carrito",
            subtitulo = "Ajusta cantidades o quita un artículo individual",
            contenido = layout,
            textoConfirmar = "Listo",
            textoCancelar = null
        )
    }

    // --- COBRO Y TICKET ---
    private fun mostrarDialogoCobro() {
        val tipo = if (binding.rbLlevar.isChecked) TipoConsumo.LLEVAR else TipoConsumo.LOCAL
        val (cargoEmpaque, total) = PosKernel.calcularTotalOrden(carrito, tipo, configNegocio)
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val rgMetodo = RadioGroup(this).apply {
            background = ContextCompat.getDrawable(this@CajaActivity, R.drawable.bg_input_crema)
            setPadding(28, 20, 28, 20)
        }

        val metodos = listOf(
            MetodoPago.EFECTIVO to "💵 Efectivo",
            MetodoPago.TARJETA to "💳 Tarjeta",
            MetodoPago.TRANSFERENCIA to "📲 Transferencia"
        )

        metodos.forEachIndexed { idx, (_, etiqueta) ->
            val rb = RadioButton(this).apply {
                text = etiqueta
                id = idx + 2000
                textSize = 15f
                setTextColor(Color.parseColor("#1C1C1A"))
                if (idx == 0) isChecked = true
            }
            rgMetodo.addView(rb)
        }

        val cbTicket = CheckBox(this).apply {
            text = "Generar recibo digital al finalizar"
            isChecked = true
            setTextColor(Color.parseColor("#F2F0E2"))
            setPadding(8, 20, 8, 4)
        }

        layout.addView(rgMetodo)
        layout.addView(cbTicket)

        InsaneDialog.mostrar(
            context = this,
            titulo = "Confirmar Cobro",
            subtitulo = "Total a cobrar: $${String.format("%.2f", total)} (${tipo.name})",
            contenido = layout,
            textoConfirmar = "Cobrar y Enviar a Cocina"
        ) {
            val idxSel = rgMetodo.checkedRadioButtonId - 2000
            val metodoSeleccionado = metodos.getOrNull(idxSel)?.first ?: MetodoPago.EFECTIVO
            procesarOrden(tipo, cargoEmpaque, total, metodoSeleccionado, cbTicket.isChecked)
        }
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
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val tvRecibo = TextView(this).apply {
            text = textoTicket
            textSize = 13f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#1C1C1A"))
            background = ContextCompat.getDrawable(this@CajaActivity, R.drawable.bg_input_crema)
            setPadding(28, 24, 28, 24)
        }
        layout.addView(tvRecibo)

        InsaneDialog.mostrar(
            context = this,
            titulo = "Recibo #${String.format("%03d", orden.folioDia)}",
            contenido = layout,
            textoConfirmar = "Compartir PDF",
            textoCancelar = "Cerrar"
        ) {
            compartirArchivoTicket(orden, esPdf = true)
        }
    }

    private fun compartirArchivoTicket(orden: Orden, esPdf: Boolean) {
        try {
            val uri = if (esPdf) {
                TicketGenerator.generarPdfUri(this, orden, configNegocio)
            } else {
                TicketGenerator.generarImagenUri(this, orden, configNegocio)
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

    // --- AJUSTES DEL NEGOCIO ---
    private fun mostrarAjustesKernel() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        val tvLabel = TextView(this).apply {
            text = "Cargo por empaque Para Llevar ($):"
            textSize = 14f
            setTextColor(Color.parseColor("#F2D096"))
            setPadding(0, 0, 0, 10)
        }

        val etCargo = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText(configNegocio.cargoParaLlevar.toString())
            background = ContextCompat.getDrawable(this@CajaActivity, R.drawable.bg_input_crema)
            setTextColor(Color.parseColor("#1C1C1A"))
            setPadding(32, 24, 32, 24)
        }

        val cbReembolsos = CheckBox(this).apply {
            text = "Permitir módulo de reembolsos en Caja"
            isChecked = configNegocio.habilitarReembolsos
            setTextColor(Color.parseColor("#F2F0E2"))
            setPadding(8, 22, 8, 8)
        }

        layout.addView(tvLabel)
        layout.addView(etCargo)
        layout.addView(cbReembolsos)

        InsaneDialog.mostrar(
            context = this,
            titulo = "Ajustes del Negocio",
            contenido = layout,
            textoConfirmar = "Guardar"
        ) {
            val nuevoCargo = etCargo.text.toString().toDoubleOrNull() ?: configNegocio.cargoParaLlevar
            val nuevaConfig = configNegocio.copy(
                cargoParaLlevar = nuevoCargo,
                habilitarReembolsos = cbReembolsos.isChecked
            )
            lifecycleScope.launch {
                repository.actualizarConfigNegocio(nuevaConfig)
                configNegocio = nuevaConfig
                aplicarConfiguracionKernel()
                Toast.makeText(this@CajaActivity, "Configuración guardada", Toast.LENGTH_SHORT).show()
            }
        }
    }
    private fun mostrarMonitorOrdenesDia() {
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val formatoHora = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())

        if (ordenesHoyLista.isEmpty()) {
            val tvVacio = TextView(this).apply {
                text = "Aún no se han registrado órdenes hoy."
                textSize = 14f
                setTextColor(Color.parseColor("#CFCBC0"))
            }
            layout.addView(tvVacio)
        } else {
            for (orden in ordenesHoyLista) {
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = ContextCompat.getDrawable(this@CajaActivity, R.drawable.bg_input_crema)
                    setPadding(28, 22, 28, 22)
                    val params = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    )
                    params.bottomMargin = 16
                    layoutParams = params
                }

                val header = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }

                val horaTexto = formatoHora.format(java.util.Date(orden.timestamp))
                val tvFolio = TextView(this).apply {
                    text = "#${String.format("%03d", orden.folioDia)} • $horaTexto • $${String.format("%.2f", orden.total)}"
                    textSize = 14f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#1C1C1A"))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }

                val (estadoTexto, estadoColor) = when (orden.estado) {
                    EstadoOrden.PENDIENTE -> "PENDIENTE" to Color.parseColor("#B45309")
                    EstadoOrden.LISTO -> "ENTREGADA" to Color.parseColor("#2E7D32")
                    EstadoOrden.REEMBOLSADO -> "REEMBOLSADA" to Color.parseColor("#B91C1C")
                }

                val tvEstado = TextView(this).apply {
                    text = estadoTexto
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(estadoColor)
                }

                header.addView(tvFolio)
                header.addView(tvEstado)

                val detalleItems = orden.items.joinToString("\n") { item ->
                    val vars = if (item.variacionesSeleccionadas.isNotEmpty()) {
                        " (${item.variacionesSeleccionadas.joinToString { it.nombreOpcion }})"
                    } else ""
                    "• ${item.cantidad}x ${item.nombreProducto}$vars"
                }

                val tvItems = TextView(this).apply {
                    text = "${orden.tipoConsumo.name} • ${orden.metodoPago.name}\n$detalleItems"
                    textSize = 13f
                    setTextColor(Color.parseColor("#593E23"))
                    setPadding(0, 10, 0, 6)
                }

                card.addView(header)
                card.addView(tvItems)

                // Al tocar la tarjeta, permite ver/compartir recibo o marcar como entregada desde Caja
                card.setOnClickListener {
                    mostrarVistaPreviaTicket(orden)
                }

                layout.addView(card)
            }
        }

        val pendientesCount = ordenesHoyLista.count { it.estado == EstadoOrden.PENDIENTE }
        val entregadasCount = ordenesHoyLista.count { it.estado == EstadoOrden.LISTO }

        InsaneDialog.mostrar(
            context = this,
            titulo = "Órdenes de Hoy (${ordenesHoyLista.size})",
            subtitulo = " $pendientesCount pendientes  •   $entregadasCount entregadas",
            contenido = layout,
            textoConfirmar = "Cerrar",
            textoCancelar = null
        )
    }
}
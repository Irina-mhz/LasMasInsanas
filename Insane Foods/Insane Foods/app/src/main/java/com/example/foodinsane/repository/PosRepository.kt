package com.example.foodinsane.repository

import com.example.foodinsane.kernel.PosKernel
import com.example.foodinsane.model.*
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class PosRepository {

    private val db = FirebaseFirestore.getInstance()

    // 1. Obtener o crear la configuración inicial del Kernel para un negocio
    suspend fun obtenerConfigNegocio(tenantId: String): TenantConfig {
        val docRef = db.collection("negocios").document(tenantId)
        val snapshot = docRef.get().await()
        return if (snapshot.exists()) {
            snapshot.toObject(TenantConfig::class.java) ?: TenantConfig(tenantId = tenantId)
        } else {
            // Configuración por defecto si es un negocio nuevo
            val configInicial = TenantConfig(
                tenantId = tenantId,
                nombreNegocio = "Mi Negocio",
                habilitarReembolsos = true,
                cargoParaLlevar = 10.0
            )
            docRef.set(configInicial).await()
            configInicial
        }
    }

    suspend fun actualizarConfigNegocio(config: TenantConfig) {
        db.collection("negocios").document(config.tenantId).set(config).await()
    }

    // 2. CRUD de Categorías y Productos (Admin)
    suspend fun guardarCategoria(categoria: Categoria) {
        val docRef = if (categoria.id.isEmpty()) db.collection("categorias").document()
        else db.collection("categorias").document(categoria.id)
        docRef.set(categoria.copy(id = docRef.id)).await()
    }

    fun escucharCategorias(tenantId: String): Flow<List<Categoria>> = callbackFlow {
        val listener = db.collection("categorias")
            .whereEqualTo("tenantId", tenantId)
            .whereEqualTo("activa", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                val lista = snapshot?.toObjects(Categoria::class.java) ?: emptyList()
                trySend(lista)
            }
        awaitClose { listener.remove() }
    }

    suspend fun guardarProducto(producto: Producto) {
        val docRef = if (producto.id.isEmpty()) db.collection("productos").document()
        else db.collection("productos").document(producto.id)
        docRef.set(producto.copy(id = docRef.id)).await()
    }

    fun escucharProductos(tenantId: String): Flow<List<Producto>> = callbackFlow {
        val listener = db.collection("productos")
            .whereEqualTo("tenantId", tenantId)
            .addSnapshotListener { snapshot, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                val lista = snapshot?.toObjects(Producto::class.java) ?: emptyList()
                trySend(lista)
            }
        awaitClose { listener.remove() }
    }

    // 3. Crear Orden desde Caja -> Aparece al instante en Cocina
    suspend fun registrarNuevaOrden(orden: Orden): Orden {
        val fechaHoy = PosKernel.obtenerFechaHoy()
        // Calcular el folio consecutivo del día
        val ordenesHoy = db.collection("ordenes")
            .whereEqualTo("tenantId", orden.tenantId)
            .whereEqualTo("fechaStr", fechaHoy)
            .get()
            .await()

        val siguienteFolio = ordenesHoy.size() + 1
        val docRef = db.collection("ordenes").document()

        val ordenFinal = orden.copy(
            id = docRef.id,
            folioDia = siguienteFolio,
            fechaStr = fechaHoy,
            estado = EstadoOrden.PENDIENTE,
            timestamp = System.currentTimeMillis()
        )
        docRef.set(ordenFinal).await()
        return ordenFinal
    }

    // 4. Escuchar Órdenes en Tiempo Real para la Pantalla del Cocinero (KDS)
    fun escucharOrdenesCocina(tenantId: String): Flow<List<Orden>> = callbackFlow {
        val listener = db.collection("ordenes")
            .whereEqualTo("tenantId", tenantId)
            .whereEqualTo("estado", EstadoOrden.PENDIENTE.name)
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                val lista = snapshot?.toObjects(Orden::class.java) ?: emptyList()
                trySend(lista)
            }
        awaitClose { listener.remove() }
    }

    // 5. Cambiar estado de la orden (Cocina marca LISTO, o Admin aplica REEMBOLSADO)
    suspend fun actualizarEstadoOrden(ordenId: String, nuevoEstado: EstadoOrden) {
        db.collection("ordenes").document(ordenId)
            .update("estado", nuevoEstado.name)
            .await()
    }

    // 6. Obtener todas las órdenes del día para Estadísticas / Corte / Reembolsos
    suspend fun obtenerOrdenesDelDia(tenantId: String, fechaStr: String = PosKernel.obtenerFechaHoy()): List<Orden> {
        val snapshot = db.collection("ordenes")
            .whereEqualTo("tenantId", tenantId)
            .whereEqualTo("fechaStr", fechaStr)
            .get()
            .await()
        return snapshot.toObjects(Orden::class.java)
    }
}
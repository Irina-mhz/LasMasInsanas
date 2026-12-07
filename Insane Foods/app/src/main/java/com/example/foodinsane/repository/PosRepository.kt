package com.example.foodinsane.repository
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.example.foodinsane.model.RolUsuario
import com.example.foodinsane.model.Usuario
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
        val fechaHoy = PosKernel.obtenerFechaHoy()
        val listener = db.collection("ordenes")
            .whereEqualTo("tenantId", tenantId)
            .whereEqualTo("fechaStr", fechaHoy)
            .addSnapshotListener { snapshot, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                val todas = snapshot?.toObjects(Orden::class.java) ?: emptyList()
                val pendientes = todas
                    .filter { it.estado == EstadoOrden.PENDIENTE }
                    .sortedBy { it.timestamp }
                val listas = todas
                    .filter { it.estado == EstadoOrden.LISTO }
                    .sortedByDescending { it.folioDia }
                trySend(pendientes + listas)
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

    private val auth = FirebaseAuth.getInstance()

    // 1. Iniciar sesión: busca el perfil en Firestore y devuelve el Usuario (con su rol y tenantId)
    suspend fun iniciarSesion(correo: String, password: String): Usuario {
        val authResult = auth.signInWithEmailAndPassword(correo, password).await()
        val uid = authResult.user?.uid ?: throw Exception("No se pudo obtener el UID del usuario")

        val doc = db.collection("usuarios").document(uid).get().await()
        return doc.toObject(Usuario::class.java)
            ?: throw Exception("El usuario no tiene un perfil asignado en ningún negocio")
    }

    // 2. Registrar nuevo negocio + cuenta de Administrador/Caja inicial
    suspend fun registrarNuevoNegocioConAdmin(
        nombreNegocio: String,
        nombreAdmin: String,
        correo: String,
        password: String
    ): Usuario {
        val authResult = auth.createUserWithEmailAndPassword(correo, password).await()
        val uid = authResult.user?.uid ?: throw Exception("Error al crear cuenta")

        // Genera un tenantId único automáticamente
        val tenantId = "negocio_${System.currentTimeMillis()}"

        val configInicial = TenantConfig(
            tenantId = tenantId,
            nombreNegocio = nombreNegocio,
            habilitarReembolsos = true,
            cargoParaLlevar = 10.0
        )
        db.collection("negocios").document(tenantId).set(configInicial).await()

        val adminUsuario = Usuario(
            uid = uid,
            tenantId = tenantId,
            nombre = nombreAdmin,
            correo = correo,
            rol = RolUsuario.ADMIN_CAJA
        )
        db.collection("usuarios").document(uid).set(adminUsuario).await()
        return adminUsuario
    }

    // 3. Crear usuario empleado (Cocinero o Caja) SIN cerrar la sesión actual del Admin
    suspend fun crearUsuarioEmpleado(
        context: android.content.Context,
        tenantId: String,
        nombre: String,
        correo: String,
        password: String,
        rol: RolUsuario
    ) {
        val appName = "SecondaryApp_${System.currentTimeMillis()}"
        val options = FirebaseApp.getInstance().options
        val secondaryApp = FirebaseApp.initializeApp(context, options, appName)
        val secondaryAuth = FirebaseAuth.getInstance(secondaryApp)

        try {
            val result = secondaryAuth.createUserWithEmailAndPassword(correo, password).await()
            val nuevoUid = result.user?.uid ?: throw Exception("No se pudo crear el usuario")

            val nuevoUsuario = Usuario(
                uid = nuevoUid,
                tenantId = tenantId,
                nombre = nombre,
                correo = correo,
                rol = rol
            )
            db.collection("usuarios").document(nuevoUid).set(nuevoUsuario).await()
        } finally {
            secondaryAuth.signOut()
            secondaryApp.delete()
        }
    }

    // 4. Obtener lista de usuarios del negocio actual
    suspend fun obtenerUsuariosNegocio(tenantId: String): List<Usuario> {
        val snapshot = db.collection("usuarios")
            .whereEqualTo("tenantId", tenantId)
            .get()
            .await()
        return snapshot.toObjects(Usuario::class.java)
    }

    // 5. Eliminar usuario del negocio (le revoca el acceso al sistema)
    suspend fun eliminarUsuarioNegocio(uid: String) {
        db.collection("usuarios").document(uid).delete().await()
    }

    suspend fun eliminarProducto(productoId: String) {
        db.collection("productos").document(productoId).delete().await()
    }

    suspend fun eliminarCategoria(categoriaId: String) {
        db.collection("categorias").document(categoriaId).delete().await()
    }

    fun cerrarSesion() {
        auth.signOut()
    }

    fun agregarProducto(nuevoProducto: Producto) {}

    fun escucharOrdenesDelDia(tenantId: String, fechaStr: String = PosKernel.obtenerFechaHoy()): Flow<List<Orden>> = callbackFlow {
        val listener = db.collection("ordenes")
            .whereEqualTo("tenantId", tenantId)
            .whereEqualTo("fechaStr", fechaStr)
            .addSnapshotListener { snapshot, error ->
                if (error != null) { close(error); return@addSnapshotListener }
                val lista = snapshot?.toObjects(Orden::class.java)
                    ?.sortedByDescending { it.folioDia }
                    ?: emptyList()
                trySend(lista)
            }
        awaitClose { listener.remove() }
    }
}
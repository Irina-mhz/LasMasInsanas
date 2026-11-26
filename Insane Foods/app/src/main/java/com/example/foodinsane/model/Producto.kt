package com.example.foodinsane.model
data class Categoria(
    val id: String = "",
    val tenantId: String = "",
    val nombre: String = "",
    val activa: Boolean = true
)

data class Producto(
    val id: String = "",
    val tenantId: String = "",
    val categoriaId: String = "",
    val nombre: String = "",
    val precioBase: Double = 0.0,
    val disponible: Boolean = true,
    val gruposVariaciones: List<GrupoVariacion> = emptyList()
)

data class GrupoVariacion(
    val nombreGrupo: String = "", // Ej: "Tipo de leche"
    val obligatorio: Boolean = true,
    val seleccionMultiple: Boolean = false,
    val opciones: List<OpcionVariacion> = emptyList()
)

data class OpcionVariacion(
    val nombreOpcion: String = "", // Ej: "Leche de Almendra"
    val precioExtra: Double = 0.0  // Ej: 15.0 (o 0.0 si no cuesta extra)
)
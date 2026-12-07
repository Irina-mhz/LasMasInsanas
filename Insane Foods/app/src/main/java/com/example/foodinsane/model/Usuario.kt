package com.example.foodinsane.model

enum class RolUsuario {
    ADMIN_CAJA,
    COCINERO
}

data class Usuario(
    val uid: String = "",
    val tenantId: String = "",
    val nombre: String = "",
    val correo: String = "",
    val rol: RolUsuario = RolUsuario.ADMIN_CAJA
)
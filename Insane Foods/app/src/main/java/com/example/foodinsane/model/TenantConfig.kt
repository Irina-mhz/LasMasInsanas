package com.example.foodinsane.model
data class TenantConfig(
    val tenantId: String = "",
    val nombreNegocio: String = "",
    val habilitarReembolsos: Boolean = true,
    val cargoParaLlevar: Double = 10.0,
    val etiquetaParaLlevar: String = "Empaque / Unicel",
    val pinAdmin: String = "1234",
    val pinCocina: String = "0000"
)
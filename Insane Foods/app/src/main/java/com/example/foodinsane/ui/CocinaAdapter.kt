package com.example.foodinsane.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.foodinsane.databinding.ItemOrdenCocinaBinding
import com.example.foodinsane.model.EstadoOrden
import com.example.foodinsane.model.Orden
import com.example.foodinsane.model.TipoConsumo

class CocinaAdapter(
    private val onMarcarListo: (Orden) -> Unit
) : RecyclerView.Adapter<CocinaAdapter.OrdenViewHolder>() {

    private var listaOrdenes: List<Orden> = emptyList()

    fun actualizarLista(nuevasOrdenes: List<Orden>) {
        listaOrdenes = nuevasOrdenes
        notifyDataSetChanged()
    }

    inner class OrdenViewHolder(val binding: ItemOrdenCocinaBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OrdenViewHolder {
        val binding = ItemOrdenCocinaBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return OrdenViewHolder(binding)
    }

    override fun onBindViewHolder(holder: OrdenViewHolder, position: Int) {
        val orden = listaOrdenes[position]
        with(holder.binding) {
            tvFolioOrden.text = "Orden #${String.format("%03d", orden.folioDia)}"

            if (orden.tipoConsumo == TipoConsumo.LLEVAR) {
                tvTipoConsumo.text = "PARA LLEVAR"
                tvTipoConsumo.setBackgroundColor(Color.parseColor("#DD6B20")) // Naranja
            } else {
                tvTipoConsumo.text = "COMER AQUÍ"
                tvTipoConsumo.setBackgroundColor(Color.parseColor("#2B6CB0")) // Azul
            }

            // Construir el detalle claro para el cocinero
            val detalle = StringBuilder()
            orden.items.forEach { item ->
                detalle.appendLine("• ${item.cantidad}x ${item.nombreProducto}")
                item.variacionesSeleccionadas.forEach { v ->
                    detalle.appendLine("     ↳ ${v.nombreOpcion}")
                }
                if (item.notaEspecial.isNotBlank()) {
                    detalle.appendLine("     ⚠ NOTA: ${item.notaEspecial}")
                }
            }
            tvDetalleProductos.text = detalle.toString().trimEnd()

            val esListo = orden.estado == EstadoOrden.LISTO
            if (esListo) {
                root.alpha = 0.72f
                btnMarcarListo.text = "LISTA"
                btnMarcarListo.setBackgroundColor(Color.parseColor("#2E7D32"))
                btnMarcarListo.setTextColor(Color.parseColor("#F2F0E2"))
            } else {
                root.alpha = 1.0f
                btnMarcarListo.text = "MARCAR COMO LISTO"
                btnMarcarListo.setBackgroundColor(Color.parseColor("#F2F0E2"))
                btnMarcarListo.setTextColor(Color.parseColor("#1C1C1A"))
            }

            btnMarcarListo.setOnClickListener {
                onMarcarListo(orden)
            }
        }
    }

    override fun getItemCount(): Int = listaOrdenes.size
}
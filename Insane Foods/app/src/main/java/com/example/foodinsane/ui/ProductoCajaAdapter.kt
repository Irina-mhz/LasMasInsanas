package com.example.foodinsane.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.foodinsane.databinding.ItemProductoCajaBinding
import com.example.foodinsane.model.Producto

class ProductoCajaAdapter(
    private val onProductoClick: (Producto) -> Unit
) : RecyclerView.Adapter<ProductoCajaAdapter.ProductoViewHolder>() {

    private var listaProductos: List<Producto> = emptyList()

    fun actualizarLista(nuevos: List<Producto>) {
        listaProductos = nuevos
        notifyDataSetChanged()
    }

    inner class ProductoViewHolder(val binding: ItemProductoCajaBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ProductoViewHolder {
        val binding = ItemProductoCajaBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return ProductoViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ProductoViewHolder, position: Int) {
        val prod = listaProductos[position]
        with(holder.binding) {
            tvNombreProd.text = prod.nombre
            tvPrecioProd.text = "$${String.format("%.2f", prod.precioBase)}"
            tvVariacionesBadge.visibility =
                if (prod.gruposVariaciones.isNotEmpty()) View.VISIBLE else View.GONE

            root.setOnClickListener { onProductoClick(prod) }
        }
    }

    override fun getItemCount(): Int = listaProductos.size
}
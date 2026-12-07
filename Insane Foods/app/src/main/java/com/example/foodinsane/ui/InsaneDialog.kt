package com.example.foodinsane.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import com.example.foodinsane.R

object InsaneDialog {

    fun mostrar(
        context: Context,
        titulo: String,
        subtitulo: String? = null,
        contenido: View? = null,
        textoConfirmar: String? = "Aceptar",
        colorConfirmar: Int = Color.parseColor("#1C1C1A"),
        textoCancelar: String? = "Cancelar",
        cerrarAlConfirmar: Boolean = true,
        onConfirmar: ((AlertDialog) -> Unit)? = null
    ): AlertDialog {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.bg_sarten_card)
            setPadding(52, 44, 52, 44)
        }

        val tvTitulo = TextView(context).apply {
            text = titulo
            textSize = 20f
            typeface = Typeface.SERIF
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#F2F0E2"))
        }
        root.addView(tvTitulo)

        if (!subtitulo.isNullOrBlank()) {
            val tvSub = TextView(context).apply {
                text = subtitulo
                textSize = 14f
                setTextColor(Color.parseColor("#CFCBC0"))
                setPadding(0, 12, 0, 16)
            }
            root.addView(tvSub)
        }

        if (contenido != null) {
            val scroll = ScrollView(context).apply {
                val params = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                params.topMargin = 16
                params.bottomMargin = 20
                layoutParams = params
                addView(contenido)
            }
            root.addView(scroll)
        }

        val dialog = AlertDialog.Builder(context)
            .setView(root)
            .create()

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        if (textoConfirmar != null || textoCancelar != null) {
            val filaBotones = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                setPadding(0, 16, 0, 0)
            }

            if (textoCancelar != null) {
                val btnCancelar = TextView(context).apply {
                    text = textoCancelar
                    textSize = 15f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#CFCBC0"))
                    setPadding(24, 20, 32, 20)
                    setOnClickListener { dialog.dismiss() }
                }
                filaBotones.addView(btnCancelar)
            }

            if (textoConfirmar != null) {
                val btnOk = AppCompatButton(context).apply {
                    text = textoConfirmar
                    isAllCaps = false
                    textSize = 15f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(colorConfirmar)
                    background = ContextCompat.getDrawable(context, R.drawable.bg_input_crema)
                    setPadding(40, 16, 40, 16)
                    setOnClickListener {
                        onConfirmar?.invoke(dialog)
                        if (cerrarAlConfirmar) dialog.dismiss()
                    }
                }
                filaBotones.addView(btnOk)
            }

            root.addView(filaBotones)
        }

        dialog.show()
        return dialog
    }
}
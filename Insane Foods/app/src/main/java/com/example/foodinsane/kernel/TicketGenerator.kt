package com.example.foodinsane.kernel

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.foodinsane.model.Orden
import com.example.foodinsane.model.TenantConfig
import java.io.File
import java.io.FileOutputStream

object TicketGenerator {

    private fun crearBitmapTicket(orden: Orden, config: TenantConfig): Bitmap {
        val textoTicket = PosKernel.generarTextoTicket(orden, config)
        val lineas = textoTicket.lines()

        val anchoPx = 600
        val padding = 36f
        val altoLinea = 34f
        val altoPx = (lineas.size * altoLinea + padding * 2).toInt().coerceAtLeast(300)

        val bitmap = Bitmap.createBitmap(anchoPx, altoPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val paintTexto = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 24f
            typeface = Typeface.MONOSPACE
        }

        val paintNegrita = Paint(paintTexto).apply {
            isFakeBoldText = true
            textSize = 26f
        }

        var y = padding + 24f
        lineas.forEachIndexed { index, linea ->
            val esTituloOTotal = index == 1 || linea.startsWith("TOTAL:") || linea.startsWith("Folio:")
            canvas.drawText(linea, padding, y, if (esTituloOTotal) paintNegrita else paintTexto)
            y += altoLinea
        }

        return bitmap
    }

    fun generarImagenUri(context: Context, orden: Orden, config: TenantConfig): Uri {
        val bitmap = crearBitmapTicket(orden, config)
        val carpeta = File(context.cacheDir, "tickets").apply { mkdirs() }
        val archivo = File(carpeta, "ticket_${orden.folioDia}.png")

        FileOutputStream(archivo).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", archivo)
    }

    fun generarPdfUri(context: Context, orden: Orden, config: TenantConfig): Uri {
        val bitmap = crearBitmapTicket(orden, config)
        val pdfDocument = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, 1).create()
        val page = pdfDocument.startPage(pageInfo)

        page.canvas.drawBitmap(bitmap, 0f, 0f, null)
        pdfDocument.finishPage(page)

        val carpeta = File(context.cacheDir, "tickets").apply { mkdirs() }
        val archivo = File(carpeta, "ticket_${orden.folioDia}.pdf")

        FileOutputStream(archivo).use { out ->
            pdfDocument.writeTo(out)
        }
        pdfDocument.close()
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", archivo)
    }
}
package br.caderno.dados

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/**
 * Traz imagens e PDFs de fora (seletor, câmera, colar, compartilhar) para os anexos de um
 * caderno. Tudo aqui lê arquivos: chamar fora da thread principal.
 */
class Importador(private val resolver: ContentResolver) {
    /** Imagem já nos anexos: nome do anexo e tamanho em pixels (já na orientação certa). */
    data class ImagemImportada(val anexo: String, val larguraPx: Int, val alturaPx: Int)

    /** PDF já nos anexos: nome do anexo, título (nome do arquivo, sem ".pdf") e tamanho de cada página em pontos. */
    data class PdfImportado(val anexo: String, val titulo: String?, val paginasPt: List<Pair<Float, Float>>)

    /**
     * JPEG, PNG e WebP sem rotação no EXIF entram como vieram (o mesmo arquivo em dois aparelhos
     * dá o mesmo anexo). O resto (HEIC, GIF, foto girada pelo EXIF...) é decodificado já na
     * orientação certa e regravado em JPEG, ou PNG se tiver transparência.
     */
    fun importarImagem(uri: Uri, anexos: Anexos): ImagemImportada {
        val tipo = resolver.getType(uri)?.lowercase()
        val ext = when (tipo) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> null
        }
        val nome = if (ext != null && !girada(uri, ext)) {
            abrir(uri).use { anexos.importar(it, ext) }
        } else {
            regravar(uri, anexos)
        }
        val arq = anexos.arquivo(nome) ?: throw IOException("anexo inválido")
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(arq.path, o)
        if (o.outWidth <= 0 || o.outHeight <= 0) {
            arq.delete()
            throw IOException("não é uma imagem que eu consiga ler")
        }
        return ImagemImportada(nome, o.outWidth, o.outHeight)
    }

    fun importarPdf(uri: Uri, anexos: Anexos): PdfImportado {
        val nome = abrir(uri).use { anexos.importar(it, "pdf") }
        val arq = anexos.arquivo(nome) ?: throw IOException("anexo inválido")
        val paginas = try {
            ParcelFileDescriptor.open(arq, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { r ->
                    (0 until r.pageCount).map { i -> r.openPage(i).use { p -> p.width.toFloat() to p.height.toFloat() } }
                }
            }
        } catch (t: Throwable) {
            arq.delete()
            throw IOException("não consegui ler o PDF (protegido por senha ou corrompido?)", t)
        }
        if (paginas.isEmpty()) {
            arq.delete()
            throw IOException("o PDF não tem páginas")
        }
        return PdfImportado(nome, titulo(uri), paginas)
    }

    /** Nome do arquivo para mostrar (sem a extensão), se o app de origem informar. */
    fun titulo(uri: Uri): String? {
        val n = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment
        return n?.substringBeforeLast('.')?.trim()?.takeIf { it.isNotEmpty() }
    }

    private fun abrir(uri: Uri) = resolver.openInputStream(uri) ?: throw IOException("não consegui abrir $uri")

    private fun girada(uri: Uri, ext: String): Boolean {
        if (ext != "jpg" && ext != "webp") return false
        val o = runCatching {
            abrir(uri).use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        return o != ExifInterface.ORIENTATION_NORMAL && o != ExifInterface.ORIENTATION_UNDEFINED
    }

    private fun regravar(uri: Uri, anexos: Anexos): String {
        val fonte = ImageDecoder.createSource(resolver, uri)
        val bmp = ImageDecoder.decodeBitmap(fonte) { dec, info, _ ->
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val l = info.size.width; val a = info.size.height
            val maior = maxOf(l, a)
            if (maior > LADO_MAX) {
                val f = LADO_MAX.toFloat() / maior
                dec.setTargetSize((l * f).toInt().coerceAtLeast(1), (a * f).toInt().coerceAtLeast(1))
            }
        }
        val png = bmp.hasAlpha()
        val saida = ByteArrayOutputStream()
        bmp.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, saida)
        bmp.recycle()
        return anexos.importar(ByteArrayInputStream(saida.toByteArray()), if (png) "png" else "jpg")
    }

    companion object {
        /** Imagens regravadas ficam com no máximo isto no lado maior. */
        const val LADO_MAX = 8192

        /** Pasta (no cache) onde a câmera grava a foto antes de importar. */
        fun pastaCamera(cache: File) = File(cache, "camera").apply { mkdirs() }
    }
}

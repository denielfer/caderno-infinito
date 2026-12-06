package br.caderno.dados

import br.caderno.modelo.ExtratorPrevia
import br.caderno.modelo.PreviaWeb
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

/**
 * Busca a prévia de um endereço da web: baixa a página, lê título, descrição e imagem
 * ([ExtratorPrevia]) e guarda a imagem e o ícone do site nos [Anexos] do caderno, para o cartão
 * aparecer igual sem internet e ir junto na cópia no PC. Faz rede e disco: chamar fora da
 * thread principal.
 */
class BuscadorPrevia(
    private val tempoConexaoMs: Int = 5_000,
    private val tempoLeituraMs: Int = 6_000,
    /** Onde buscar o que é do YouTube (trocado nos testes). */
    private val youtube: EnderecosYoutube = EnderecosYoutube(),
    /** O oEmbed dos sites conhecidos (trocado nos testes). */
    private val provedor: (String) -> ExtratorPrevia.Provedor? = ExtratorPrevia::provedorOembed,
) {
    data class EnderecosYoutube(
        val oembed: String = "https://www.youtube.com/oembed",
        val icone: String = "https://www.youtube.com/favicon.ico",
        val miniatura: (String) -> String = ExtratorPrevia::miniaturaYoutube,
    )

    private class Resposta(val urlFinal: String, val tipo: String?, val corpo: ByteArray)

    /** A prévia de [url], ou null se a página não abriu ou não tem nada para mostrar. */
    fun buscar(url: String, anexos: Anexos): PreviaWeb? {
        val idVideo = ExtratorPrevia.idYoutube(url)
        if (idVideo != null) buscarYoutube(url, idVideo, anexos)?.let { return it }
        provedor(url)?.let { p -> buscarOembed(p.endpoint + URLEncoder.encode(url, "UTF-8"), url, p.site, anexos)?.let { return it } }

        val r = runCatching { baixar(url, MAX_PAGINA, aceitar = "text/html,application/xhtml+xml;q=0.9,image/*;q=0.8,*/*;q=0.5") }
            .getOrNull() ?: return null
        val tipo = r.tipo?.substringBefore(';')?.trim()?.lowercase().orEmpty()

        // O link é a própria imagem: ela é a prévia.
        if (tipo.startsWith("image/")) {
            // A página é lida cortada; uma imagem desse tamanho é baixada de novo, inteira.
            val anexo = (if (r.corpo.size < MAX_PAGINA) guardarImagem(r.corpo, anexos) else baixarImagem(r.urlFinal, MAX_IMAGEM, anexos))
                ?: return null
            val nome = runCatching { URI(r.urlFinal).path.substringAfterLast('/') }.getOrNull().orEmpty()
            return PreviaWeb(titulo = ExtratorPrevia.limpar(nome), imagem = anexo)
        }
        if (tipo.isNotEmpty() && "html" !in tipo) return null

        val html = String(r.corpo, ExtratorPrevia.charsetDe(r.tipo, r.corpo))
        val d = ExtratorPrevia.extrair(html, r.urlFinal)
        // Sem og:image, o oEmbed que a página anuncia costuma ter a miniatura (e às vezes o título).
        val oe = if (d.imagem == null && d.oembed != null) lerOembed(d.oembed) else null
        val imagemUrl = d.imagem ?: oe?.miniatura ?: idVideo?.let(youtube.miniatura)
        val imagem = imagemUrl?.let { baixarImagem(it, MAX_IMAGEM, anexos) }
        val icone = d.icone?.let { baixarImagem(it, MAX_ICONE, anexos) }
        val titulo = d.titulo.ifEmpty { oe?.titulo.orEmpty() }
        val descricao = d.descricao.ifEmpty { oe?.descricao.orEmpty() }
        val site = d.site.ifEmpty { oe?.site.orEmpty() }
        if (titulo.isEmpty() && descricao.isEmpty() && imagem == null && icone == null) return null
        return PreviaWeb(titulo, descricao, site, imagem, icone)
    }

    /** O que interessa de uma resposta oEmbed. */
    private class Oembed(val titulo: String, val descricao: String, val site: String, val miniatura: String?)

    private fun lerOembed(pedido: String): Oembed? {
        val json = runCatching { JSONObject(String(baixar(pedido, MAX_PAGINA, "application/json").corpo, Charsets.UTF_8)) }
            .getOrNull() ?: return null
        val autor = ExtratorPrevia.limpar(json.optString("author_name"))
        val titulo = ExtratorPrevia.limpar(json.optString("title"))
        val texto = json.optString("html").takeIf { it.isNotBlank() }?.let(ExtratorPrevia::textoDoHtml).orEmpty()
        // Num vídeo ou música: título e autor. Num post (X), sem título: o autor e o texto do post.
        return Oembed(
            titulo = titulo.ifEmpty { autor }.take(300),
            descricao = (if (titulo.isEmpty()) texto else autor).take(500),
            site = ExtratorPrevia.limpar(json.optString("provider_name")).take(100),
            miniatura = json.optString("thumbnail_url").takeIf { it.startsWith("http://") || it.startsWith("https://") },
        )
    }

    /** Um site conhecido que responde oEmbed (Vimeo, Spotify, TikTok, SoundCloud, X...). */
    private fun buscarOembed(pedido: String, url: String, site: String, anexos: Anexos): PreviaWeb? {
        val oe = lerOembed(pedido) ?: return null
        if (oe.titulo.isEmpty() && oe.miniatura == null) return null
        val imagem = oe.miniatura?.let { baixarImagem(it, MAX_IMAGEM, anexos) }
        val icone = ExtratorPrevia.absoluto(url, "/favicon.ico")?.let { baixarImagem(it, MAX_ICONE, anexos) }
        return PreviaWeb(oe.titulo, if (oe.descricao == oe.titulo) "" else oe.descricao, oe.site.ifEmpty { site }, imagem, icone)
    }

    /** Vídeo do YouTube: o título vem do oEmbed (a página pede consentimento em muitos lugares). */
    private fun buscarYoutube(url: String, id: String, anexos: Anexos): PreviaWeb? {
        val pedido = "${youtube.oembed}?format=json&url=" + URLEncoder.encode(url, "UTF-8")
        val json = runCatching { JSONObject(String(baixar(pedido, MAX_PAGINA, "application/json").corpo, Charsets.UTF_8)) }
            .getOrNull() ?: return null
        val titulo = ExtratorPrevia.limpar(json.optString("title"))
        if (titulo.isEmpty()) return null
        val imagem = baixarImagem(youtube.miniatura(id), MAX_IMAGEM, anexos)
            ?: json.optString("thumbnail_url").takeIf { it.startsWith("http") }?.let { baixarImagem(it, MAX_IMAGEM, anexos) }
        val icone = baixarImagem(youtube.icone, MAX_ICONE, anexos)
        return PreviaWeb(
            titulo = titulo,
            descricao = ExtratorPrevia.limpar(json.optString("author_name")),
            site = "YouTube",
            imagem = imagem,
            icone = icone,
        )
    }

    private fun baixarImagem(url: String, limite: Int, anexos: Anexos): String? {
        val r = runCatching { baixar(url, limite, "image/*") }.getOrNull() ?: return null
        return guardarImagem(r.corpo, anexos)
    }

    /** Grava [bytes] nos anexos se for uma imagem que o Android lê; devolve o nome do anexo. */
    private fun guardarImagem(bytes: ByteArray, anexos: Anexos): String? {
        val ext = extensaoImagem(bytes) ?: return null
        return runCatching { anexos.importar(ByteArrayInputStream(bytes), ext) }.getOrNull()
    }

    /**
     * GET de [url], seguindo até [MAX_REDIRECIONAMENTOS] redirecionamentos (inclusive de http
     * para https, que o HttpURLConnection não segue sozinho). Lê no máximo [limite] bytes: uma
     * página maior é cortada (o `<head>` vem no começo), uma imagem maior é descartada.
     */
    private fun baixar(url: String, limite: Int, aceitar: String): Resposta {
        var atual = url
        repeat(MAX_REDIRECIONAMENTOS + 1) {
            val esquema = atual.substringBefore("://").lowercase()
            if (esquema != "http" && esquema != "https") throw IOException("esquema não suportado")
            val c = URL(atual).openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = tempoConexaoMs
                c.readTimeout = tempoLeituraMs
                c.setRequestProperty("User-Agent", AGENTE)
                c.setRequestProperty("Accept", aceitar)
                c.setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.8")
                val codigo = c.responseCode
                if (codigo in 300..399) {
                    val destino = c.getHeaderField("Location") ?: throw IOException("redirecionamento sem destino")
                    atual = ExtratorPrevia.absoluto(atual, destino) ?: throw IOException("redirecionamento inválido")
                    return@repeat
                }
                if (codigo !in 200..299) throw IOException("HTTP $codigo")
                val pagina = aceitar.startsWith("text/html")
                val corpo = c.inputStream.use { ler(it, limite, cortar = pagina) }
                return Resposta(atual, c.contentType, corpo)
            } finally {
                c.disconnect()
            }
        }
        throw IOException("redirecionamentos demais")
    }

    private fun ler(entrada: InputStream, limite: Int, cortar: Boolean): ByteArray {
        val saida = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = entrada.read(buf)
            if (n < 0) break
            if (saida.size() + n > limite) {
                if (!cortar) throw IOException("grande demais")
                saida.write(buf, 0, limite - saida.size())
                break
            }
            saida.write(buf, 0, n)
        }
        return saida.toByteArray()
    }

    companion object {
        private const val MAX_REDIRECIONAMENTOS = 5
        private const val MAX_PAGINA = 768 * 1024
        private const val MAX_IMAGEM = 8 * 1024 * 1024
        private const val MAX_ICONE = 512 * 1024
        private const val AGENTE = "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 (KHTML, like Gecko) MeuCaderno/1.0 (previa de link)"

        /** A extensão pelo começo do arquivo (não pelo Content-Type, que muitos servidores erram); null se não for imagem. */
        fun extensaoImagem(b: ByteArray): String? {
            fun em(i: Int, vararg v: Int) = b.size >= i + v.size && v.indices.all { (b[i + it].toInt() and 0xFF) == v[it] }
            fun texto(i: Int, s: String) = em(i, *s.map { it.code }.toIntArray())
            return when {
                em(0, 0xFF, 0xD8, 0xFF) -> "jpg"
                em(0, 0x89, 0x50, 0x4E, 0x47) -> "png"
                texto(0, "GIF8") -> "gif"
                texto(0, "RIFF") && texto(8, "WEBP") -> "webp"
                em(0, 0x00, 0x00, 0x01, 0x00) -> "ico"
                texto(0, "BM") && b.size > 26 -> "bmp"
                texto(4, "ftypavif") || texto(4, "ftypavis") -> "avif"
                else -> null
            }
        }
    }
}

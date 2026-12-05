package br.caderno.sinc

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.io.OutputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * Falha falando com o PC, com mensagem pronta para mostrar. [semAcesso]: o Hub não reconhece
 * mais a chave (tablet esquecido lá); [foraDeAlcance]: o PC não respondeu (fora de casa, PC
 * desligado, sincronização desligada no Hub).
 */
class ErroSinc(
    mensagem: String,
    val semAcesso: Boolean = false,
    val foraDeAlcance: Boolean = false,
    causa: Throwable? = null,
) : Exception(mensagem, causa)

/** O PUT com `desde` não bate com o que o PC tem; [atual] é o que ele tem agora. */
class ConflitoAcervo(val atual: PlanoSinc.Remoto) : Exception("o arquivo no PC mudou")

/**
 * A cópia de segurança no Hub (`/sinc/v1/acervo/<colecao>/...`), já com endereço, chave e
 * coleção. Bloqueante: chame fora da thread principal. Lança [ErroSinc]; [enviar] também
 * [ConflitoAcervo].
 */
interface ClienteAcervo {
    /** Todos os arquivos da coleção no PC. */
    fun listar(): Map<String, PlanoSinc.Remoto>

    /** Escreve em [destino] os bytes de [desde] até o fim; devolve o arquivo inteiro como está no PC. */
    fun baixar(caminho: String, desde: Long, destino: OutputStream): PlanoSinc.Remoto

    /**
     * Grava [tamanho] bytes de [dados] a partir de [desde] (0 = troca o arquivo). [anterior]: o
     * SHA-256 que os [desde] bytes do PC precisam ter. Devolve como o arquivo ficou.
     */
    fun enviar(caminho: String, desde: Long, anterior: String?, dados: ByteArray, tamanho: Int): PlanoSinc.Remoto

    fun apagar(caminho: String)
}

class ClienteAcervoHttp(
    private val endereco: String,
    private val token: String,
    private val colecao: String,
    private val tempoConexaoMs: Int = 3_000,
    private val tempoLeituraMs: Int = 30_000,
) : ClienteAcervo {

    override fun listar(): Map<String, PlanoSinc.Remoto> {
        val texto = pedir("GET", "", null, 0) { c -> c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } }
        return try {
            val lista = JSONObject(texto).optJSONArray("arquivos") ?: return emptyMap()
            (0 until lista.length()).associate { i ->
                val o = lista.getJSONObject(i)
                o.getString("caminho") to PlanoSinc.Remoto(o.getLong("tamanho"), o.getString("sha256"))
            }
        } catch (e: JSONException) {
            throw ErroSinc(RESPOSTA_ESTRANHA, causa = e)
        }
    }

    override fun baixar(caminho: String, desde: Long, destino: OutputStream): PlanoSinc.Remoto =
        pedir("GET", caminho, null, 0, consulta = "desde=$desde") { c ->
            val tamanho = c.getHeaderField("X-Tamanho")?.toLongOrNull()
            val sha = c.getHeaderField("X-Sha256")
            if (tamanho == null || sha.isNullOrBlank()) throw ErroSinc(RESPOSTA_ESTRANHA)
            val esperado = tamanho - desde
            val copiados = c.inputStream.use { it.copyTo(destino) }
            if (copiados != esperado) throw ErroSinc("A conexão com o PC caiu.", foraDeAlcance = true)
            PlanoSinc.Remoto(tamanho, sha)
        }

    override fun enviar(caminho: String, desde: Long, anterior: String?, dados: ByteArray, tamanho: Int): PlanoSinc.Remoto {
        val texto = pedir(
            "PUT", caminho, dados, tamanho,
            consulta = "desde=$desde",
            cabecalhos = if (anterior != null) mapOf("X-Sha256-Anterior" to anterior) else emptyMap(),
            conflito = { corpo -> ConflitoAcervo(lerRemoto(corpo)) },
        ) { c -> c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) } }
        return lerRemoto(texto)
    }

    override fun apagar(caminho: String) {
        pedir("DELETE", caminho, null, 0) { c -> c.inputStream.use { it.readBytes() } }
    }

    private fun lerRemoto(texto: String): PlanoSinc.Remoto = try {
        val o = JSONObject(texto)
        PlanoSinc.Remoto(o.getLong("tamanho"), o.getString("sha256"))
    } catch (e: JSONException) {
        throw ErroSinc(RESPOSTA_ESTRANHA, causa = e)
    }

    private fun <T> pedir(
        metodo: String,
        caminho: String,
        corpo: ByteArray?,
        tamanho: Int,
        consulta: String? = null,
        cabecalhos: Map<String, String> = emptyMap(),
        conflito: ((String) -> Exception)? = null,
        ler: (HttpURLConnection) -> T,
    ): T {
        val rota = "acervo/$colecao/$caminho" + (consulta?.let { "?$it" } ?: "")
        val c = try {
            (URL(EnderecoHub.url(endereco, rota)).openConnection() as HttpURLConnection).apply {
                connectTimeout = tempoConexaoMs
                readTimeout = tempoLeituraMs
                useCaches = false
                instanceFollowRedirects = false
                requestMethod = metodo
                setRequestProperty("Authorization", "Bearer $token")
                for ((k, v) in cabecalhos) setRequestProperty(k, v)
                if (corpo != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/octet-stream")
                    setFixedLengthStreamingMode(tamanho)
                }
            }
        } catch (e: IOException) {
            throw erroDeRede(endereco, e)
        }
        try {
            val codigo = try {
                if (corpo != null) c.outputStream.use { it.write(corpo, 0, tamanho) }
                c.responseCode
            } catch (e: IOException) {
                throw erroDeRede(endereco, e)
            }
            if (codigo != HttpURLConnection.HTTP_OK) {
                val texto = try {
                    c.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) }
                } catch (e: IOException) {
                    null
                }
                if (codigo == HttpURLConnection.HTTP_CONFLICT && conflito != null && texto != null) throw conflito(texto)
                throw erroDoHub(codigo, texto)
            }
            return try {
                ler(c)
            } catch (e: IOException) {
                throw erroDeRede(endereco, e)
            }
        } finally {
            c.disconnect()
        }
    }

    companion object {
        const val RESPOSTA_ESTRANHA = "O PC respondeu algo que este app não entende. O Hub está atualizado?"

        /**
         * Troca o código de 6 dígitos mostrado no Hub por uma chave. [aparelho]: identificação
         * deste tablet (UUID); [nome]: como ele aparece no Hub.
         */
        fun parear(
            endereco: String,
            codigo: String,
            aparelho: String,
            nome: String,
            tempoConexaoMs: Int = 3_000,
            tempoLeituraMs: Int = 15_000,
        ): String {
            val corpo = JSONObject().put("codigo", codigo).put("aparelho", aparelho).put("nome", nome)
                .toString().toByteArray()
            val c = try {
                (URL(EnderecoHub.url(endereco, "parear")).openConnection() as HttpURLConnection).apply {
                    connectTimeout = tempoConexaoMs
                    readTimeout = tempoLeituraMs
                    useCaches = false
                    instanceFollowRedirects = false
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    setFixedLengthStreamingMode(corpo.size)
                }
            } catch (e: IOException) {
                throw erroDeRede(endereco, e)
            }
            try {
                val codigoHttp = try {
                    c.outputStream.use { it.write(corpo) }
                    c.responseCode
                } catch (e: IOException) {
                    throw erroDeRede(endereco, e)
                }
                if (codigoHttp != HttpURLConnection.HTTP_OK) {
                    val texto = runCatching { c.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
                    throw erroDoHub(codigoHttp, texto)
                }
                val texto = try {
                    c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
                } catch (e: IOException) {
                    throw erroDeRede(endereco, e)
                }
                return try {
                    JSONObject(texto).getString("token").also { if (it.isBlank()) throw JSONException("token vazio") }
                } catch (e: JSONException) {
                    throw ErroSinc(RESPOSTA_ESTRANHA, causa = e)
                }
            } finally {
                c.disconnect()
            }
        }

        private fun erroDoHub(codigo: Int, texto: String?): ErroSinc {
            val doHub = texto?.let { runCatching { JSONObject(it).optString("erro") }.getOrNull() }?.ifBlank { null }
            return ErroSinc(doHub ?: "O PC respondeu com erro $codigo.", semAcesso = codigo == HttpURLConnection.HTTP_UNAUTHORIZED)
        }

        private fun erroDeRede(endereco: String, e: IOException): ErroSinc = when (e) {
            is ConnectException, is SocketTimeoutException, is NoRouteToHostException, is UnknownHostException -> ErroSinc(
                "O PC não respondeu em ${EnderecoHub.paraMostrar(endereco)}. Confira se o Hub está aberto com a " +
                    "sincronização ligada e se o tablet está no Wi-Fi de casa.",
                foraDeAlcance = true,
                causa = e,
            )
            else -> ErroSinc("A conexão com o PC caiu.", foraDeAlcance = true, causa = e)
        }
    }
}

package br.caderno.sinc

import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** Endereço do PC com o Hub, como se digita ("192.168.0.10" ou "192.168.0.10:8766"). */
object EnderecoHub {
    const val PORTA_PADRAO = 8766
    private val HOST = Regex("^[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?$")

    /** "host:porta" sem "http://", ou null se o texto não é um endereço. */
    fun normalizar(texto: String): String? {
        var t = texto.trim().removeSuffix("/")
        if (t.startsWith("http://", ignoreCase = true)) t = t.substring("http://".length)
        if (t.isEmpty() || t.contains("://") || t.contains('/') || t.any { it.isWhitespace() }) return null
        val doisPontos = t.lastIndexOf(':')
        val host = if (doisPontos >= 0) t.substring(0, doisPontos) else t
        val porta = if (doisPontos >= 0) t.substring(doisPontos + 1).toIntOrNull() ?: return null else PORTA_PADRAO
        if (porta !in 1..65535 || !HOST.matches(host)) return null
        return "$host:$porta"
    }

    /** Como mostrar: sem a porta quando é a padrão. */
    fun paraMostrar(endereco: String): String = endereco.removeSuffix(":$PORTA_PADRAO")

    fun url(endereco: String, rota: String): String = "http://$endereco/sinc/v1/$rota"
}

/** A cópia de segurança no PC, como fica guardada neste tablet. */
data class ConfigSinc(
    /** "host:porta" do PC; fica guardado mesmo desligada, para o próximo pareamento. */
    val endereco: String? = null,
    /** Chave que o Hub deu no pareamento; null = desligada. */
    val token: String? = null,
    /** Identificação deste tablet no Hub (UUID), criada no primeiro pareamento e mantida. */
    val aparelhoId: String? = null,
    /** Última sincronização que terminou sem erro (epoch ms). */
    val ultimaSincEm: Long? = null,
    /** Falha da última tentativa; null = a última deu certo. */
    val erro: String? = null,
    /**
     * Como cada arquivo estava da última vez que este tablet e o PC concordaram. Continua
     * valendo depois de desligar: num novo pareamento, o que sumiu daqui some do PC também.
     */
    val vistos: Map<String, PlanoSinc.Visto> = emptyMap(),
) {
    val ligada: Boolean get() = endereco != null && token != null

    fun paraJson(): String {
        val v = JSONObject()
        for ((c, x) in vistos) {
            v.put(c, JSONObject().put("tamanho", x.tamanho).put("modificado", x.modificado).put("sha256", x.sha256))
        }
        return JSONObject()
            .put("endereco", endereco ?: JSONObject.NULL)
            .put("token", token ?: JSONObject.NULL)
            .put("aparelhoId", aparelhoId ?: JSONObject.NULL)
            .put("ultimaSincEm", ultimaSincEm ?: JSONObject.NULL)
            .put("erro", erro ?: JSONObject.NULL)
            .put("vistos", v)
            .toString()
    }

    companion object {
        /** Texto ilegível (arquivo estragado, outra versão) volta ao padrão: desligada. */
        fun deJson(texto: String?): ConfigSinc {
            if (texto.isNullOrBlank()) return ConfigSinc()
            return try {
                val o = JSONObject(texto)
                val v = o.optJSONObject("vistos")
                val vistos = HashMap<String, PlanoSinc.Visto>()
                if (v != null) {
                    for (c in v.keys()) {
                        val x = v.getJSONObject(c)
                        vistos[c] = PlanoSinc.Visto(x.getLong("tamanho"), x.getLong("modificado"), x.getString("sha256"))
                    }
                }
                ConfigSinc(
                    endereco = o.textoOuNull("endereco"),
                    token = o.textoOuNull("token"),
                    aparelhoId = o.textoOuNull("aparelhoId"),
                    ultimaSincEm = if (o.isNull("ultimaSincEm")) null else o.optLong("ultimaSincEm"),
                    erro = o.textoOuNull("erro"),
                    vistos = vistos,
                )
            } catch (e: JSONException) {
                ConfigSinc()
            }
        }

        private fun JSONObject.textoOuNull(nome: String): String? = if (isNull(nome)) null else optString(nome).ifEmpty { null }
    }
}

/**
 * Guarda a [ConfigSinc] num arquivo (no app, em `noBackupFilesDir`: a chave não vai para o
 * backup do Android). Grava inteiro num .tmp e troca, para um corte de energia não estragar.
 */
class ArmazemConfigSinc(private val arquivo: File) {
    @Volatile private var cache: ConfigSinc? = null

    @Synchronized
    fun ler(): ConfigSinc = cache ?: ConfigSinc.deJson(
        try {
            if (arquivo.exists()) arquivo.readText() else null
        } catch (e: IOException) {
            null
        },
    ).also { cache = it }

    @Synchronized
    fun atualizar(transformacao: (ConfigSinc) -> ConfigSinc): ConfigSinc {
        val nova = transformacao(ler())
        arquivo.parentFile?.mkdirs()
        val tmp = File(arquivo.path + ".tmp")
        tmp.writeText(nova.paraJson())
        if (!tmp.renameTo(arquivo)) {
            arquivo.delete()
            if (!tmp.renameTo(arquivo)) throw IOException("não consegui gravar ${arquivo.name}")
        }
        cache = nova
        return nova
    }
}

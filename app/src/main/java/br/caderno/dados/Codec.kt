package br.caderno.dados

import br.caderno.modelo.Afim
import br.caderno.modelo.Camadas
import br.caderno.modelo.ConteudoTexto
import br.caderno.modelo.ListaParagrafo
import br.caderno.modelo.TipoLista
import br.caderno.modelo.TipoTrecho
import br.caderno.modelo.Trecho
import br.caderno.modelo.Dono
import br.caderno.modelo.Entradas
import br.caderno.modelo.Estilo
import br.caderno.modelo.FonteImagem
import br.caderno.modelo.IdElemento
import br.caderno.modelo.Props
import br.caderno.modelo.Registro
import br.caderno.modelo.TipoPincel
import br.caderno.modelo.Versao
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Codificação binária de um [Registro] (o "payload" de cada quadro do log).
 * Especificação completa em docs/FORMATO.md. Inteiros em big-endian; "var" = varint LEB128
 * sem sinal; "zz" = varint zigzag (com sinal).
 *
 * Pontos: x e y quantizados em 1/64 de unidade e gravados como diferença do ponto anterior;
 * tempo como diferença em ms; pressão em 1/65535; ângulos em 1/65535 de volta.
 */
object Codec {
    const val TIPO_CRIA = 1
    const val TIPO_ALTERA = 2
    const val TIPO_META = 3
    const val TIPO_IMAGEM = 4
    const val TIPO_LINK = 5
    const val TIPO_VISOR = 6
    const val TIPO_NA_PAGINA = 7
    const val TIPO_NA_CAMADA = 8
    const val TIPO_TEXTO = 9
    const val TIPO_ALTERA_TEXTO = 10

    /** Mais trechos ou itens de lista que isso numa caixa de texto é arquivo estragado. */
    const val MAX_TRECHOS = 1_000_000

    /** Mais páginas que isso num visualizador é arquivo estragado. */
    const val MAX_PAGINAS = 100_000

    const val QUANT_XY = 64f
    private const val QUANT_U16 = 65535f
    private const val VOLTA = (2 * PI).toFloat()

    fun codificar(r: Registro): ByteArray {
        val s = Saida()
        when (r) {
            is Registro.Cria -> {
                s.u8(TIPO_CRIA); versao(s, r.versao); id(s, r.id)
                s.zz(r.z)
                estilo(s, r.estilo)
                props(s, r.props)
                entradas(s, r.entradas)
            }
            is Registro.CriaImagem -> {
                s.u8(TIPO_IMAGEM); versao(s, r.versao); id(s, r.id)
                s.zz(r.z)
                s.texto(r.fonte.anexo); s.zz(r.fonte.pagina.toLong())
                s.f32(r.largura); s.f32(r.altura)
                props(s, r.props)
            }
            is Registro.CriaLink -> {
                s.u8(TIPO_LINK); versao(s, r.versao); id(s, r.id)
                s.zz(r.z)
                s.texto(r.destino)
                s.f32(r.largura); s.f32(r.altura)
                props(s, r.props)
            }
            is Registro.CriaVisor -> {
                s.u8(TIPO_VISOR); versao(s, r.versao); id(s, r.id)
                s.zz(r.z)
                s.texto(r.anexo)
                s.var64(r.paginasPt.size.toLong())
                for ((l, a) in r.paginasPt) { s.f32(l); s.f32(a) }
                s.f32(r.largura); s.f32(r.altura)
                props(s, r.props)
            }
            is Registro.CriaTexto -> {
                s.u8(TIPO_TEXTO); versao(s, r.versao); id(s, r.id)
                s.zz(r.z)
                conteudo(s, r.conteudo)
                props(s, r.props)
            }
            is Registro.AlteraTexto -> {
                s.u8(TIPO_ALTERA_TEXTO); versao(s, r.versao); id(s, r.id)
                conteudo(s, r.conteudo)
            }
            is Registro.NaPagina -> {
                s.u8(TIPO_NA_PAGINA); versao(s, r.versao); id(s, r.id)
                val d = r.dono
                if (d == null) s.u8(0) else { s.u8(1); id(s, d.visor); s.var64(d.pagina.toLong()) }
            }
            is Registro.NaCamada -> {
                s.u8(TIPO_NA_CAMADA); versao(s, r.versao); id(s, r.id); s.texto(r.camada)
            }
            is Registro.Altera -> {
                s.u8(TIPO_ALTERA); versao(s, r.versao); id(s, r.id)
                props(s, r.props)
            }
            is Registro.Meta -> {
                s.u8(TIPO_META); versao(s, r.versao)
                s.texto(r.chave); s.texto(r.valor)
            }
        }
        return s.bytes()
    }

    /** Lê um registro; lança [FormatoInvalido] se os bytes não fazem sentido. */
    fun decodificar(bytes: ByteArray): Registro {
        val e = Entrada(bytes)
        val r = when (val tipo = e.u8()) {
            TIPO_CRIA -> {
                val v = versao(e); val id = id(e)
                val z = e.zz()
                val est = estilo(e)
                val p = props(e)
                val en = entradas(e)
                Registro.Cria(id, v, z, est, en, p)
            }
            TIPO_IMAGEM -> {
                val v = versao(e); val id = id(e)
                val z = e.zz()
                val anexo = e.texto()
                val pagina = e.zz()
                if (pagina < -1 || pagina > Int.MAX_VALUE) throw FormatoInvalido("página $pagina")
                val l = e.f32(); val a = e.f32()
                if (!(l > 0f) || !(a > 0f) || l.isInfinite() || a.isInfinite()) throw FormatoInvalido("imagem ${l}x$a")
                Registro.CriaImagem(id, v, z, FonteImagem(anexo, pagina.toInt()), l, a, props(e))
            }
            TIPO_LINK -> {
                val v = versao(e); val id = id(e)
                val z = e.zz()
                val destino = e.texto()
                val l = e.f32(); val a = e.f32()
                if (!(l > 0f) || !(a > 0f) || l.isInfinite() || a.isInfinite()) throw FormatoInvalido("link ${l}x$a")
                Registro.CriaLink(id, v, z, destino, l, a, props(e))
            }
            TIPO_VISOR -> {
                val v = versao(e); val id = id(e)
                val z = e.zz()
                val anexo = e.texto()
                val n = e.var64()
                if (n < 1 || n > MAX_PAGINAS) throw FormatoInvalido("visualizador com $n páginas")
                val paginas = List(n.toInt()) { e.f32() to e.f32() }
                val l = e.f32(); val a = e.f32()
                if (!(l > 0f) || !(a > 0f) || l.isInfinite() || a.isInfinite()) throw FormatoInvalido("visualizador ${l}x$a")
                Registro.CriaVisor(id, v, z, anexo, paginas, l, a, props(e))
            }
            TIPO_TEXTO -> {
                val v = versao(e); val id = id(e)
                val z = e.zz()
                val c = conteudo(e)
                Registro.CriaTexto(id, v, z, c, props(e))
            }
            TIPO_ALTERA_TEXTO -> {
                val v = versao(e); val id = id(e)
                Registro.AlteraTexto(id, v, conteudo(e))
            }
            TIPO_NA_PAGINA -> {
                val v = versao(e); val id = id(e)
                val dono = when (val tem = e.u8()) {
                    0 -> null
                    1 -> {
                        val visor = id(e)
                        val p = e.var64()
                        if (p < 0 || p >= MAX_PAGINAS) throw FormatoInvalido("página $p")
                        Dono(visor, p.toInt())
                    }
                    else -> throw FormatoInvalido("dono $tem")
                }
                Registro.NaPagina(id, v, dono)
            }
            TIPO_NA_CAMADA -> {
                val v = versao(e); val id = id(e)
                val camada = e.texto()
                if (!Camadas.idValido(camada)) throw FormatoInvalido("camada $camada")
                Registro.NaCamada(id, v, camada)
            }
            TIPO_ALTERA -> {
                val v = versao(e); val id = id(e)
                Registro.Altera(id, v, props(e))
            }
            TIPO_META -> {
                val v = versao(e)
                Registro.Meta(e.texto(), e.texto(), v)
            }
            else -> throw FormatoInvalido("tipo de registro desconhecido: $tipo")
        }
        return r
    }

    private fun versao(s: Saida, v: Versao) { s.var64(v.lamport); s.i64(v.disp) }
    private fun versao(e: Entrada) = Versao(e.var64(), e.i64())

    private fun id(s: Saida, id: IdElemento) { s.i64(id.disp); s.var64(id.n) }
    private fun id(e: Entrada) = IdElemento(e.i64(), e.var64())

    private fun conteudo(s: Saida, c: ConteudoTexto) {
        s.texto(c.texto)
        s.f32(c.tamanhoFonte); s.f32(c.larguraMax); s.f32(c.largura); s.f32(c.altura)
        s.var64(c.trechos.size.toLong())
        for (t in c.trechos) {
            s.var64(t.inicio.toLong()); s.var64(t.fim.toLong()); s.u8(t.tipo.codigo); s.i32(t.valor)
        }
        s.var64(c.listas.size.toLong())
        for (l in c.listas) { s.var64(l.inicio.toLong()); s.u8(l.tipo.codigo) }
    }

    /** Trechos e listas de tipo desconhecido (de uma versão mais nova) são ignorados. */
    private fun conteudo(e: Entrada): ConteudoTexto {
        val texto = e.texto()
        val fonte = e.f32(); val larguraMax = e.f32(); val l = e.f32(); val a = e.f32()
        for (v in floatArrayOf(fonte, larguraMax, l, a)) if (!(v > 0f) || v.isInfinite()) throw FormatoInvalido("texto com medida $v")
        val n = e.var64()
        if (n < 0 || n > MAX_TRECHOS) throw FormatoInvalido("$n trechos")
        val trechos = ArrayList<Trecho>()
        repeat(n.toInt()) {
            val ini = e.var64(); val fim = e.var64(); val tipo = e.u8(); val valor = e.i32()
            if (ini > fim || fim > texto.length) throw FormatoInvalido("trecho $ini..$fim")
            TipoTrecho.doCodigo(tipo)?.let { trechos += Trecho(ini.toInt(), fim.toInt(), it, valor) }
        }
        val m = e.var64()
        if (m < 0 || m > MAX_TRECHOS) throw FormatoInvalido("$m listas")
        val listas = ArrayList<ListaParagrafo>()
        repeat(m.toInt()) {
            val ini = e.var64(); val tipo = e.u8()
            if (ini > texto.length) throw FormatoInvalido("lista em $ini")
            TipoLista.doCodigo(tipo)?.let { listas += ListaParagrafo(ini.toInt(), it) }
        }
        return ConteudoTexto(texto, trechos, listas, fonte, larguraMax, l, a)
    }

    private fun estilo(s: Saida, est: Estilo) {
        s.u8(est.tipo.codigo); s.i32(est.cor); s.f32(est.tamanho); s.f32(est.pressaoMaxima)
    }

    private fun estilo(e: Entrada) = Estilo(TipoPincel.doCodigo(e.u8()), e.i32(), e.f32(), e.f32())

    private fun props(s: Saida, p: Props) {
        val temTr = !p.transformacao.identidade
        s.u8((if (p.apagado) 1 else 0) or (if (temTr) 2 else 0))
        s.i32(p.cor)
        if (temTr) for (v in p.transformacao.valores()) s.f32(v)
    }

    private fun props(e: Entrada): Props {
        val flags = e.u8()
        val cor = e.i32()
        val tr = if (flags and 2 != 0) Afim(e.f32(), e.f32(), e.f32(), e.f32(), e.f32(), e.f32()) else Afim.IDENTIDADE
        return Props(tr, cor, flags and 1 != 0)
    }

    private fun entradas(s: Saida, en: Entradas) {
        val n = en.tamanho
        s.var64(n.toLong())
        val temUnidade = !en.unidadeCm.isNaN()
        val flags = (if (en.pressoes != null) 1 else 0) or (if (en.inclinacoes != null) 2 else 0) or
            (if (en.orientacoes != null) 4 else 0) or (if (temUnidade) 8 else 0)
        s.u8(flags)
        s.u8(en.ferramenta)
        if (temUnidade) s.f32(en.unidadeCm)
        s.i32(en.semente)
        var qx = 0L; var qy = 0L; var t = 0L
        for (i in 0 until n) {
            val nx = (en.xs[i] * QUANT_XY).roundToLong()
            val ny = (en.ys[i] * QUANT_XY).roundToLong()
            s.zz(nx - qx); s.zz(ny - qy); s.zz(en.tempos[i] - t)
            qx = nx; qy = ny; t = en.tempos[i]
            en.pressoes?.let { s.u16((it[i].coerceIn(0f, 1f) * QUANT_U16).roundToInt()) }
            en.inclinacoes?.let { s.u16(angulo(it[i])) }
            en.orientacoes?.let { s.u16(angulo(it[i])) }
        }
    }

    private fun entradas(e: Entrada): Entradas {
        val n = e.var64()
        if (n < 0 || n > 1_000_000) throw FormatoInvalido("traço com $n pontos")
        val m = n.toInt()
        val flags = e.u8()
        val ferramenta = e.u8()
        val unidade = if (flags and 8 != 0) e.f32() else Float.NaN
        val semente = e.i32()
        val xs = FloatArray(m); val ys = FloatArray(m); val ts = LongArray(m)
        val ps = if (flags and 1 != 0) FloatArray(m) else null
        val inc = if (flags and 2 != 0) FloatArray(m) else null
        val ori = if (flags and 4 != 0) FloatArray(m) else null
        var qx = 0L; var qy = 0L; var t = 0L
        for (i in 0 until m) {
            qx += e.zz(); qy += e.zz(); t += e.zz()
            xs[i] = qx / QUANT_XY; ys[i] = qy / QUANT_XY; ts[i] = t
            ps?.set(i, e.u16() / QUANT_U16)
            inc?.set(i, e.u16() / QUANT_U16 * VOLTA)
            ori?.set(i, e.u16() / QUANT_U16 * VOLTA)
        }
        return Entradas(xs, ys, ts, ps, inc, ori, ferramenta, unidade, semente)
    }

    private fun angulo(rad: Float): Int {
        var v = rad % VOLTA
        if (v < 0) v += VOLTA
        return (v / VOLTA * QUANT_U16).roundToInt().coerceIn(0, 65535)
    }

    /** Arredonda as entradas para a grade do arquivo (o que se lê de volta é exatamente isto). */
    fun quantizar(en: Entradas): Entradas = decodificarEntradas(codificarEntradas(en))

    internal fun codificarEntradas(en: Entradas) = Saida().also { entradas(it, en) }.bytes()
    internal fun decodificarEntradas(b: ByteArray) = entradas(Entrada(b))
}

class FormatoInvalido(msg: String) : Exception(msg)

internal class Saida {
    // Vetor próprio: o ByteArrayOutputStream sincroniza a cada byte escrito.
    private var buf = ByteArray(256)
    private var n = 0
    fun bytes(): ByteArray = buf.copyOf(n)
    private fun garantir(extra: Int) {
        if (n + extra > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, n + extra))
    }
    fun u8(v: Int) {
        garantir(1)
        buf[n++] = v.toByte()
    }
    fun u16(v: Int) { u8(v ushr 8); u8(v) }
    fun i32(v: Int) { u8(v ushr 24); u8(v ushr 16); u8(v ushr 8); u8(v) }
    fun i64(v: Long) { i32((v ushr 32).toInt()); i32(v.toInt()) }
    fun f32(v: Float) = i32(java.lang.Float.floatToRawIntBits(v))
    fun var64(v: Long) {
        var x = v
        while (x and 0x7FL.inv() != 0L) {
            u8(((x and 0x7F) or 0x80).toInt())
            x = x ushr 7
        }
        u8(x.toInt())
    }
    fun zz(v: Long) = var64((v shl 1) xor (v shr 63))
    fun texto(t: String) {
        val b = t.toByteArray(Charsets.UTF_8)
        var64(b.size.toLong())
        garantir(b.size)
        b.copyInto(buf, n)
        n += b.size
    }
}

internal class Entrada(private val b: ByteArray) {
    private var p = 0
    fun u8(): Int {
        if (p >= b.size) throw FormatoInvalido("registro curto")
        return b[p++].toInt() and 0xFF
    }
    fun u16() = (u8() shl 8) or u8()
    fun i32() = (u8() shl 24) or (u8() shl 16) or (u8() shl 8) or u8()
    fun i64() = (i32().toLong() shl 32) or (i32().toLong() and 0xFFFFFFFFL)
    fun f32() = java.lang.Float.intBitsToFloat(i32())
    fun var64(): Long {
        var resultado = 0L
        var desloc = 0
        while (true) {
            val byte = u8()
            resultado = resultado or ((byte and 0x7F).toLong() shl desloc)
            if (byte and 0x80 == 0) return resultado
            desloc += 7
            if (desloc > 63) throw FormatoInvalido("varint longo demais")
        }
    }
    fun zz(): Long {
        val v = var64()
        return (v ushr 1) xor -(v and 1)
    }
    fun texto(): String {
        val n = var64()
        if (n < 0 || p + n > b.size) throw FormatoInvalido("texto além do fim")
        val s = String(b, p, n.toInt(), Charsets.UTF_8)
        p += n.toInt()
        return s
    }
}

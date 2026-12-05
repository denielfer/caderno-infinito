package br.caderno.modelo

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Retângulo alinhado aos eixos, em coordenadas do mundo (ou locais de um traço). */
data class Retangulo(val esq: Float, val topo: Float, val dir: Float, val base: Float) {
    val largura get() = dir - esq
    val altura get() = base - topo
    val centroX get() = (esq + dir) / 2f
    val centroY get() = (topo + base) / 2f
    val vazio get() = dir < esq || base < topo

    fun intersecta(o: Retangulo) = !vazio && !o.vazio && esq <= o.dir && o.esq <= dir && topo <= o.base && o.topo <= base

    fun contem(x: Float, y: Float) = x in esq..dir && y in topo..base

    fun uniao(o: Retangulo): Retangulo = when {
        vazio -> o
        o.vazio -> this
        else -> Retangulo(min(esq, o.esq), min(topo, o.topo), max(dir, o.dir), max(base, o.base))
    }

    fun expandir(m: Float) = if (vazio) this else Retangulo(esq - m, topo - m, dir + m, base + m)

    companion object {
        val VAZIO = Retangulo(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY)

        fun dePontos(xs: FloatArray, ys: FloatArray, n: Int = xs.size): Retangulo {
            if (n == 0) return VAZIO
            var x0 = xs[0]; var x1 = xs[0]; var y0 = ys[0]; var y1 = ys[0]
            for (i in 1 until n) {
                val x = xs[i]; val y = ys[i]
                if (x < x0) x0 = x
                if (x > x1) x1 = x
                if (y < y0) y0 = y
                if (y > y1) y1 = y
            }
            return Retangulo(x0, y0, x1, y1)
        }

        fun centrado(x: Float, y: Float, raio: Float) = Retangulo(x - raio, y - raio, x + raio, y + raio)
    }
}

/**
 * Transformação afim 2D na ordem do SVG/Android:
 * x' = a·x + c·y + e,  y' = b·x + d·y + f.
 */
data class Afim(
    val a: Float = 1f,
    val b: Float = 0f,
    val c: Float = 0f,
    val d: Float = 1f,
    val e: Float = 0f,
    val f: Float = 0f,
) {
    fun x(px: Float, py: Float) = a * px + c * py + e
    fun y(px: Float, py: Float) = b * px + d * py + f

    /** Composição: o resultado aplica primeiro [antes] e depois esta. */
    fun apos(antes: Afim) = Afim(
        a = a * antes.a + c * antes.b,
        b = b * antes.a + d * antes.b,
        c = a * antes.c + c * antes.d,
        d = b * antes.c + d * antes.d,
        e = a * antes.e + c * antes.f + e,
        f = b * antes.e + d * antes.f + f,
    )

    fun inversa(): Afim? {
        val det = a * d - b * c
        if (abs(det) < 1e-12f || !det.isFinite()) return null
        val ia = d / det
        val ib = -b / det
        val ic = -c / det
        val id = a / det
        return Afim(ia, ib, ic, id, -(ia * e + ic * f), -(ib * e + id * f))
    }

    /** Fator de escala médio (raiz do determinante): converte raios e espessuras. */
    val escalaMedia: Float get() = sqrt(abs(a * d - b * c))

    val identidade get() = this == IDENTIDADE

    /** Caixa alinhada que contém o retângulo depois de transformado. */
    fun aplicar(r: Retangulo): Retangulo {
        if (r.vazio) return r
        if (identidade) return r
        val xs = floatArrayOf(x(r.esq, r.topo), x(r.dir, r.topo), x(r.dir, r.base), x(r.esq, r.base))
        val ys = floatArrayOf(y(r.esq, r.topo), y(r.dir, r.topo), y(r.dir, r.base), y(r.esq, r.base))
        return Retangulo.dePontos(xs, ys)
    }

    fun valores() = floatArrayOf(a, b, c, d, e, f)

    companion object {
        val IDENTIDADE = Afim()

        fun translacao(dx: Float, dy: Float) = Afim(e = dx, f = dy)

        /** Escala uniforme em torno de (cx, cy). */
        fun escala(s: Float, cx: Float, cy: Float) = Afim(a = s, d = s, e = cx - s * cx, f = cy - s * cy)

        /** Rotação de [rad] radianos (sentido horário na tela, y para baixo) em torno de (cx, cy). */
        fun rotacao(rad: Float, cx: Float, cy: Float): Afim {
            val co = cos(rad)
            val si = sin(rad)
            return Afim(a = co, b = si, c = -si, d = co, e = cx - co * cx + si * cy, f = cy - si * cx - co * cy)
        }
    }
}

object Geo {
    /** Distância do ponto (px, py) ao segmento (ax, ay)–(bx, by). */
    fun distanciaSegmento(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val vx = bx - ax
        val vy = by - ay
        val comp2 = vx * vx + vy * vy
        if (comp2 <= 0f) return hypot(px - ax, py - ay)
        val t = (((px - ax) * vx + (py - ay) * vy) / comp2).coerceIn(0f, 1f)
        return hypot(px - (ax + t * vx), py - (ay + t * vy))
    }

    /** Ponto dentro do polígono (regra par-ímpar). [poligono] = x0, y0, x1, y1, ... */
    fun dentroDoPoligono(x: Float, y: Float, poligono: FloatArray): Boolean {
        val n = poligono.size / 2
        if (n < 3) return false
        var dentro = false
        var j = n - 1
        for (i in 0 until n) {
            val xi = poligono[2 * i]; val yi = poligono[2 * i + 1]
            val xj = poligono[2 * j]; val yj = poligono[2 * j + 1]
            if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) dentro = !dentro
            j = i
        }
        return dentro
    }

    fun limitesPoligono(poligono: FloatArray): Retangulo {
        val n = poligono.size / 2
        if (n == 0) return Retangulo.VAZIO
        val xs = FloatArray(n) { poligono[2 * it] }
        val ys = FloatArray(n) { poligono[2 * it + 1] }
        return Retangulo.dePontos(xs, ys)
    }
}

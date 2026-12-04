package com.pelmeni.sim

import kotlin.math.*
import kotlin.random.Random

data class Pelmen(
    var x: Float, var y: Float,
    var vx: Float = 0f, var vy: Float = 0f,
    var rot: Float = 0f, var vRot: Float = 0f,
    var cook: Float = 0f, var buoyancy: Float = 0f,
    var stuck: Float = 0f, var burst: Boolean = false
)

data class Spice(val leaf: Boolean, var angle: Float, val dist: Float, var rot: Float = 0f)
data class Bubble(val x: Float, val y: Float, var r: Float, var life: Float = 1f)
data class Puff(val x: Float, var y: Float, var r: Float, val vy: Float, var alpha: Float, val smoke: Boolean)
data class Splash(val x: Float, val y: Float, var r: Float, val maxR: Float, var alpha: Float, val color: Int)
data class DishResult(val score: Int, val rank: String, val color: Int, val notes: List<String>)

class GameState {
    var finished = false
    var water = 0f
    var temp = 20f
    var heat = 0
    var salt = 0
    var spices = false
    var dropped = false
    var dropTemp = 0f
    var cookTime = 0f
    var foam = 0f
    var boilOvers = 0
    var potBurn = 0f
    var swirl = 0f
    var swirlDir = 1f
    var maxStickEver = 0f
    var overfilled = false

    val pelmeni = mutableListOf<Pelmen>()
    val spiceItems = mutableListOf<Spice>()
    val bubbles = mutableListOf<Bubble>()
    val puffs = mutableListOf<Puff>()
    val splashes = mutableListOf<Splash>()
    private var bubbleCd = 0f

    fun reset() {
        finished = false; water = 0f; temp = 20f; heat = 0
        salt = 0; spices = false; dropped = false; dropTemp = 0f
        cookTime = 0f; foam = 0f; boilOvers = 0; potBurn = 0f
        swirl = 0f; swirlDir = 1f; maxStickEver = 0f; overfilled = false
        pelmeni.clear(); spiceItems.clear(); bubbles.clear(); puffs.clear(); splashes.clear()
    }

    fun addWater(amount: Float) {
        if (finished) return
        water = (water + amount).coerceAtMost(105f)
        if (water > 96f) overfilled = true
        if (temp > 22f) temp = (temp - amount * 0.35f).coerceAtLeast(20f)
        if (foam > 0f) foam = (foam - amount * 0.5f).coerceAtLeast(0f)
    }

    fun addSalt() {
        if (finished) return
        salt++
        repeat(10) {
            val a = Random.nextFloat() * 6.283f
            val r = Random.nextFloat() * 65f
            splashes += Splash(cos(a) * r, sin(a) * r, 1.5f, 7f, 0.9f, 0xFFFFFFFF.toInt())
        }
    }

    fun addSpices(): Boolean {
        if (finished || spices) return false
        spices = true
        spiceItems += Spice(true, Random.nextFloat() * 6.283f, 45f, Random.nextFloat() * 3.14f)
        repeat(5) {
            spiceItems += Spice(false, Random.nextFloat() * 6.283f, 20f + Random.nextFloat() * 55f)
        }
        return true
    }

    fun dropPelmeni(): Boolean {
        if (finished || dropped || water < 20f) return false
        dropped = true
        dropTemp = temp
        temp = (temp - 13f).coerceAtLeast(20f)
        for (i in 0 until 12) {
            val a = i * (6.283f / 12f) + (Random.nextFloat() - 0.5f) * 0.4f
            val d = 16f + Random.nextFloat() * 52f
            val x = cos(a) * d; val y = sin(a) * d
            pelmeni += Pelmen(x, y, (Random.nextFloat() - 0.5f) * 20f, (Random.nextFloat() - 0.5f) * 20f,
                Random.nextFloat() * 6.283f, (Random.nextFloat() - 0.5f) * 1.2f)
            splashes += Splash(x, y, 4f, 24f, 0.8f, 0xFFBAE6FD.toInt())
        }
        return true
    }

    fun stir(nx: Float, ny: Float, dx: Float, dy: Float) {
        if (finished || water <= 10f) return
        val speed = hypot(dx, dy)
        if (speed < 1.5f) return
        val cross = nx * dy - ny * dx
        if (abs(cross) > 4f) swirlDir = if (cross > 0f) 1f else -1f
        swirl = (swirl + speed * 0.05f).coerceAtMost(5.5f)
        foam = (foam - speed * 0.32f).coerceAtLeast(0f)
        for (p in pelmeni) {
            p.stuck = (p.stuck - speed * 0.014f).coerceAtLeast(0f)
            if (hypot(p.x - nx, p.y - ny) < 38f) {
                p.vx += dx * 1.5f; p.vy += dy * 1.5f
                p.stuck = (p.stuck - 0.2f).coerceAtLeast(0f)
            }
        }
    }

    fun avgCook() = if (pelmeni.isEmpty()) 0f else pelmeni.sumOf { it.cook.toDouble() }.toFloat() / pelmeni.size
    fun avgStick() = if (pelmeni.isEmpty()) 0f else pelmeni.sumOf { it.stuck.toDouble() }.toFloat() / pelmeni.size

    fun update(dt: Float, onBubble: () -> Unit, onBoilOver: () -> Unit, onBurn: () -> Unit) {
        if (finished) return
        bubbleCd = (bubbleCd - dt).coerceAtLeast(0f)

        if (water > 5f) {
            potBurn = (potBurn - 25f * dt).coerceAtLeast(0f)
            val rates = floatArrayOf(-2.2f, 2.5f, 6.2f, 12.0f)
            val mass = 0.7f + (water / 100f) * 0.55f
            temp = if (heat == 0) (temp + rates[0] * dt).coerceAtLeast(20f)
            else (temp + (rates[heat] / mass) * dt).coerceAtMost(100f)
            if (temp >= 98f && heat > 0) water = (water - 0.25f * heat * dt).coerceAtLeast(5f)
        } else if (heat > 0) {
            potBurn += (10f + heat * 8f) * dt
            if (Random.nextFloat() < 0.4f) {
                puffs += Puff((Random.nextFloat() - 0.5f) * 90f, (Random.nextFloat() - 0.5f) * 50f,
                    12f, -28f, 0.45f, true)
            }
            if (potBurn >= 100f) { finished = true; onBurn(); return }
        }

        swirl = (swirl - 1.35f * dt).coerceAtLeast(0f)

        if (dropped && temp >= 96f) {
            val gain = when { heat == 3 -> 17f; heat == 2 && water > 82f -> 7f; else -> -12f }
            foam = (foam + gain * dt).coerceIn(0f, 100f)
            if (foam >= 100f) {
                boilOvers++; foam = 60f; water = (water - 7f).coerceAtLeast(20f); onBoilOver()
            }
        } else foam = (foam - 18f * dt).coerceAtLeast(0f)

        if (dropped) {
            cookTime += dt
            val boil = if (temp >= 72f) ((temp - 70f) / 30f).coerceAtLeast(0f) else 0f
            for (i in pelmeni.indices) {
                val p = pelmeni[i]
                p.cook += boil * 4.55f * dt
                if (p.cook > 118f) p.burst = true
                val targetB = if (p.cook >= 52f) ((p.cook - 52f) / 14f).coerceAtMost(1f) else 0f
                p.buoyancy += (targetB - p.buoyancy) * (dt * 2.5f).coerceAtMost(1f)

                if (p.buoyancy < 0.7f && swirl < 0.9f) {
                    val cold = if (temp < 85f) 2.6f else 1f
                    p.stuck = (p.stuck + 0.085f * cold * dt).coerceAtMost(1f)
                    if (p.stuck > maxStickEver) maxStickEver = p.stuck
                } else if (p.buoyancy >= 0.7f) p.stuck = (p.stuck - 0.15f * dt).coerceAtLeast(0f)

                val mob = 1f - p.stuck * 0.85f
                val ang = atan2(p.y, p.x)
                if (swirl > 0.05f) {
                    val sp = swirl * 34f * mob
                    p.vx += -sin(ang) * sp * swirlDir * dt * 2.2f
                    p.vy += cos(ang) * sp * swirlDir * dt * 2.2f
                }
                if (temp > 88f && heat > 0) {
                    val jig = (temp - 88f) * 1.4f * heat * mob
                    p.vx += (Random.nextFloat() - 0.5f) * jig * dt * 10f
                    p.vy += (Random.nextFloat() - 0.5f) * jig * dt * 10f
                }
                for (j in i + 1 until pelmeni.size) {
                    val q = pelmeni[j]
                    val dx = p.x - q.x; val dy = p.y - q.y; val d = hypot(dx, dy)
                    if (d > 0.1f && d < 26f) {
                        val push = (26f - d) * 60f * dt
                        p.vx += (dx / d) * push; p.vy += (dy / d) * push
                        q.vx -= (dx / d) * push; q.vy -= (dy / d) * push
                    }
                }
                val drag = 0.14f.pow(dt)
                p.vx *= drag; p.vy *= drag
                p.x += p.vx * dt; p.y += p.vy * dt
                p.rot += (p.vRot * 0.4f + swirl * swirlDir * 0.7f) * mob * dt
                val curR = hypot(p.x, p.y)
                if (curR > 78f) {
                    p.x = p.x / curR * 78f; p.y = p.y / curR * 78f
                    p.vx *= -0.4f; p.vy *= -0.4f
                }
            }
        }

        for (sp in spiceItems) {
            sp.angle += swirl * swirlDir * 0.55f * dt + if (temp > 92f) 0.15f * dt else 0f
            sp.rot += swirl * 0.4f * dt
        }

        if (water > 15f && temp > 72f && Random.nextFloat() < ((temp - 72f) / 28f) * (0.25f + heat * 0.3f)) {
            val a = Random.nextFloat() * 6.283f; val r = Random.nextFloat() * 86f
            bubbles += Bubble(cos(a) * r, sin(a) * r, 2f + Random.nextFloat() * 4f)
            if (temp > 93f && bubbleCd <= 0f) { onBubble(); bubbleCd = 0.26f }
        }
        if (water > 15f && temp > 68f && Random.nextFloat() < (temp - 65f) / 90f) {
            puffs += Puff((Random.nextFloat() - 0.5f) * 100f, (Random.nextFloat() - 0.5f) * 65f,
                12f + Random.nextFloat() * 14f, -22f, 0.22f, false)
        }

        bubbles.removeAll { it.r += 7f * dt; it.life -= 2.2f * dt; it.life <= 0f }
        puffs.removeAll { it.y += it.vy * dt; it.r += 9f * dt; it.alpha -= 0.22f * dt; it.alpha <= 0f }
        splashes.removeAll { it.r += 52f * dt; it.alpha -= 2.2f * dt; it.alpha <= 0f || it.r >= it.maxR }
    }

    fun status(): Pair<String, Int> {
        val c = avgCook(); val s = avgStick()
        return when {
            potBurn > 15f -> "🔥 Пустая кастрюля горит! Выключи огонь!" to 2
            foam > 68f -> "🫧 Пена убегает! Убавь огонь или помешай!" to 2
            dropped && s > 0.45f -> "🧲 Липнут ко дну! Поводи пальцем по кастрюле!" to 1
            dropped && c > 116f -> "💥 Перевариваются! Срочно вылавливай!" to 2
            dropped && c >= 86f -> "✨ Готовы! Самое время вылавливать!" to 3
            dropped && c >= 52f -> "🥟 Всплыли! Повари ещё чуть-чуть" to 3
            dropped -> "🥄 Помешивай пальцем, пока не всплывут" to 0
            water < 55f -> "💧 Налей воду до 70–80% (зажми кнопку)" to 0
            temp < 95f && heat == 0 -> "🔥 Включи огонь, чтобы вскипятить воду" to 0
            temp < 95f -> (if (salt == 0) "🧂 Пока греется — посоли воду!" else "⏳ Ждём, пока вода закипит...") to 0
            else -> "🔥 Вода кипит! Закидывай пельмени!" to 3
        }
    }

    fun evaluate(): DishResult {
        var score = 100
        val notes = mutableListOf<String>()
        val c = avgCook(); val burst = pelmeni.count { it.burst }

        when {
            c < 45f -> { score -= 60; notes += "🧊 Совсем сырые! Внутри лёд." }
            c < 82f -> { score -= 28; notes += "😬 Недоварил — рано выловил." }
            c <= 114f -> notes += "✅ Идеальная проварка: упругое тесто!"
            c <= 132f -> { score -= 20; notes += "🫧 Слегка переварил, тесто мягковато." }
            else -> { score -= 42; notes += "💥 Переварил в кашу! Лопнуло: $burst из 12." }
        }
        when {
            dropTemp >= 93f -> notes += "🔥 Закинул ровно в кипяток — по классике."
            dropTemp >= 70f -> { score -= 8; notes += "🌡️ Вода не успела полностью закипеть." }
            else -> { score -= 18; notes += "🥶 Закинул в холодную воду — тесто раскисло." }
        }
        when (salt) {
            0 -> { score -= 18; notes += "🧂 Забыл посолить — получились пресные." }
            1, 2 -> notes += "🧂 Соли в самый раз."
            3 -> { score -= 8; notes += "🧂 Слегка солоновато." }
            else -> { score -= 22; notes += "🧂 Пересолил ($salt щеп.)!" }
        }
        if (spices) { score = (score + 4).coerceAtMost(100); notes += "🌿 Лаврушка и перец дали аромат (+4)." }
        if (maxStickEver > 0.78f) { score -= 15; notes += "🧲 Часть пельменей прилипла ко дну." }
        if (water < 50f) { score -= 12; notes += "💧 Маловато воды — было тесно." }
        if (overfilled) { score -= 6; notes += "🌊 Налил воды под самый край." }
        if (boilOvers > 0) { score -= (boilOvers * 10).coerceAtMost(20); notes += "🧽 Пена убегала ($boilOvers раз)." }

        score = score.coerceIn(0, 100)
        val (rank, col) = when {
            score >= 92 -> "🏆 Пельменный Бог" to 0xFF22C55E.toInt()
            score >= 76 -> "👨‍🍳 Шеф-повар общаги" to 0xFF4ADE80.toInt()
            score >= 55 -> "😋 Съедобно под сериал" to 0xFFFBBF24.toInt()
            score >= 30 -> "🤨 Голодный съест..." to 0xFFF97316.toInt()
            else -> "💀 Кулинарная катастрофа" to 0xFFEF4444.toInt()
        }
        return DishResult(score, rank, col, notes)
    }
}

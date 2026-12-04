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

data class FallingPelmen(
    var x: Float, var y: Float, var z: Float,
    var vx: Float, var vy: Float, var vz: Float,
    var rotX: Float, var rotY: Float, var vRot: Float
)

data class FallingBit(
    var x: Float, var y: Float, var z: Float,
    var vx: Float, var vy: Float, var vz: Float,
    val kind: Int, var rot: Float = 0f // 0=соль, 1=перец, 2=лаврушка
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
    var totalAdded = 0

    // Таймеры 3D-анимаций (0..1)
    var packAnim = 0f
    var kettleAnim = 0f
    var saltAnim = 0f
    var spiceAnim = 0f

    val pelmeni = mutableListOf<Pelmen>()
    val fallingPelmeni = mutableListOf<FallingPelmen>()
    val fallingBits = mutableListOf<FallingBit>()
    val spiceItems = mutableListOf<Spice>()
    val bubbles = mutableListOf<Bubble>()
    val puffs = mutableListOf<Puff>()
    val splashes = mutableListOf<Splash>()

    private var bubbleCd = 0f
    private var pourPelmenCd = 0f

    fun waterY() = 0.07f + (water.coerceIn(0f, 105f) / 105f) * 0.94f

    fun reset() {
        finished = false; water = 0f; temp = 20f; heat = 0
        salt = 0; spices = false; dropped = false; dropTemp = 0f
        cookTime = 0f; foam = 0f; boilOvers = 0; potBurn = 0f
        swirl = 0f; swirlDir = 1f; maxStickEver = 0f; overfilled = false
        totalAdded = 0; packAnim = 0f; kettleAnim = 0f; saltAnim = 0f; spiceAnim = 0f
        pelmeni.clear(); fallingPelmeni.clear(); fallingBits.clear()
        spiceItems.clear(); bubbles.clear(); puffs.clear(); splashes.clear()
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
        saltAnim = 1f
        repeat(18) {
            fallingBits += FallingBit(
                x = (Random.nextFloat() - 0.5f) * 0.14f,
                y = 1.66f + Random.nextFloat() * 0.10f,
                z = (Random.nextFloat() - 0.5f) * 0.14f,
                vx = (Random.nextFloat() - 0.5f) * 0.45f,
                vy = -0.35f - Random.nextFloat() * 0.45f,
                vz = (Random.nextFloat() - 0.5f) * 0.45f,
                kind = 0
            )
        }
    }

    fun addSpices(): Boolean {
        if (finished || spices) return false
        spices = true
        spiceAnim = 1f
        fallingBits += FallingBit(0.05f, 1.78f, 0f, -0.15f, -0.2f, 0.08f, kind = 2, rot = Random.nextFloat() * 6f)
        repeat(6) {
            fallingBits += FallingBit(
                (Random.nextFloat() - 0.5f) * 0.18f, 1.72f + Random.nextFloat() * 0.12f, (Random.nextFloat() - 0.5f) * 0.18f,
                (Random.nextFloat() - 0.5f) * 0.55f, -0.4f, (Random.nextFloat() - 0.5f) * 0.55f, kind = 1
            )
        }
        return true
    }

    fun spawnPelmen(): Boolean {
        if (finished || water < 15f || totalAdded >= 26) return false
        totalAdded++
        packAnim = packAnim.coerceAtLeast(0.65f)
        fallingPelmeni += FallingPelmen(
            x = 0.48f + (Random.nextFloat() - 0.5f) * 0.08f,
            y = 1.68f,
            z = (Random.nextFloat() - 0.5f) * 0.12f,
            vx = -0.75f - Random.nextFloat() * 0.55f,
            vy = -0.25f - Random.nextFloat() * 0.3f,
            vz = (Random.nextFloat() - 0.5f) * 0.65f,
            rotX = Random.nextFloat() * 6.28f,
            rotY = Random.nextFloat() * 6.28f,
            vRot = 4f + Random.nextFloat() * 5f
        )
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

    fun update(
        dt: Float, pouringWater: Boolean, pouringPelmeni: Boolean,
        onBubble: () -> Unit, onBoilOver: () -> Unit, onBurn: () -> Unit, onSplash: () -> Unit
    ) {
        if (finished) return
        bubbleCd = (bubbleCd - dt).coerceAtLeast(0f)
        pourPelmenCd = (pourPelmenCd - dt).coerceAtLeast(0f)

        // Плавные анимации предметов
        kettleAnim = if (pouringWater) (kettleAnim + dt * 5.5f).coerceAtMost(1f) else (kettleAnim - dt * 4.0f).coerceAtLeast(0f)
        val wantPack = pouringPelmeni && water >= 15f && totalAdded < 26
        packAnim = if (wantPack || fallingPelmeni.isNotEmpty()) (packAnim + dt * 6f).coerceAtMost(1f)
        else (packAnim - dt * 3.5f).coerceAtLeast(0f)
        saltAnim = (saltAnim - dt * 1.35f).coerceAtLeast(0f)
        spiceAnim = (spiceAnim - dt * 1.6f).coerceAtLeast(0f)

        if (pouringWater) addWater(34f * dt)
        if (wantPack && pourPelmenCd <= 0f) {
            if (spawnPelmen()) pourPelmenCd = 0.17f
        }

        val wy = waterY()

        // Падающие из пачки пельмени
        val itP = fallingPelmeni.iterator()
        while (itP.hasNext()) {
            val fp = itP.next()
            fp.vy -= 5.8f * dt
            fp.x += fp.vx * dt; fp.y += fp.vy * dt; fp.z += fp.vz * dt
            fp.rotX += fp.vRot * dt; fp.rotY += fp.vRot * 0.7f * dt
            if (fp.y <= wy + 0.02f) {
                var px = fp.x * 100f; var py = fp.z * 100f
                val r = hypot(px, py)
                if (r > 72f) { px = px / r * 72f; py = py / r * 72f }
                if (!dropped) { dropped = true; dropTemp = temp }
                temp = (temp - 1.15f).coerceAtLeast(20f)
                pelmeni += Pelmen(px, py, fp.vx * 18f, fp.vz * 18f, fp.rotY, (Random.nextFloat() - 0.5f) * 1.4f)
                splashes += Splash(px, py, 4f, 24f, 0.85f, 0xFFBAE6FD.toInt())
                onSplash()
                itP.remove()
            }
        }

        // Падающая соль и специи
        val itB = fallingBits.iterator()
        while (itB.hasNext()) {
            val b = itB.next()
            b.vy -= (if (b.kind == 2) 1.5f else 5.2f) * dt
            if (b.kind == 2) { b.x += sin(b.rot) * 0.25f * dt; b.rot += 3.5f * dt }
            b.x += b.vx * dt; b.y += b.vy * dt; b.z += b.vz * dt
            if (b.y <= wy) {
                val px = (b.x * 100f).coerceIn(-75f, 75f); val py = (b.z * 100f).coerceIn(-75f, 75f)
                when (b.kind) {
                    0 -> splashes += Splash(px, py, 1.5f, 9f, 0.8f, 0xFFFFFFFF.toInt())
                    1 -> spiceItems += Spice(false, atan2(py, px), hypot(px, py).coerceAtMost(74f))
                    2 -> spiceItems += Spice(true, atan2(py, px), hypot(px, py).coerceAtMost(64f), b.rot)
                }
                itB.remove()
            }
        }

        // Нагрев и выкипание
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
                puffs += Puff((Random.nextFloat() - 0.5f) * 90f, (Random.nextFloat() - 0.5f) * 50f, 12f, -28f, 0.45f, true)
            }
            if (potBurn >= 100f) { finished = true; onBurn(); return }
        }

        swirl = (swirl - 1.35f * dt).coerceAtLeast(0f)

        // Пена (усиливается, если пельменей много)
        if (pelmeni.isNotEmpty() && temp >= 96f) {
            val crowd = 0.65f + (pelmeni.size / 14f).coerceAtMost(1.3f) * 0.55f
            val gain = when { heat == 3 -> 16f * crowd; heat == 2 && water > 82f -> 7f * crowd; else -> -12f }
            foam = (foam + gain * dt).coerceIn(0f, 100f)
            if (foam >= 100f) {
                boilOvers++; foam = 60f; water = (water - 7f).coerceAtLeast(20f); onBoilOver()
            }
        } else foam = (foam - 18f * dt).coerceAtLeast(0f)

        // Физика пельменей в кастрюле
        if (pelmeni.isNotEmpty()) {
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
                    if (d > 0.1f && d < 22f) {
                        val push = (22f - d) * 58f * dt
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
            pelmeni.isNotEmpty() && s > 0.45f -> "🧲 Липнут ко дну! Поводи пальцем по кастрюле!" to 1
            pelmeni.isNotEmpty() && c > 116f -> "💥 Перевариваются! Срочно вылавливай!" to 2
            pelmeni.isNotEmpty() && c >= 86f -> "✨ Готовы (${pelmeni.size} шт.)! Самое время вылавливать!" to 3
            pelmeni.isNotEmpty() && c >= 52f -> "🥟 Всплыли! Повари ещё чуть-чуть" to 3
            pelmeni.isNotEmpty() -> "🥄 Помешивай пальцем (можно досыпать ещё из пачки)" to 0
            water < 55f -> "💧 Зажми «Вода», чтобы налить из чайника до 70–80%" to 0
            temp < 95f && heat == 0 -> "🔥 Включи огонь, чтобы вскипятить воду" to 0
            temp < 95f -> (if (salt == 0) "🧂 Пока греется — кинь щепотку соли!" else "⏳ Ждём, пока вода закипит...") to 0
            else -> "🥟 Вода кипит! Жми или держи «Пачка», чтобы насыпать пельмени" to 3
        }
    }

    fun evaluate(): DishResult {
        var score = 100
        val notes = mutableListOf<String>()
        val n = pelmeni.size
        val c = avgCook()
        val spread = (pelmeni.maxOfOrNull { it.cook } ?: 0f) - (pelmeni.minOfOrNull { it.cook } ?: 0f)
        val burst = pelmeni.count { it.burst }

        when {
            c < 45f -> { score -= 60; notes += "🧊 Совсем сырые! Внутри лёд." }
            c < 82f -> { score -= 28; notes += "😬 Недоварил — рано выловил." }
            c <= 114f -> notes += "✅ Идеальная проварка: упругое тесто!"
            c <= 132f -> { score -= 20; notes += "🫧 Слегка переварил, тесто мягковато." }
            else -> { score -= 42; notes += "💥 Переварил в кашу! Лопнуло: $burst из $n." }
        }
        when {
            n < 6 -> { score -= 8; notes += "🥟 Скромная порция ($n шт.) — только раззадорил аппетит." }
            n <= 18 -> notes += "🥟 Отличная порция: $n шт."
            else -> { score -= 5; notes += "🥟 Целая гора ($n шт.) — в кастрюле было тесновато." }
        }
        if (spread > 35f) {
            score -= 10
            notes += "⏱️ Закидывал в разное время — часть сварилась, часть нет."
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

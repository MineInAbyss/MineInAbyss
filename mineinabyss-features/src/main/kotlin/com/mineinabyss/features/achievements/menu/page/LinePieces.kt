package com.mineinabyss.features.achievements.menu.page

import kotlin.math.*

data class LinePiece(val name: String, val at: Point, val x: Point, val y: Point)

// line generator made in hell
class LinePieces(private val page: PageLayout, private val area: PageArea, private val frameOf: (String) -> String) {
    private val scale = page.lineWidth / STROKE

    private class Arm(val dir: Point, var room: Double)

    private class Spot(val at: Point) {
        val arms = mutableListOf<Arm>()
        var plus = false
        var tip = false
        var cut = 0.0
    }

    private class End(val dir: Point, val ring: Double?, val spot: Spot?)

    private class Segment(val from: Point, val dir: Point, val length: Double, val ends: List<End>)

    private class Joined(val name: String, val x: Point, val y: Point)

    fun build(lines: List<PageLine>): List<LinePiece> {
        val spots = LinkedHashMap<Pair<Int, Int>, Spot>()
        val segments = lines.flatMap { segmentsOf(it, spots) }
        return buildList {
            spots.values.forEach { addSpot(it) }
            segments.forEach { addSegment(it) }
        }
    }

    private fun segmentsOf(line: PageLine, spots: MutableMap<Pair<Int, Int>, Spot>): List<Segment> {
        val start = page.positionOf(line.from) ?: return emptyList()
        val end = page.positionOf(line.to) ?: return emptyList()
        val all = (listOf(start) + line.points + end).map(area::toScreen)
        val path = all.filterIndexed { i, p -> i == 0 || distance(p, all[i - 1]) > 0.5 }

        fun endAt(at: Point, dir: Point, id: String?): End {
            if (id != null && id !in page.joints) return End(dir, ringOf(id, dir), null)
            val spot = spots.getOrPut(round(at.x * 2) to round(at.y * 2)) { Spot(at) }
            if (id != null && page.isPlus(id)) spot.plus = true
            return End(dir, null, spot)
        }

        return path.zipWithNext().mapIndexedNotNull { i, (a, b) ->
            val length = distance(a, b)
            val dir = Point((b.x - a.x) / length, (b.y - a.y) / length)
            val ends = listOf(
                endAt(a, dir, line.from.takeIf { i == 0 }),
                endAt(b, -dir, line.to.takeIf { i == path.size - 2 }),
            )
            val room = length - ends.sumOf { it.ring ?: 0.0 }
            if (room <= 0) return@mapIndexedNotNull null
            val share = if (ends.any { it.ring != null }) room * 0.8 else room / 2
            for (e in ends) {
                val arms = e.spot?.arms ?: continue
                val same = arms.find { degrees(it.dir, e.dir) < 8 }
                if (same != null) same.room = max(same.room, share) else arms += Arm(e.dir, share)
            }
            Segment(a, dir, length, ends)
        }
    }

    private fun ringOf(id: String, dir: Point): Double {
        val frame = frameOf(id)
        val (x, y) = RINGS.getValue(frame)
        return page.sizeOf(frame) / 2 / hypot(dir.x / x, dir.y / y) - 1
    }

    private fun MutableList<LinePiece>.put(name: String, at: Point, x: Point, y: Point) {
        add(LinePiece(name, at, x * scale, y * scale))
    }

    private fun MutableList<LinePiece>.addSpot(spot: Spot) {
        if (spot.arms.isEmpty()) return
        if (spot.plus) {
            spot.cut = page.nodeSize * 0.21
            return
        }
        val piece = pieceFor(spot.arms.map { it.dir })
        if (piece == null) {
            put("knot", spot.at, RIGHT, DOWN)
            return
        }
        if (piece.name == "end") {
            spot.tip = true
            return
        }
        val pick = chance(spot.at)
        var name = piece.name
        if (name == "corner") {
            if (spot.arms.minOf { it.room } < REACH.getValue("corner") * scale) name = "bend"
            spot.cut = REACH.getValue(name) * scale
            name += "_${1 + floor(pick * 3).toInt()}"
        } else spot.cut = (REACH[name] ?: 0) * scale
        val swap = pick * 6 % 1 > 0.5 && spot.arms.size == 2
        val grow = 1 / abs(piece.x.x * piece.y.y - piece.x.y * piece.y.x)
        spot.cut *= grow
        put(name, spot.at, (if (swap) piece.y else piece.x) * grow, (if (swap) piece.x else piece.y) * grow)
    }

    private fun pieceFor(dirs: List<Point>): Joined? {
        fun turns(angle: Double) = angle > 35 && angle < 145
        fun along(a: Point, b: Point): Point {
            val length = distance(a, b)
            return Point((a.x - b.x) / length, (a.y - b.y) / length)
        }
        if (dirs.size == 1) return Joined("end", dirs[0], Point(-dirs[0].y, dirs[0].x))

        var best = 0 to 1
        for (i in dirs.indices) for (j in i + 1..<dirs.size) {
            if (degrees(dirs[i], dirs[j]) > degrees(dirs[best.first], dirs[best.second])) best = i to j
        }
        val a = dirs[best.first]
        val b = dirs[best.second]
        val rest = dirs.filterIndexed { i, _ -> i != best.first && i != best.second }
        val angle = degrees(a, b)
        if (dirs.size == 2) return when {
            angle > 165 -> null
            turns(angle) -> Joined("corner", a, b)
            else -> Joined("knot", RIGHT, DOWN)
        }
        if (angle > 155) {
            val x = along(a, b)
            if (rest.size == 1 && turns(degrees(x, rest[0]))) return Joined("tee", x, rest[0])
            if (rest.size == 2 && degrees(rest[0], rest[1]) > 155 && turns(degrees(x, rest[0])))
                return Joined("cross", x, along(rest[0], rest[1]))
        }
        return Joined("knot", RIGHT, DOWN)
    }

    private fun MutableList<LinePiece>.addSegment(segment: Segment) {
        val dir = segment.dir
        val length = segment.length
        val across = Point(-dir.y, dir.x)
        fun on(t: Double) = segment.from + dir * t

        val tips = segment.ends.map { it.ring != null || it.spot!!.tip }.toBooleanArray()
        val edge = segment.ends.mapIndexed { i, e -> e.ring ?: if (tips[i]) 0.0 else e.spot!!.cut }.toDoubleArray()
        fun tipSpace() = max(0.0, length - edge[0] - edge[1]) / max(1, tips.count { it })
        if (tipSpace() < END_REACH * scale * 0.45) segment.ends.forEachIndexed { i, e ->
            if (e.ring == null) return@forEachIndexed
            tips[i] = false
            edge[i] = max(0.0, e.ring - 3 * scale)
        }
        val tip = min(END_REACH * scale, tipSpace())
        val squeeze = tip / END_REACH / scale
        val cut = DoubleArray(2) { edge[it] + if (tips[it]) tip else 0.0 }
        for (i in 0..1) {
            if (!tips[i] || tip < 1) continue
            val from = on(if (i == 1) length - edge[1] else edge[0])
            val pick = chance(from)
            put("end_${if (pick > 0.5) 2 else 1}", from, dir * (if (i == 1) -squeeze else squeeze), across * sideFor(pick))
        }

        val left = length - cut[0] - cut[1]
        if (left < 0.1) return
        val size = if (left > 24 * scale) 32 else if (left > 12 * scale) 16 else 8
        val kinds = STRAIGHTS.getValue(size)
        val count = max(1, round(left / size / scale))
        val part = left / count
        val stretch = part / size / scale
        var last = -1
        for (i in 0..<count) {
            val from = on(cut[0] + i * part)
            val pick = chance(from)
            var kind = floor(pick * kinds).toInt()
            if (kind == last) kind = (kind + 1) % kinds
            last = kind
            put("straight${size}_${kind + 1}", from, dir * stretch, across * sideFor(pick))
        }
    }

    private fun sideFor(pick: Double) = if (pick * 8 % 1 > 0.5) 1.0 else -1.0

    private fun chance(at: Point): Double {
        val spot = area.toImage(at)
        val v = sin(round(spot.x * 5000) * 12.9898 + round(spot.y * 5000) * 78.233) * 43758.5453
        return v - floor(v)
    }

    companion object {
        private const val STROKE = 4.5
        private const val END_REACH = 20
        private const val PIXELS_PER_UNIT = 4.0
        private val RIGHT = Point(1.0, 0.0)
        private val DOWN = Point(0.0, 1.0)

        private val REACH = mapOf("corner" to 16, "bend" to 8, "tee" to 8, "cross" to 8)
        private val STRAIGHTS = mapOf(32 to 4, 16 to 3, 8 to 2)

        private val RINGS = mapOf("base" to (0.94 to 0.88), "tangent" to (0.93 to 0.88), "milestone" to (0.79 to 0.76))

        private val STARTS = mapOf(
            "corner" to Point(-6.0, -6.0), "bend" to Point(-6.0, -6.0), "knot" to Point(-6.0, -6.0),
            "tee" to Point(-9.0, -9.0), "cross" to Point(-9.0, -9.0), "end" to Point(-4.0, -8.0),
            "straight32" to Point(-1.0, -8.0), "straight16" to Point(-1.0, -8.0), "straight8" to Point(-1.0, -8.0),
        )

        private fun distance(a: Point, b: Point) = hypot(a.x - b.x, a.y - b.y)
        private fun degrees(a: Point, b: Point) = Math.toDegrees(acos((a.x * b.x + a.y * b.y).coerceIn(-1.0, 1.0)))

        private fun round(v: Double) = floor(v + 0.5).toInt() // yeah

        fun pictureOf(piece: LinePiece, look: String, layer: PageLayer, glyphs: Glyphs): Picture? {
            val mirrored = piece.x.x * piece.y.y - piece.x.y * piece.y.x < 0
            val glyph = glyphs["line/$look/${piece.name}${if (mirrored) "/mirrored" else ""}"] ?: return null
            val start = STARTS.getValue(piece.name.substringBefore('_'))
            val pad = 2 * Glyphs.PAD
            val middle = Point(
                start.x + (glyph.width - pad) / PIXELS_PER_UNIT / 2,
                start.y + (glyph.height - pad) / PIXELS_PER_UNIT / 2,
            )
            val down = piece.y * (glyph.height / PIXELS_PER_UNIT)
            return Picture(
                glyph, layer, piece.at + piece.x * middle.x + piece.y * middle.y,
                piece.x * (glyph.width / PIXELS_PER_UNIT), if (mirrored) -down else down,
            )
        }
    }
}

private operator fun Point.plus(other: Point) = Point(x + other.x, y + other.y)
private operator fun Point.times(by: Double) = Point(x * by, y * by)
private operator fun Point.unaryMinus() = Point(-x, -y)

package app.learnvault.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.max

/** Reads the golden files made by tests/golden/gen_golden.mjs (they hold the output of the ORIGINAL JavaScript). */
object Golden {
    private fun file(name: String): File {
        val tries = listOf("../tests/golden/$name", "tests/golden/$name", "../../tests/golden/$name")
        for (t in tries) { val f = File(t); if (f.exists()) return f }
        throw IllegalStateException("golden file not found: $name (working dir ${File(".").absolutePath})")
    }

    fun obj(name: String): JSONObject = JSONObject(file(name).readText(Charsets.UTF_8))

    fun near(a: Double, b: Double): Boolean = abs(a - b) <= 1e-9 * max(1.0, abs(b))

    fun strings(a: JSONArray): List<String> = (0 until a.length()).map { a.getString(it) }
    fun doubles(a: JSONArray): List<Double> = (0 until a.length()).map { a.getDouble(it) }
}

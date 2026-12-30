package org.nathalaunch.launcher

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.*

/** A small, bounded expression grammar. Search text is never evaluated as code. */
object Calculator {
    fun evaluate(query: String): String? {
        if (query.length !in 2..240 || query.none { it in "+-*/^%()<>!=×÷−&|" }) return null
        return try {
            val reader = Reader(query.lowercase().replace('×', '*').replace('÷', '/').replace('−', '-'))
            val result = reader.read()
            require(reader.end())
            when (result) {
                is Boolean -> result.toString()
                is Double -> BigDecimal.valueOf(result).round(MathContext(12))
                    .stripTrailingZeros().let { if (abs(it.scale()) > 18) it.toString() else it.toPlainString() }
                else -> null
            }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    private val operators = linkedMapOf(
        "||" to 1, "&&" to 2, "==" to 3, "!=" to 3, ">=" to 3, "<=" to 3,
        ">" to 3, "<" to 3, "+" to 4, "-" to 4, "*" to 5, "/" to 5, "%" to 5, "^" to 7,
    )
    private val number = Regex("(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:e[+-]?[0-9]+)?")
    private val name = Regex("[a-zπ]+[0-9]*")

    private fun Any.numeric() = this as? Double ?: throw IllegalArgumentException()
    private fun Any.logical() = this as? Boolean ?: throw IllegalArgumentException()
    private fun Double.checked() = also { require(isFinite()) }

    private class Reader(private val input: String) {
        private var at = 0
        private fun skip() { while (input.getOrNull(at)?.isWhitespace() == true) at++ }
        fun end(): Boolean { skip(); return at == input.length }
        private fun take(token: String): Boolean {
            skip()
            if (!input.startsWith(token, at)) return false
            at += token.length
            return true
        }

        fun read(min: Int = 0, depth: Int = 0): Any {
            require(depth < 36)
            var left = when {
                take("-") -> -read(6, depth + 1).numeric()
                take("+") -> read(6, depth + 1).numeric()
                take("!") -> !read(6, depth + 1).logical()
                take("(") -> read(0, depth + 1).also { require(take(")")) }
                else -> literal(depth)
            }
            while (!end()) {
                val explicit = operators.keys.firstOrNull { input.startsWith(it, at) }
                val op = explicit ?: if (input[at] == '(' || input[at].isLetter()) "*" else break
                val priority = operators.getValue(op)
                if (priority < min) break
                if (explicit != null) at += op.length
                val right = read(if (op == "^") priority else priority + 1, depth + 1)
                left = when (op) {
                    "&&" -> left.logical() and right.logical()
                    "||" -> left.logical() or right.logical()
                    "==" -> left == right
                    "!=" -> left != right
                    ">" -> left.numeric() > right.numeric()
                    "<" -> left.numeric() < right.numeric()
                    ">=" -> left.numeric() >= right.numeric()
                    "<=" -> left.numeric() <= right.numeric()
                    else -> calculate(op, left.numeric(), right.numeric()).checked()
                }
            }
            return left
        }

        private fun literal(depth: Int): Any {
            number.matchAt(input, at)?.let {
                at += it.value.length
                return it.value.toDouble().checked()
            }
            val key = requireNotNull(name.matchAt(input, at)).value
            at += key.length
            when (key) {
                "pi", "π" -> return PI
                "e" -> return E
                "true" -> return true
                "false" -> return false
            }
            require(take("("))
            val args = mutableListOf<Double>()
            if (!take(")")) {
                do { args.add(read(0, depth + 1).numeric()) } while (take(","))
                require(take(")"))
            }
            return function(key, args).checked()
        }
    }

    private fun calculate(op: String, a: Double, b: Double) = when (op) {
        "+" -> a + b
        "-" -> a - b
        "*" -> a * b
        "/" -> a / b
        "%" -> a % b
        "^" -> a.pow(b)
        else -> throw IllegalArgumentException()
    }

    private fun function(key: String, args: List<Double>): Double {
        when (key) {
            "min" -> return requireNotNull(args.minOrNull())
            "max" -> return requireNotNull(args.maxOrNull())
            "random" -> { require(args.isEmpty()); return Math.random() }
            "round" -> {
                require(args.size in 1..2)
                val digits = args.getOrNull(1) ?: 0.0
                require(digits in -12.0..12.0 && digits % 1 == 0.0)
                return BigDecimal.valueOf(args.first()).setScale(digits.toInt(), RoundingMode.HALF_UP).toDouble()
            }
        }
        val n = requireNotNull(args.singleOrNull())
        return when (key) {
            "abs" -> abs(n)
            "sqrt" -> sqrt(n)
            "log", "ln" -> ln(n)
            "log10" -> log10(n)
            "floor" -> floor(n)
            "ceil", "ceiling" -> ceil(n)
            "sin" -> sin(n)
            "cos" -> cos(n)
            "tan" -> tan(n)
            "asin" -> Math.toDegrees(asin(n))
            "acos" -> Math.toDegrees(acos(n))
            "atan" -> Math.toDegrees(atan(n))
            "rad" -> Math.toRadians(n)
            "deg" -> Math.toDegrees(n)
            "fact" -> {
                require(n in 0.0..170.0 && n % 1 == 0.0)
                (1..n.toInt()).fold(1.0) { result, i -> result * i }
            }
            else -> throw IllegalArgumentException()
        }
    }
}

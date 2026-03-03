package com.example.acadmate

import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.acadmate.databinding.ActivityScientificCalculatorBinding
import kotlin.math.*

class ScientificCalculatorActivity : AppCompatActivity() {

    private lateinit var binding: ActivityScientificCalculatorBinding

    private var expression = ""   // what the user sees / builds
    private var lastWasResult = false
    private var useDeg = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityScientificCalculatorBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.ivBack.setOnClickListener { finish() }

        // DEG / RAD toggle
        binding.btnDeg.setOnClickListener { useDeg = true;  highlightMode() }
        binding.btnRad.setOnClickListener { useDeg = false; highlightMode() }
        highlightMode()

        // Number buttons
        mapOf(
            binding.btn0 to "0", binding.btn1 to "1", binding.btn2 to "2",
            binding.btn3 to "3", binding.btn4 to "4", binding.btn5 to "5",
            binding.btn6 to "6", binding.btn7 to "7", binding.btn8 to "8",
            binding.btn9 to "9", binding.btnDot to "."
        ).forEach { (tv, ch) -> tv.setOnClickListener { appendChar(ch) } }

        // Operators
        binding.btnAdd.setOnClickListener { appendChar("+") }
        binding.btnSub.setOnClickListener { appendChar("-") }
        binding.btnMul.setOnClickListener { appendChar("×") }
        binding.btnDiv.setOnClickListener { appendChar("÷") }
        binding.btnPow.setOnClickListener { appendChar("^") }
        binding.btnPct.setOnClickListener { appendChar("%") }
        binding.btnBrO.setOnClickListener { appendChar("(") }
        binding.btnBrC.setOnClickListener { appendChar(")") }

        // Scientific functions (append with opening bracket)
        binding.btnSin.setOnClickListener  { appendFunc("sin(") }
        binding.btnCos.setOnClickListener  { appendFunc("cos(") }
        binding.btnTan.setOnClickListener  { appendFunc("tan(") }
        binding.btnLog.setOnClickListener  { appendFunc("log(") }
        binding.btnLn.setOnClickListener   { appendFunc("ln(") }
        binding.btnSqrt.setOnClickListener { appendFunc("√(") }

        // Constants
        binding.btnPi.setOnClickListener { appendChar("π") }
        binding.btnE.setOnClickListener  { appendChar("e") }

        // Special actions
        binding.btnAc.setOnClickListener   { clearAll() }
        binding.btnBack.setOnClickListener { backspace() }
        binding.btnNeg.setOnClickListener  { toggleNeg() }
        binding.btnEq.setOnClickListener   { evaluate() }
    }

    // ──────────────────────────────────────────────────────────────────────────

    private fun appendChar(ch: String) {
        if (lastWasResult) {
            // If result was just shown and user types operator, continue; else start fresh
            if (ch in listOf("+", "-", "×", "÷", "^", "%")) {
                // keep expression as result and append operator
            } else {
                expression = ""
            }
            lastWasResult = false
        }
        expression += ch
        updateDisplay()
    }

    private fun appendFunc(func: String) {
        if (lastWasResult) { expression = ""; lastWasResult = false }
        expression += func
        updateDisplay()
    }

    private fun clearAll() {
        expression = ""
        lastWasResult = false
        binding.tvExpression.text = ""
        binding.tvResult.text = "0"
    }

    private fun backspace() {
        if (expression.isNotEmpty()) {
            expression = expression.dropLast(1)
            updateDisplay()
        }
    }

    private fun toggleNeg() {
        expression = if (expression.startsWith("-(") && expression.endsWith(")")) {
            expression.drop(2).dropLast(1)
        } else if (expression.isNotEmpty()) {
            "-(${expression})"
        } else {
            "-"
        }
        updateDisplay()
    }

    private fun evaluate() {
        if (expression.isBlank()) return
        binding.tvExpression.text = expression + " ="
        val result = try {
            val v = ExprEvaluator.eval(expression, useDeg)
            if (v.isNaN() || v.isInfinite()) "Error"
            else if (v == v.toLong().toDouble()) v.toLong().toString()
            else "%.10f".format(v).trimEnd('0').trimEnd('.')
        } catch (e: Exception) {
            "Error"
        }
        binding.tvResult.text = result
        if (result != "Error") {
            expression = result
            lastWasResult = true
        } else {
            expression = ""
        }
    }

    private fun updateDisplay() {
        binding.tvExpression.text = expression
        // Live preview
        if (expression.isNotBlank()) {
            val preview = try {
                val v = ExprEvaluator.eval(expression, useDeg)
                if (v.isNaN() || v.isInfinite()) ""
                else if (v == v.toLong().toDouble()) v.toLong().toString()
                else "%.6f".format(v).trimEnd('0').trimEnd('.')
            } catch (_: Exception) { "" }
            binding.tvResult.text = if (preview.isNotEmpty()) preview else expression
        } else {
            binding.tvResult.text = "0"
        }
    }

    private fun highlightMode() {
        val activeColor  = resources.getColor(android.R.color.white, null)
        val activeBg     = resources.getColor(R.color.primary_green, null)
        val inactiveColor = resources.getColor(R.color.text_secondary, null)
        val inactiveBg   = android.graphics.Color.TRANSPARENT
        if (useDeg) {
            binding.btnDeg.setTextColor(activeColor);  binding.btnDeg.setBackgroundColor(activeBg)
            binding.btnRad.setTextColor(inactiveColor); binding.btnRad.setBackgroundColor(inactiveBg)
        } else {
            binding.btnRad.setTextColor(activeColor);  binding.btnRad.setBackgroundColor(activeBg)
            binding.btnDeg.setTextColor(inactiveColor); binding.btnDeg.setBackgroundColor(inactiveBg)
        }
    }
}

// ─── Expression Evaluator ────────────────────────────────────────────────────

object ExprEvaluator {

    private var pos    = 0
    private var expr   = ""
    private var isDeg  = true

    @Synchronized
    fun eval(expression: String, deg: Boolean = true): Double {
        isDeg = deg
        pos   = 0
        expr  = expression
            .trim()
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
        return parseExpr()
    }

    // expr → term (('+' | '-') term)*
    private fun parseExpr(): Double {
        var result = parseTerm()
        skipSpaces()
        while (pos < expr.length) {
            when (expr[pos]) {
                '+' -> { pos++; result += parseTerm() }
                '-' -> { pos++; result -= parseTerm() }
                else -> break
            }
            skipSpaces()
        }
        return result
    }

    // term → power (('*' | '/' | '%') power)*
    private fun parseTerm(): Double {
        var result = parsePower()
        skipSpaces()
        while (pos < expr.length) {
            when (expr[pos]) {
                '*' -> { pos++; result *= parsePower() }
                '/' -> { pos++; val d = parsePower(); result = if (d == 0.0) Double.NaN else result / d }
                '%' -> { pos++; result /= 100.0 }
                else -> break
            }
            skipSpaces()
        }
        return result
    }

    // power → unary ('^' unary)?
    private fun parsePower(): Double {
        val base = parseUnary()
        skipSpaces()
        return if (pos < expr.length && expr[pos] == '^') {
            pos++; base.pow(parseUnary())
        } else base
    }

    private fun parseUnary(): Double {
        skipSpaces()
        if (pos < expr.length && expr[pos] == '-') { pos++; return -parsePrimary() }
        if (pos < expr.length && expr[pos] == '+') { pos++ }
        return parsePrimary()
    }

    private fun parsePrimary(): Double {
        skipSpaces()
        if (pos >= expr.length) return 0.0

        // Parentheses
        if (expr[pos] == '(') {
            pos++
            val result = parseExpr()
            skipSpaces()
            if (pos < expr.length && expr[pos] == ')') pos++
            return result
        }

        val rem = expr.substring(pos)

        // Functions (try longest match first)
        for (f in listOf("asin", "acos", "atan", "sin", "cos", "tan", "sqrt", "√", "log", "ln", "abs", "exp")) {
            if (rem.startsWith(f)) {
                pos += f.length
                skipSpaces()
                val arg = if (pos < expr.length && expr[pos] == '(') {
                    pos++
                    val a = parseExpr()
                    skipSpaces()
                    if (pos < expr.length && expr[pos] == ')') pos++
                    a
                } else parsePrimary()
                return applyFunc(f, arg)
            }
        }

        // Constants — π
        if (rem.startsWith("π")) { pos++; return PI }

        // Constant e (only if not part of a word like "exp")
        if (rem.startsWith("e") && (rem.length == 1 || !rem[1].isLetter())) { pos++; return E }

        // Number
        val start = pos
        if (pos < expr.length && expr[pos] == '.') pos++  // allow ".5"
        while (pos < expr.length && (expr[pos].isDigit() || expr[pos] == '.')) pos++
        if (pos == start) throw Exception("Unexpected: ${rem.firstOrNull()}")
        return expr.substring(start, pos).toDouble()
    }

    private fun applyFunc(f: String, arg: Double): Double {
        val rad = if (isDeg && f in listOf("sin", "cos", "tan")) Math.toRadians(arg) else arg
        return when (f) {
            "sin"  -> sin(rad)
            "cos"  -> cos(rad)
            "tan"  -> tan(rad)
            "asin" -> if (isDeg) Math.toDegrees(asin(arg)) else asin(arg)
            "acos" -> if (isDeg) Math.toDegrees(acos(arg)) else acos(arg)
            "atan" -> if (isDeg) Math.toDegrees(atan(arg)) else atan(arg)
            "sqrt", "√" -> sqrt(arg)
            "log"  -> log10(arg)
            "ln"   -> ln(arg)
            "abs"  -> abs(arg)
            "exp"  -> exp(arg)
            else   -> arg
        }
    }

    private fun skipSpaces() { while (pos < expr.length && expr[pos] == ' ') pos++ }
}

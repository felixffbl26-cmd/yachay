package com.yachay.app.text

/**
 * Convierte el LaTeX que escribe la IA en texto con símbolos matemáticos de Unicode:
 * `\frac{a}{b}` → (a)/(b), `x^2` → x², `\alpha` → α, `\sqrt{x}` → √(x), `\int_0^1` → ∫₀¹.
 *
 * No es un motor de LaTeX completo (no apila fracciones ni dibuja matrices): cubre lo que aparece en
 * apuntes de clase y se lee bien en la pantalla, en un PDF, en Word y en WhatsApp.
 */
object Latex {
    private val SYMBOLS =
        mapOf(
            "alpha" to "α", "beta" to "β", "gamma" to "γ", "delta" to "δ", "epsilon" to "ε", "varepsilon" to "ε",
            "zeta" to "ζ", "eta" to "η", "theta" to "θ", "vartheta" to "ϑ", "iota" to "ι", "kappa" to "κ",
            "lambda" to "λ", "mu" to "μ", "nu" to "ν", "xi" to "ξ", "pi" to "π", "rho" to "ρ", "sigma" to "σ",
            "tau" to "τ", "upsilon" to "υ", "phi" to "φ", "varphi" to "φ", "chi" to "χ", "psi" to "ψ", "omega" to "ω",
            "Gamma" to "Γ", "Delta" to "Δ", "Theta" to "Θ", "Lambda" to "Λ", "Xi" to "Ξ", "Pi" to "Π",
            "Sigma" to "Σ", "Phi" to "Φ", "Psi" to "Ψ", "Omega" to "Ω",
            "times" to "×", "cdot" to "·", "div" to "÷", "pm" to "±", "mp" to "∓", "leq" to "≤", "le" to "≤",
            "geq" to "≥", "ge" to "≥", "neq" to "≠", "ne" to "≠", "approx" to "≈", "equiv" to "≡", "sim" to "∼",
            "propto" to "∝", "infty" to "∞", "partial" to "∂", "nabla" to "∇", "int" to "∫", "iint" to "∬",
            "oint" to "∮", "sum" to "Σ", "prod" to "Π", "to" to "→", "rightarrow" to "→", "leftarrow" to "←",
            "Rightarrow" to "⇒", "Leftarrow" to "⇐", "Leftrightarrow" to "⇔", "iff" to "⇔", "implies" to "⇒",
            "in" to "∈", "notin" to "∉", "subset" to "⊂", "subseteq" to "⊆", "cup" to "∪", "cap" to "∩",
            "forall" to "∀", "exists" to "∃", "emptyset" to "∅", "angle" to "∠", "perp" to "⊥", "parallel" to "∥",
            "degree" to "°", "circ" to "°", "ldots" to "…", "cdots" to "⋯", "dots" to "…", "prime" to "′",
            "log" to "log", "ln" to "ln", "sin" to "sin", "cos" to "cos", "tan" to "tan", "lim" to "lim",
            "max" to "max", "min" to "min", "exp" to "exp", "det" to "det",
            "quad" to "  ", "qquad" to "    ", "," to " ", ";" to " ", "!" to "", " " to " ",
            "left" to "", "right" to "", "big" to "", "Big" to "", "displaystyle" to "",
            "%" to "%", "$" to "$", "{" to "{", "}" to "}", "_" to "_", "&" to "&", "#" to "#",
        )

    private const val SUP_FROM = "0123456789+-=()niax"
    private const val SUP_TO = "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ⁿⁱᵃˣ"
    private const val SUB_FROM = "0123456789+-=()aeioxnmk"
    private const val SUB_TO = "₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎ₐₑᵢₒₓₙₘₖ"

    /** Una fórmula LaTeX (sin los signos de dólar) a texto. */
    fun toUnicode(latex: String): String = Parser(latex).parseAll().replace(Regex(" {2,}"), " ").trim()

    /**
     * Reemplaza las fórmulas `$...$` y `$$...$$` de un texto por su versión en Unicode. Un "$" suelto
     * (dinero) se deja como está.
     */
    fun replaceInText(text: String): String =
        DOLLARS.replace(text) { m ->
            val body = body(m) ?: return@replace m.value
            toUnicode(body)
        }

    /**
     * $$…$$ o $…$ con algo dentro que no empiece ni termine en espacio (así "$20 y $30" no cuenta).
     * También "$ V = IR $" (con espacios, como lo escriben las IA chicas) si adentro hay un =, \, ^ o _.
     */
    val DOLLARS = Regex("""\$\$(.+?)\$\$|\$(?!\s)([^$\n]+?)(?<!\s)\$|\$\s+([^$\n]*?[=\\^_][^$\n]*?)\s+\$""")

    /** El cuerpo de una fórmula encontrada con [DOLLARS]. */
    fun body(m: MatchResult): String? = (m.groups[1] ?: m.groups[2] ?: m.groups[3])?.value

    private class Parser(private val s: String) {
        private var i = 0

        fun parseAll(): String = buildString { while (i < s.length) append(next()) }

        /** El siguiente "átomo": un comando, un grupo {…}, o un carácter. */
        private fun next(): String {
            val c = s[i]
            return when {
                c == '\\' -> command()
                c == '{' -> group()
                c == '^' -> {
                    i++
                    script(atom(), SUP_FROM, SUP_TO, "^")
                }
                c == '_' -> {
                    i++
                    script(atom(), SUB_FROM, SUB_TO, "_")
                }
                c == '}' -> {
                    i++
                    ""
                }
                else -> {
                    i++
                    c.toString()
                }
            }
        }

        /** Lo que sigue a ^ o _: un grupo entero o un solo átomo. */
        private fun atom(): String {
            if (i >= s.length) return ""
            return if (s[i] == '{') group() else next()
        }

        private fun group(): String {
            i++ // {
            val sb = StringBuilder()
            while (i < s.length && s[i] != '}') sb.append(next())
            if (i < s.length) i++ // }
            return sb.toString()
        }

        private fun command(): String {
            i++ // \
            if (i >= s.length) return ""
            val start = i
            if (s[i].isLetter()) {
                while (i < s.length && s[i].isLetter()) i++
            } else {
                i++
            }
            val name = s.substring(start, i)
            return when (name) {
                "frac", "dfrac", "tfrac" -> {
                    val num = atom()
                    val den = atom()
                    "${wrap(num)}/${wrap(den)}"
                }
                "sqrt" -> {
                    var index = ""
                    if (i < s.length && s[i] == '[') {
                        val end = s.indexOf(']', i)
                        if (end > 0) {
                            index = s.substring(i + 1, end)
                            i = end + 1
                        }
                    }
                    val body = atom()
                    val root = when (index) { "3" -> "∛"; "4" -> "∜"; "" -> "√"; else -> script(index, SUP_FROM, SUP_TO, "^") + "√" }
                    root + if (body.length == 1) body else "($body)"
                }
                "text", "mathrm", "mathbf", "mathit", "operatorname", "textbf", "mathcal", "boldsymbol" -> atom()
                "vec" -> atom() + "⃗"
                "bar", "overline" -> atom() + "̄"
                "hat" -> atom() + "̂"
                "dot" -> atom() + "̇"
                else -> {
                    val symbol = SYMBOLS[name] ?: name
                    // En LaTeX el espacio después de un comando no se ve: "\Delta H" es ΔH. Sólo
                    // para letras sueltas; "\leq 0" y "\sin x" conservan su espacio.
                    if (symbol.length == 1 && symbol[0].isLetter() && i < s.length && s[i] == ' ') i++
                    symbol
                }
            }
        }

        /** Pone paréntesis sólo si hace falta: (a+b)/(c), pero a/b. */
        private fun wrap(x: String): String =
            if (x.length <= 1 || x.all { it.isDigit() || it == '.' } || x.all { it.isLetter() }) x else "($x)"

        private fun script(
            body: String,
            from: String,
            to: String,
            fallback: String,
        ): String {
            if (body.isNotEmpty() && body.all { from.indexOf(it) >= 0 }) {
                return body.map { to[from.indexOf(it)] }.joinToString("")
            }
            return if (body.length == 1) "$fallback$body" else "$fallback($body)"
        }
    }
}

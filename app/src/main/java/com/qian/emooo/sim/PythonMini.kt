package com.qian.emooo.sim

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow

/**
 * 面向训练题的 Python 子集解释器：不依赖 JVM 外部进程，也不接触文件系统/网络。
 * 支持：变量与常用运算、print/input、if/elif/else、for/while、def/return、列表、字符串、range 等。
 * 不支持的语法会返回明确的错误信息，题目包应把考点限定在该子集内。
 */
class PythonMini {
    data class Result(val output: String, val error: String?, val steps: Int)

    fun run(code: String, stdin: String = "", timeoutMs: Long = 2000, maxSteps: Int = 400_000): Result {
        var interpreter: Interpreter? = null
        return try {
            val tokens = Lexer(code).lex()
            val program = Parser(tokens).parseProgram()
            interpreter = Interpreter(stdin, timeoutMs, maxSteps)
            val env = Env(null)
            interpreter.installBuiltins(env)
            interpreter.execBlock(program, env)
            Result(interpreter.output(), null, interpreter.steps)
        } catch (e: PyError) {
            Result("", "第 ${e.line ?: "?"} 行：${e.message}", interpreter?.steps ?: 0)
        } catch (e: Exception) {
            Result("", e.message ?: "运行错误", interpreter?.steps ?: 0)
        }
    }

    // ---------- Lexer ----------
    private enum class T { NUMBER, STRING, FSTRING, NAME, OP, NEWLINE, INDENT, DEDENT, EOF }
    private data class Tok(val t: T, val text: String, val num: Any? = null, val line: Int = 0)

    private class Lexer(private val src: String) {
        private val out = ArrayList<Tok>()
        private val indents = ArrayList<Int>().apply { add(0) }
        private var lineNo = 0

        fun lex(): List<Tok> {
            src.replace("\r\n", "\n").replace('\r', '\n').split('\n').forEach { raw ->
                lineNo++
                lexLine(raw)
            }
            if (out.isNotEmpty() && out.last().t != T.NEWLINE) out.add(Tok(T.NEWLINE, "\n", line = lineNo))
            while (indents.size > 1) {
                indents.removeAt(indents.lastIndex)
                out.add(Tok(T.DEDENT, "", line = lineNo))
            }
            out.add(Tok(T.EOF, "", line = lineNo))
            return out
        }

        private fun lexLine(raw: String) {
            val expanded = raw.replace("\t", "    ")
            var i = 0
            while (i < expanded.length && expanded[i] == ' ') i++
            val content = expanded.substring(i)
            val trimmed = content.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return
            val indent = i
            if (indent > indents.last()) {
                indents.add(indent)
                out.add(Tok(T.INDENT, "", line = lineNo))
            } else if (indent < indents.last()) {
                while (indents.size > 1 && indent < indents.last()) {
                    indents.removeAt(indents.lastIndex)
                    out.add(Tok(T.DEDENT, "", line = lineNo))
                }
                if (indent != indents.last()) throw PyError(lineNo, "缩进不一致")
            }
            var p = 0
            while (p < content.length) {
                val c = content[p]
                if (c == ' ' || c == '\t') { p++; continue }
                if (c == '#') break
                when {
                    c == '"' || c == '\'' -> {
                        val (value, next) = readString(content, p)
                        out.add(Tok(T.STRING, value, line = lineNo)); p = next
                    }
                    (c == 'f' || c == 'F') && p + 1 < content.length && (content[p + 1] == '"' || content[p + 1] == '\'') -> {
                        val (value, next) = readString(content, p + 1)
                        out.add(Tok(T.FSTRING, value, line = lineNo)); p = next
                    }
                    c.isDigit() || (c == '.' && p + 1 < content.length && content[p + 1].isDigit()) -> {
                        var q = p
                        if (content.startsWith("0x", q) || content.startsWith("0X", q)) {
                            q += 2
                            while (q < content.length && (content[q].isDigit() || content[q] in 'a'..'f' || content[q] in 'A'..'F')) q++
                            val n = content.substring(p + 2, q).toLongOrNull(16) ?: error("非法十六进制数")
                            out.add(Tok(T.NUMBER, content.substring(p, q), n, lineNo)); p = q
                        } else {
                            while (q < content.length && (content[q].isDigit() || content[q] == '.')) q++
                            if (q < content.length && (content[q] == 'e' || content[q] == 'E')) {
                                q++
                                if (q < content.length && (content[q] == '+' || content[q] == '-')) q++
                                while (q < content.length && content[q].isDigit()) q++
                            }
                            val text = content.substring(p, q)
                            val num: Any = if (text.contains('.') || text.contains('e') || text.contains('E')) {
                                text.toDoubleOrNull() ?: error("非法数字 $text")
                            } else {
                                text.toLongOrNull() ?: error("非法数字 $text")
                            }
                            out.add(Tok(T.NUMBER, text, num, lineNo)); p = q
                        }
                    }
                    c.isLetter() || c == '_' -> {
                        var q = p + 1
                        while (q < content.length && (content[q].isLetterOrDigit() || content[q] == '_')) q++
                        out.add(Tok(T.NAME, content.substring(p, q), line = lineNo)); p = q
                    }
                    else -> {
                        val three = content.substring(p, minOf(p + 3, content.length))
                        val two = content.substring(p, minOf(p + 2, content.length))
                        val op = when {
                            three == "//=" || three == "**=" -> three
                            two in setOf("==", "!=", "<=", ">=", "//", "**", "+=", "-=", "*=", "/=", "%=", "->") -> two
                            c in "+-*/%<>=!:,.[](){}.|&" -> c.toString()
                            else -> error("不支持的字符：$c")
                        }
                        out.add(Tok(T.OP, op, line = lineNo)); p += op.length
                    }
                }
            }
            out.add(Tok(T.NEWLINE, "\n", line = lineNo))
        }

        private fun readString(s: String, start: Int): Pair<String, Int> {
            val quote = s[start]
            if (start + 2 < s.length && s[start + 1] == quote && s[start + 2] == quote) {
                throw PyError(lineNo, "暂不支持三引号字符串")
            }
            val sb = StringBuilder()
            var i = start + 1
            while (i < s.length) {
                val c = s[i]
                if (c == quote) return sb.toString() to i + 1
                if (c == '\\') {
                    if (i + 1 >= s.length) throw PyError(lineNo, "字符串未结束")
                    val n = s[i + 1]
                    sb.append(when (n) {
                        'n' -> '\n'; 't' -> '\t'; 'r' -> '\r'; '\\' -> '\\'; '\'' -> '\''; '"' -> '"'
                        else -> n
                    })
                    i += 2
                } else {
                    sb.append(c); i++
                }
            }
            throw PyError(lineNo, "字符串未结束")
        }
    }

    // ---------- AST ----------
    private sealed interface Expr
    private data class NumLit(val value: Any) : Expr
    private data class StrLit(val value: String) : Expr
    private data class FStrLit(val raw: String) : Expr
    private data class Name(val name: String) : Expr
    private data class BoolLit(val value: Boolean) : Expr
    private data class NoneLit(val v: Int = 0) : Expr
    private data class ListLit(val items: List<Expr>) : Expr
    private data class TupleLit(val items: List<Expr>) : Expr
    private data class Unary(val op: String, val e: Expr) : Expr
    private data class Binary(val op: String, val a: Expr, val b: Expr) : Expr
    private data class Compare(val ops: List<String>, val operands: List<Expr>) : Expr
    private data class BoolOp(val op: String, val a: Expr, val b: Expr) : Expr
    private data class Call(val callee: Expr, val args: List<Expr>, val kwargs: Map<String, Expr>) : Expr
    private data class Index(val obj: Expr, val index: Expr) : Expr
    private data class Member(val obj: Expr, val name: String) : Expr

    private sealed interface Stmt
    private data class ExprStmt(val e: Expr, val line: Int) : Stmt
    private data class AssignStmt(val target: Expr, val op: String, val value: Expr, val line: Int) : Stmt
    private data class IfStmt(val cond: Expr, val body: List<Stmt>, val orelse: List<Stmt>, val line: Int) : Stmt
    private data class WhileStmt(val cond: Expr, val body: List<Stmt>, val line: Int) : Stmt
    private data class ForStmt(val target: Expr, val iterable: Expr, val body: List<Stmt>, val line: Int) : Stmt
    private data class DefStmt(val name: String, val params: List<String>, val body: List<Stmt>, val line: Int) : Stmt
    private data class ReturnStmt(val value: Expr?, val line: Int) : Stmt
    private data class PassStmt(val line: Int) : Stmt
    private data class BreakStmt(val line: Int) : Stmt
    private data class ContinueStmt(val line: Int) : Stmt

    private class PyError(val line: Int?, message: String) : Exception(message)

    // ---------- Parser ----------
    private class Parser(private val toks: List<Tok>) {
        private var pos = 0
        private var currentLine = 0

        fun parseProgram(): List<Stmt> {
            val out = ArrayList<Stmt>()
            skipNewlines()
            while (!at(T.EOF)) {
                out.add(parseStmt())
                skipNewlines()
            }
            return out
        }

        fun parseStandaloneExpr(): Expr {
            skipNewlines()
            val e = parseExpr()
            skipNewlines()
            if (!at(T.EOF)) throw PyError(currentLine, "表达式解析失败：${peek().text}")
            return e
        }

        private fun peek(): Tok = toks[pos]
        private fun at(t: T): Boolean = peek().t == t
        private fun atOp(s: String): Boolean = peek().t == T.OP && peek().text == s
        private fun match(t: T): Boolean { if (at(t)) { pos++; return true }; return false }
        private fun matchOp(s: String): Boolean { if (atOp(s)) { pos++; return true }; return false }
        private fun expect(t: T, what: String = t.name): Tok {
            if (!at(t)) throw PyError(currentLine, "期望 $what，遇到 ${peek().text.ifEmpty { peek().t.name }}")
            return toks[pos++]
        }
        private fun expectOp(s: String): Tok {
            if (!atOp(s)) throw PyError(currentLine, "期望 “$s”，遇到 ${peek().text.ifEmpty { peek().t.name }}")
            return toks[pos++]
        }
        private fun skipNewlines() { while (at(T.NEWLINE)) pos++ }

        private fun parseStmt(): Stmt {
            skipNewlines()
            val tok = peek()
            currentLine = tok.line
            if (tok.t == T.NAME) {
                when (tok.text) {
                    "if" -> return parseIf()
                    "while" -> return parseWhile()
                    "for" -> return parseFor()
                    "def" -> return parseDef()
                    "return" -> {
                        pos++
                        val v = if (at(T.NEWLINE) || at(T.EOF)) null else parseExpr()
                        if (at(T.NEWLINE)) pos++
                        return ReturnStmt(v, tok.line)
                    }
                    "pass" -> { pos++; if (at(T.NEWLINE)) pos++; return PassStmt(tok.line) }
                    "break" -> { pos++; if (at(T.NEWLINE)) pos++; return BreakStmt(tok.line) }
                    "continue" -> { pos++; if (at(T.NEWLINE)) pos++; return ContinueStmt(tok.line) }
                    "import", "from", "try", "except", "finally", "with", "class", "lambda", "yield", "global", "nonlocal", "assert", "raise", "del" -> {
                        throw PyError(tok.line, "当前 Python 训练环境不支持 ${tok.text}")
                    }
                }
            }
            val stmt = parseSimple()
            if (at(T.NEWLINE)) pos++
            else if (!at(T.EOF) && !at(T.DEDENT)) throw PyError(tok.line, "多余的符号：${peek().text.ifEmpty { peek().t.name }}")
            return stmt
        }

        private fun parseSimple(): Stmt {
            val line = peek().line
            val first = parseExpr()
            val op = peek()
            if (op.t == T.OP && op.text in setOf("=", "+=", "-=", "*=", "/=", "%=", "//=", "**=")) {
                pos++
                val rhs = parseExpr()
                return AssignStmt(first, op.text, rhs, line)
            }
            return ExprStmt(first, line)
        }

        private fun parseBlock(): List<Stmt> {
            expectOp(":")
            if (at(T.NEWLINE)) {
                pos++
                skipNewlines()
                expect(T.INDENT, "缩进代码块")
                val out = ArrayList<Stmt>()
                skipNewlines()
                while (!at(T.DEDENT) && !at(T.EOF)) {
                    out.add(parseStmt())
                    skipNewlines()
                }
                if (at(T.DEDENT)) pos++
                if (out.isEmpty()) throw PyError(currentLine, "代码块不能为空")
                return out
            }
            return listOf(parseSimple())
        }

        private fun parseIf(): Stmt {
            val line = peek().line; pos++
            val cond = parseExpr()
            val body = parseBlock()
            var elseBody: List<Stmt> = emptyList()
            // 在 DEDENT 之后，elif/else 紧跟在下一行
            var look = pos
            while (look < toks.size && toks[look].t == T.NEWLINE) look++
            if (look < toks.size && toks[look].t == T.NAME && toks[look].text == "elif") {
                pos = look
                elseBody = listOf(parseIf())
            } else if (look < toks.size && toks[look].t == T.NAME && toks[look].text == "else") {
                pos = look + 1
                elseBody = parseBlock()
            }
            return IfStmt(cond, body, elseBody, line)
        }

        private fun parseWhile(): Stmt {
            val line = peek().line; pos++
            val cond = parseExpr()
            val body = parseBlock()
            return WhileStmt(cond, body, line)
        }

        private fun parseFor(): Stmt {
            val line = peek().line; pos++
            val target = parseSingleTarget()
            if (!(at(T.NAME) && peek().text == "in")) throw PyError(line, "for 语句需要 in")
            pos++
            val iterable = parseExpr()
            val body = parseBlock()
            return ForStmt(target, iterable, body, line)
        }

        private fun parseSingleTarget(): Expr {
            val first = parsePostfix()
            if (!matchOp(",")) return first
            val items = ArrayList<Expr>(); items.add(first)
            while (true) {
                items.add(parsePostfix())
                if (!matchOp(",")) break
            }
            return TupleLit(items)
        }

        private fun parseDef(): Stmt {
            val line = peek().line; pos++
            val name = expect(T.NAME, "函数名").text
            expectOp("(")
            val params = ArrayList<String>()
            if (!atOp(")")) {
                while (true) {
                    params.add(expect(T.NAME, "参数名").text)
                    if (!matchOp(",")) break
                }
            }
            expectOp(")")
            val body = parseBlock()
            return DefStmt(name, params, body, line)
        }

        // 表达式：逗号构建元组
        private fun parseExpr(): Expr {
            val first = parseOr()
            if (!matchOp(",")) return first
            val items = ArrayList<Expr>(); items.add(first)
            while (true) {
                if (at(T.NEWLINE) || at(T.EOF) || atOp(")") || atOp("]") || atOp("}") || atOp(":") || atOp("=")) break
                items.add(parseOr())
                if (!matchOp(",")) break
            }
            return TupleLit(items)
        }

        private fun parseOr(): Expr {
            var left = parseAnd()
            while (at(T.NAME) && peek().text == "or") { pos++; left = BoolOp("or", left, parseAnd()) }
            return left
        }
        private fun parseAnd(): Expr {
            var left = parseNot()
            while (at(T.NAME) && peek().text == "and") { pos++; left = BoolOp("and", left, parseNot()) }
            return left
        }
        private fun parseNot(): Expr {
            if (at(T.NAME) && peek().text == "not") { pos++; return Unary("not", parseNot()) }
            return parseCompare()
        }
        private fun parseCompare(): Expr {
            val operands = ArrayList<Expr>(); val ops = ArrayList<String>()
            operands.add(parseAdd())
            while (true) {
                val op = when {
                    atOp("==") || atOp("!=") || atOp("<") || atOp(">") || atOp("<=") || atOp(">=") -> peek().text
                    at(T.NAME) && peek().text == "in" -> "in"
                    at(T.NAME) && peek().text == "not" && pos + 1 < toks.size && toks[pos + 1].text == "in" -> "not in"
                    else -> null
                } ?: break
                if (op == "not in") { pos += 2 } else pos++
                ops.add(op); operands.add(parseAdd())
            }
            return if (ops.isEmpty()) operands[0] else Compare(ops, operands)
        }
        private fun parseAdd(): Expr {
            var left = parseMul()
            while (atOp("+") || atOp("-")) { val op = peek().text; pos++; left = Binary(op, left, parseMul()) }
            return left
        }
        private fun parseMul(): Expr {
            var left = parseUnary()
            while (atOp("*") || atOp("/") || atOp("//") || atOp("%")) {
                val op = peek().text; pos++; left = Binary(op, left, parseUnary())
            }
            return left
        }
        private fun parseUnary(): Expr {
            if (atOp("+") || atOp("-")) { val op = peek().text; pos++; return Unary(op, parseUnary()) }
            return parsePower()
        }
        private fun parsePower(): Expr {
            val base = parsePostfix()
            if (matchOp("**")) return Binary("**", base, parseUnary())
            return base
        }
        private fun parsePostfix(): Expr {
            var e = parsePrimary()
            while (true) {
                when {
                    matchOp("(") -> {
                        val args = ArrayList<Expr>(); val kwargs = LinkedHashMap<String, Expr>()
                        if (!atOp(")")) {
                            while (true) {
                                if (at(T.NAME) && pos + 1 < toks.size && toks[pos + 1].t == T.OP && toks[pos + 1].text == "=") {
                                    val k = toks[pos].text; pos += 2
                                    kwargs[k] = parseOr()
                                } else {
                                    args.add(parseOr())
                                }
                                if (!matchOp(",")) break
                            }
                        }
                        expectOp(")")
                        e = Call(e, args, kwargs)
                    }
                    matchOp("[") -> { val idx = parseExpr(); expectOp("]"); e = Index(e, idx) }
                    matchOp(".") -> { e = Member(e, expect(T.NAME, "属性名").text) }
                    else -> return e
                }
            }
        }
        private fun parsePrimary(): Expr {
            val tok = peek()
            return when {
                tok.t == T.NUMBER -> { pos++; NumLit(tok.num!!) }
                tok.t == T.STRING -> { pos++; StrLit(tok.text) }
                tok.t == T.FSTRING -> { pos++; FStrLit(tok.text) }
                tok.t == T.NAME -> {
                    pos++
                    when (tok.text) {
                        "True" -> BoolLit(true)
                        "False" -> BoolLit(false)
                        "None" -> NoneLit()
                        else -> Name(tok.text)
                    }
                }
                matchOp("(") -> {
                    if (matchOp(")")) TupleLit(emptyList())
                    else {
                        val e = parseExpr()
                        expectOp(")")
                        e
                    }
                }
                matchOp("[") -> {
                    val items = ArrayList<Expr>()
                    if (!atOp("]")) {
                        while (true) {
                            items.add(parseOr())
                            if (!matchOp(",")) break
                            if (atOp("]")) break
                        }
                    }
                    expectOp("]")
                    ListLit(items)
                }
                else -> throw PyError(tok.line, "无法解析的符号：${tok.text.ifEmpty { tok.t.name }}")
            }
        }
    }

    // ---------- 运行时 ----------
    private class Env(val parent: Env?) {
        val values = HashMap<String, Any?>()
        fun get(name: String): Any? {
            if (values.containsKey(name)) return values[name]
            if (parent != null) return parent.get(name)
            throw PyError(null, "名称未定义：$name")
        }
        fun define(name: String, v: Any?) { values[name] = v }
        fun contains(name: String): Boolean = values.containsKey(name) || (parent?.contains(name) ?: false)
    }

    private data class FunctionValue(val name: String, val params: List<String>, val body: List<Stmt>, val closure: Env)
    private data class Builtin(val name: String, val fn: (List<Any?>, Map<String, Any?>) -> Any?)
    private data class MemberRef(val obj: Any?, val name: String)
    private class ReturnSignal(val value: Any?) : Exception()
    private object BreakSignal : Exception()
    private object ContinueSignal : Exception()

    private class Interpreter(
        private val stdin: String,
        private val timeoutMs: Long,
        private val maxSteps: Int,
    ) {
        private val out = StringBuilder()
        private val inputLines = if (stdin.isEmpty()) emptyList() else stdin.replace("\r\n", "\n").split('\n')
        private var inputPos = 0
        private val startNanos = System.nanoTime()
        var steps = 0
            private set

        fun output(): String = out.toString()

        private fun tick(line: Int? = null) {
            steps++
            if (steps > maxSteps) throw PyError(line, "运行步骤超过上限 $maxSteps，可能是死循环")
            if (steps % 2000 == 0 && (System.nanoTime() - startNanos) / 1_000_000 > timeoutMs) {
                throw PyError(line, "运行超时（${timeoutMs}ms）")
            }
        }

        fun execBlock(block: List<Stmt>, env: Env) {
            for (s in block) exec(s, env)
        }

        private fun exec(s: Stmt, env: Env) {
            tick()
            when (s) {
                is ExprStmt -> eval(s.e, env)
                is AssignStmt -> {
                    val value = eval(s.value, env)
                    if (s.op == "=") setTarget(s.target, value, env)
                    else {
                        val old = eval(s.target, env)
                        val op = s.op.removeSuffix("=")
                        setTarget(s.target, binary(op, old, value, s.line), env)
                    }
                }
                is IfStmt -> {
                    if (truthy(eval(s.cond, env))) execBlock(s.body, env) else execBlock(s.orelse, env)
                }
                is WhileStmt -> {
                    var guard = 0
                    while (truthy(eval(s.cond, env))) {
                        tick()
                        if (++guard > 200_000) throw PyError(s.line, "循环次数过多")
                        try { execBlock(s.body, env) }
                        catch (_: BreakSignal) { break }
                        catch (_: ContinueSignal) { continue }
                    }
                }
                is ForStmt -> {
                    val iterable = eval(s.iterable, env)
                    val items: List<Any?> = when (iterable) {
                        is List<*> -> iterable
                        is String -> iterable.map { it.toString() }
                        is Map<*, *> -> iterable.keys.toList()
                        else -> throw PyError(s.line, "for 需要一个可迭代对象")
                    }
                    for (item in items) {
                        tick()
                        setTarget(s.target, item, env)
                        try { execBlock(s.body, env) }
                        catch (_: BreakSignal) { break }
                        catch (_: ContinueSignal) { continue }
                    }
                }
                is DefStmt -> env.define(s.name, FunctionValue(s.name, s.params, s.body, env))
                is ReturnStmt -> throw ReturnSignal(s.value?.let { eval(it, env) })
                is PassStmt -> Unit
                is BreakStmt -> throw BreakSignal
                is ContinueStmt -> throw ContinueSignal
            }
        }

        private fun setTarget(target: Expr, value: Any?, env: Env) {
            when (target) {
                is Name -> env.define(target.name, value)
                is TupleLit -> {
                    val list = value as? List<*> ?: throw PyError(null, "无法解包赋值")
                    if (list.size != target.items.size) throw PyError(null, "解包数量不匹配")
                    target.items.forEachIndexed { i, e -> setTarget(e, list[i], env) }
                }
                is Index -> {
                    val obj = eval(target.obj, env)
                    val idx = eval(target.index, env)
                    val i = (idx as? Number)?.toInt() ?: throw PyError(null, "列表下标必须是整数")
                    if (obj is MutableList<*>) {
                        @Suppress("UNCHECKED_CAST")
                        val m = obj as MutableList<Any?>
                        if (i !in m.indices) throw PyError(null, "列表下标越界：$i")
                        m[i] = value
                    } else throw PyError(null, "该对象不支持下标赋值")
                }
                else -> throw PyError(null, "赋值目标无效")
            }
        }

        private fun eval(e: Expr, env: Env): Any? {
            tick()
            return when (e) {
                is NumLit -> e.value
                is StrLit -> e.value
                is FStrLit -> evalFString(e.raw, env)
                is BoolLit -> e.value
                is NoneLit -> null
                is Name -> env.get(e.name)
                is ListLit -> e.items.map { eval(it, env) }.toMutableList()
                is TupleLit -> e.items.map { eval(it, env) }
                is Unary -> {
                    val v = eval(e.e, env)
                    when (e.op) {
                        "-" -> when (v) { is Long -> -v; is Double -> -v; else -> throw PyError(null, "不能对非数字取负") }
                        "+" -> when (v) { is Long, is Double -> v; else -> throw PyError(null, "不能对非数字取正") }
                        "not" -> !truthy(v)
                        else -> v
                    }
                }
                is Binary -> binary(e.op, eval(e.a, env), eval(e.b, env), null)
                is BoolOp -> {
                    val a = eval(e.a, env)
                    if (e.op == "and") { if (truthy(a)) eval(e.b, env) else a }
                    else { if (truthy(a)) a else eval(e.b, env) }
                }
                is Compare -> {
                    var ok = true
                    var prev = eval(e.operands[0], env)
                    for (i in e.ops.indices) {
                        val next = eval(e.operands[i + 1], env)
                        if (!compare(e.ops[i], prev, next, null)) { ok = false; break }
                        prev = next
                    }
                    ok
                }
                is Call -> call(e, env)
                is Index -> {
                    val obj = eval(e.obj, env)
                    val idx = eval(e.index, env)
                    when (obj) {
                        is MutableList<*> -> {
                            val i = (idx as? Number)?.toInt() ?: throw PyError(null, "列表下标必须是整数")
                            if (i !in obj.indices) throw PyError(null, "列表下标越界：$i")
                            obj[i]
                        }
                        is String -> {
                            val i = (idx as? Number)?.toInt() ?: throw PyError(null, "字符串下标必须是整数")
                            val j = if (i < 0) obj.length + i else i
                            if (j !in obj.indices) throw PyError(null, "字符串下标越界：$i")
                            obj[j].toString()
                        }
                        else -> throw PyError(null, "该对象不支持下标访问")
                    }
                }
                is Member -> MemberRef(eval(e.obj, env), e.name)
            }
        }

        private fun call(e: Call, env: Env): Any? {
            val callee = eval(e.callee, env)
            val args = e.args.map { eval(it, env) }
            val kwargs = e.kwargs.mapValues { eval(it.value, env) }
            return when (callee) {
                is Builtin -> callee.fn(args, kwargs)
                is FunctionValue -> {
                    if (args.size != callee.params.size) {
                        throw PyError(null, "函数 ${callee.name} 需要 ${callee.params.size} 个参数，实际 ${args.size} 个")
                    }
                    val local = Env(callee.closure)
                    callee.params.forEachIndexed { i, p -> local.define(p, args[i]) }
                    try { execBlock(callee.body, local); null } catch (r: ReturnSignal) { r.value }
                }
                is MemberRef -> {
                    when (val obj = callee.obj) {
                        is MutableList<*> -> {
                            @Suppress("UNCHECKED_CAST")
                            val list = obj as MutableList<Any?>
                            when (callee.name) {
                                "append" -> { list.add(args.getOrNull(0)); null }
                                "pop" -> {
                                    if (list.isEmpty()) throw PyError(null, "空列表不能 pop")
                                    val i = (args.getOrNull(0) as? Number)?.toInt() ?: (list.size - 1)
                                    if (i !in list.indices) throw PyError(null, "pop 下标越界")
                                    list.removeAt(i)
                                }
                                "clear" -> { list.clear(); null }
                                else -> throw PyError(null, "列表没有方法 ${callee.name}")
                            }
                        }
                        is String -> when (callee.name) {
                            "upper" -> obj.uppercase()
                            "lower" -> obj.lowercase()
                            "strip" -> obj.trim()
                            "split" -> obj.split((args.getOrNull(0) as? String) ?: " ")
                            "replace" -> obj.replace((args.getOrNull(0) ?: "").toString(), (args.getOrNull(1) ?: "").toString())
                            else -> throw PyError(null, "字符串没有方法 ${callee.name}")
                        }
                        else -> throw PyError(null, "该对象没有方法 ${callee.name}")
                    }
                }
                else -> throw PyError(null, "不是可调用对象")
            }
        }

        private fun binary(op: String, a: Any?, b: Any?, line: Int?): Any? {
            tick(line)
            if (op == "+") {
                if (a is String || b is String) return pyStr(a) + pyStr(b)
                if (a is MutableList<*> && b is List<*>) return (a + b).toMutableList()
            }
            if (op == "*") {
                if (a is String && b is Number) return a.repeat(b.toInt().coerceAtLeast(0))
                if (b is String && a is Number) return b.repeat(a.toInt().coerceAtLeast(0))
            }
            val x = toNumber(a, line); val y = toNumber(b, line)
            val bothLong = a is Long && b is Long
            return when (op) {
                "+" -> if (bothLong) x.toLong() + y.toLong() else x + y
                "-" -> if (bothLong) x.toLong() - y.toLong() else x - y
                "*" -> if (bothLong) x.toLong() * y.toLong() else x * y
                "/" -> {
                    if (y == 0.0) throw PyError(line, "除数不能为 0")
                    x / y
                }
                "//" -> {
                    if (y == 0.0) throw PyError(line, "除数不能为 0")
                    val v = floor(x / y)
                    if (bothLong) v.toLong() else v
                }
                "%" -> {
                    if (y == 0.0) throw PyError(line, "除数不能为 0")
                    val v = x - y * floor(x / y)
                    if (bothLong) v.toLong() else v
                }
                "**" -> {
                    if (bothLong && y >= 0 && y < 64) {
                        var r = 1L; repeat(y.toInt()) { r *= x.toLong() }; r
                    } else x.toDouble().pow(y)
                }
                else -> throw PyError(line, "不支持的运算：$op")
            }
        }

        private fun compare(op: String, a: Any?, b: Any?, line: Int?): Boolean {
            return when (op) {
                "==" -> pyEquals(a, b)
                "!=" -> !pyEquals(a, b)
                "in" -> contains(b, a)
                "not in" -> !contains(b, a)
                "<", ">", "<=", ">=" -> {
                    val c = when {
                        a is String && b is String -> a.compareTo(b)
                        else -> toNumber(a, line).compareTo(toNumber(b, line))
                    }
                    when (op) { "<" -> c < 0; ">" -> c > 0; "<=" -> c <= 0; else -> c >= 0 }
                }
                else -> false
            }
        }

        private fun contains(container: Any?, item: Any?): Boolean = when (container) {
            is String -> container.contains(item?.toString() ?: "")
            is Collection<*> -> container.any { pyEquals(it, item) }
            is Map<*, *> -> container.keys.any { pyEquals(it, item) }
            else -> throw PyError(null, "该对象不支持 in 运算")
        }

        private fun evalFString(raw: String, env: Env): String {
            val sb = StringBuilder()
            var i = 0
            while (i < raw.length) {
                val c = raw[i]
                if (c == '{' && i + 1 < raw.length && raw[i + 1] == '{') { sb.append('{'); i += 2; continue }
                if (c == '}' && i + 1 < raw.length && raw[i + 1] == '}') { sb.append('}'); i += 2; continue }
                if (c == '{') {
                    var depth = 1; var j = i + 1
                    while (j < raw.length && depth > 0) {
                        if (raw[j] == '{') depth++
                        if (raw[j] == '}') depth--
                        j++
                    }
                    if (depth != 0) throw PyError(null, "f-string 的大括号未闭合")
                    val inner = raw.substring(i + 1, j - 1)
                    var exprPart = inner; var fmt: String? = null
                    // 找到顶层冒号（忽略字符串里的冒号）
                    var inQuote: Char? = null
                    for (k in inner.indices) {
                        val ch = inner[k]
                        if (inQuote != null) { if (ch == inQuote && inner.getOrNull(k - 1) != '\\') inQuote = null }
                        else if (ch == '\'' || ch == '"') inQuote = ch
                        else if (ch == ':') { exprPart = inner.substring(0, k); fmt = inner.substring(k + 1); break }
                    }
                    val value = eval(Parser(Lexer(exprPart).lex()).parseStandaloneExpr(), env)
                    sb.append(formatFStringValue(value, fmt))
                    i = j
                } else {
                    sb.append(c); i++
                }
            }
            return sb.toString()
        }

        private fun formatFStringValue(v: Any?, fmt: String?): String {
            if (fmt.isNullOrEmpty()) return pyStr(v)
            val f = fmt.trim()
            if (f.endsWith("f")) {
                val n = f.removeSuffix("f").substringAfter(".", "6").toIntOrNull() ?: 6
                return toNumber(v, null).let { String.format(Locale.US, "%.${n}f", it) }
            }
            if (f.endsWith("d")) return (toNumber(v, null)).toLong().toString()
            if (f == ",") return pyStr(v).reversed().chunked(3).joinToString(",").reversed()
            return pyStr(v)
        }

        private fun toNumber(v: Any?, line: Int?): Double = when (v) {
            is Number -> v.toDouble()
            is Boolean -> if (v) 1.0 else 0.0
            else -> throw PyError(line, "需要数字，得到 ${typeName(v)}")
        }

        fun installBuiltins(env: Env) {
            env.define("print", Builtin("print") { args, kwargs ->
                val sep = kwargs["sep"]?.let { pyStr(it) } ?: " "
                val end = kwargs["end"]?.let { pyStr(it) } ?: "\n"
                out.append(args.joinToString(sep) { pyStr(it) }).append(end)
                if (out.length > 200_000) throw PyError(null, "输出内容过长")
                null
            })
            env.define("input", Builtin("input") { args, _ ->
                if (args.isNotEmpty()) out.append(pyStr(args[0]))
                if (inputPos >= inputLines.size) throw PyError(null, "读取输入失败：标准输入不足")
                inputLines[inputPos++]
            })
            env.define("int", Builtin("int") { args, _ ->
                val v = args.getOrNull(0) ?: 0L
                when (v) {
                    is Long -> v
                    is Double -> v.toLong()
                    is Boolean -> if (v) 1L else 0L
                    is String -> v.trim().toLongOrNull() ?: v.trim().toDoubleOrNull()?.toLong()
                        ?: throw PyError(null, "无法转换为 int：$v")
                    else -> throw PyError(null, "无法转换为 int")
                }
            })
            env.define("float", Builtin("float") { args, _ ->
                val v = args.getOrNull(0) ?: 0.0
                when (v) {
                    is Number -> v.toDouble()
                    is Boolean -> if (v) 1.0 else 0.0
                    is String -> v.trim().toDoubleOrNull() ?: throw PyError(null, "无法转换为 float：$v")
                    else -> throw PyError(null, "无法转换为 float")
                }
            })
            env.define("str", Builtin("str") { args, _ -> pyStr(args.getOrNull(0)) })
            env.define("bool", Builtin("bool") { args, _ -> truthy(args.getOrNull(0)) })
            env.define("len", Builtin("len") { args, _ ->
                when (val v = args.getOrNull(0)) {
                    is String -> v.length.toLong()
                    is Collection<*> -> v.size.toLong()
                    is Map<*, *> -> v.size.toLong()
                    else -> throw PyError(null, "len 不支持 ${typeName(v)}")
                }
            })
            env.define("range", Builtin("range") { args, _ ->
                val nums = args.map { (it as? Number)?.toLong() ?: throw PyError(null, "range 参数必须是整数") }
                val start: Long; val stop: Long; val step: Long
                when (nums.size) {
                    1 -> { start = 0; stop = nums[0]; step = 1 }
                    2 -> { start = nums[0]; stop = nums[1]; step = 1 }
                    3 -> { start = nums[0]; stop = nums[1]; step = nums[2] }
                    else -> throw PyError(null, "range 需要 1~3 个参数")
                }
                if (step == 0L) throw PyError(null, "range 步长不能为 0")
                val count = ((stop - start + step - if (step > 0) 1 else -1) / step)
                if (abs(count) > 1_000_000) throw PyError(null, "range 过大")
                val list = ArrayList<Any?>()
                var x = start
                if (step > 0) while (x < stop) { list.add(x); x += step }
                else while (x > stop) { list.add(x); x += step }
                list
            })
            env.define("abs", Builtin("abs") { args, _ ->
                when (val v = args.getOrNull(0)) {
                    is Long -> abs(v)
                    is Double -> abs(v)
                    else -> throw PyError(null, "abs 需要数字")
                }
            })
            env.define("round", Builtin("round") { args, _ ->
                val v = toNumber(args.getOrNull(0), null)
                val digits = (args.getOrNull(1) as? Number)?.toInt() ?: 0
                if (digits <= 0) Math.round(v) else {
                    val f = 10.0.pow(digits)
                    Math.round(v * f) / f
                }
            })
            env.define("sum", Builtin("sum") { args, _ ->
                val list = args.getOrNull(0) as? Collection<*> ?: throw PyError(null, "sum 需要列表")
                if (list.all { it is Long }) list.sumOf { (it as Long) } else list.sumOf { toNumber(it, null) }
            })
            env.define("min", Builtin("min") { args, _ ->
                val list = if (args.size == 1 && args[0] is Collection<*>) (args[0] as Collection<*>).toList() else args
                if (list.isEmpty()) throw PyError(null, "min 需要非空序列")
                list.minWithOrNull { a, b -> compareValues(a, b) }
            })
            env.define("max", Builtin("max") { args, _ ->
                val list = if (args.size == 1 && args[0] is Collection<*>) (args[0] as Collection<*>).toList() else args
                if (list.isEmpty()) throw PyError(null, "max 需要非空序列")
                list.maxWithOrNull { a, b -> compareValues(a, b) }
            })
            env.define("list", Builtin("list") { args, _ ->
                when (val v = args.getOrNull(0)) {
                    null -> ArrayList<Any?>()
                    is String -> v.map { it.toString() }.toMutableList()
                    is Collection<*> -> v.toMutableList()
                    else -> throw PyError(null, "list 不支持该参数")
                }
            })
        }

        private fun compareValues(a: Any?, b: Any?): Int = when {
            a is String && b is String -> a.compareTo(b)
            a is Number && b is Number -> a.toDouble().compareTo(b.toDouble())
            else -> 0
        }
    }

    companion object {
        private fun truthy(v: Any?): Boolean = when (v) {
            null -> false
            is Boolean -> v
            is Number -> v.toDouble() != 0.0
            is String -> v.isNotEmpty()
            is Collection<*> -> v.isNotEmpty()
            is Map<*, *> -> v.isNotEmpty()
            else -> true
        }

        private fun typeName(v: Any?): String = when (v) {
            null -> "None"
            is Long, is Double, is Int -> "数字"
            is String -> "字符串"
            is Boolean -> "布尔值"
            is Collection<*> -> "列表"
            else -> v.javaClass.simpleName
        }

        private fun pyEquals(a: Any?, b: Any?): Boolean {
            if (a == null && b == null) return true
            if (a is Number && b is Number) return a.toDouble() == b.toDouble()
            if (a is Boolean || b is Boolean) return (a as? Boolean ?: truthy(a)) == (b as? Boolean ?: truthy(b))
            return a == b
        }

        private fun pyStr(v: Any?): String = when (v) {
            null -> "None"
            is Boolean -> if (v) "True" else "False"
            is Long -> v.toString()
            is Int -> v.toString()
            is Double -> if (v.isNaN()) "nan" else if (v == Double.POSITIVE_INFINITY) "inf" else if (v == Double.NEGATIVE_INFINITY) "-inf" else v.toString()
            is String -> v
            is List<*> -> v.joinToString(", ", "[", "]") { pyEqStr(it) }
            is Map<*, *> -> v.entries.joinToString(", ", "{", "}") { "${pyEqStr(it.key)}: ${pyEqStr(it.value)}" }
            is MemberRef -> "<method ${v.name}>"
            is FunctionValue -> "<function ${v.name}>"
            is Builtin -> "<built-in ${v.name}>"
            else -> v.toString()
        }

        private fun pyEqStr(v: Any?): String = if (v is String) "'$v'" else pyStr(v)

        fun normalizeOutput(s: String): String =
            s.replace("\r\n", "\n").replace('\r', '\n').lines().joinToString("\n") { it.trimEnd() }.trimEnd('\n')

        fun outputMatches(expected: String, actual: String): Boolean =
            normalizeOutput(expected) == normalizeOutput(actual)
    }
}

package com.qian.emooo.sim

/**
 * 内嵌 PocketPy（C11，MIT）作为 Python 3.x 执行引擎。
 * PocketPy 支持类、lambda、推导式、try/except、f-string 等常见语法；
 * 它仍不是完整 CPython（例如生成器表达式、部分标准库与 CPython 扩展不可用）。
 */
object PythonEngine {
    data class Result(val output: String, val error: String?)

    init {
        System.loadLibrary("emooo_python")
    }

    private external fun nativeRun(code: String, stdin: String, timeoutMs: Int): Array<String?>

    fun run(code: String, stdin: String, timeoutMs: Int = 2000): Result {
        val safeTimeout = timeoutMs.coerceIn(100, 5000)
        return try {
            val parts = nativeRun(code, stdin, safeTimeout)
            Result(parts.getOrNull(0).orEmpty(), parts.getOrNull(1)?.takeIf { it.isNotBlank() })
        } catch (t: Throwable) {
            Result("", "Python 运行环境不可用：${t.message ?: t.javaClass.simpleName}")
        }
    }

    fun normalizeOutput(s: String): String =
        s.replace("\r\n", "\n").replace('\r', '\n').lines().joinToString("\n") { it.trimEnd() }.trimEnd('\n')

    fun outputMatches(expected: String, actual: String): Boolean =
        normalizeOutput(expected) == normalizeOutput(actual)
}

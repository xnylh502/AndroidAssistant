package com.linbo.editor.compiler

import com.linbo.editor.model.DiagnosticItem
import com.linbo.editor.model.DiagnosticSeverity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * C 编译和运行服务
 * 支持系统原生 gcc/clang 或 Termux 环境下的编译工具链
 */
class CompilerService {

    private var compilerPath: String? = null
    private var toolchainType: ToolchainType = ToolchainType.NONE

    enum class ToolchainType { NONE, GCC, CLANG, TERMUX_CLANG, TERMUX_GCC }

    data class CompileResult(
        val success: Boolean,
        val outputPath: String? = null,
        val stdout: String = "",
        val stderr: String = "",
        val exitCode: Int = -1,
        val diagnostics: List<DiagnosticItem> = emptyList(),
        val durationMs: Long = 0,
    )

    data class RunResult(
        val stdout: String = "",
        val stderr: String = "",
        val exitCode: Int = -1,
        val durationMs: Long = 0,
    )

    /**
     * 检测可用的编译工具链
     */
    suspend fun detectToolchain(): ToolchainType {
        return withContext(Dispatchers.IO) {
            // Termux clang
            val termuxClang = File("/data/data/com.termux/files/usr/bin/clang")
            if (termuxClang.exists() && termuxClang.canExecute()) {
                compilerPath = termuxClang.absolutePath
                toolchainType = ToolchainType.TERMUX_CLANG
                return@withContext toolchainType
            }
            // Termux gcc
            val termuxGcc = File("/data/data/com.termux/files/usr/bin/gcc")
            if (termuxGcc.exists() && termuxGcc.canExecute()) {
                compilerPath = termuxGcc.absolutePath
                toolchainType = ToolchainType.TERMUX_GCC
                return@withContext toolchainType
            }
            // 系统 PATH 中查找
            val pathDirs = System.getenv("PATH")?.split(":") ?: emptyList()
            for (dir in pathDirs) {
                val clang = File(dir, "clang")
                if (clang.exists() && clang.canExecute()) {
                    compilerPath = clang.absolutePath
                    toolchainType = ToolchainType.CLANG
                    return@withContext toolchainType
                }
                val gcc = File(dir, "gcc")
                if (gcc.exists() && gcc.canExecute()) {
                    compilerPath = gcc.absolutePath
                    toolchainType = ToolchainType.GCC
                    return@withContext toolchainType
                }
            }
            toolchainType = ToolchainType.NONE
            toolchainType
        }
    }

    /**
     * 编译 C 文件
     */
    suspend fun compile(
        sourcePath: String,
        outputPath: String? = null,
        extraFlags: List<String> = emptyList(),
    ): CompileResult {
        if (compilerPath == null) detectToolchain()
        val compiler = compilerPath ?: return CompileResult(
            success = false,
            stderr = "未找到 C 编译器。\n请安装 Termux 并运行 'pkg install clang' 来安装编译器。",
        )

        return withContext(Dispatchers.IO) {
            val sourceFile = File(sourcePath)
            val outFile = outputPath ?: sourceFile.absolutePath.removeSuffix(".c")
            val cmd = mutableListOf(compiler, sourcePath, "-o", outFile, "-Wall", "-Wextra")
            cmd.addAll(extraFlags)

            val startTime = System.currentTimeMillis()
            try {
                val env = buildCompilerEnv()
                val process = ProcessBuilder(cmd)
                    .directory(sourceFile.parentFile)
                    .redirectErrorStream(false)
                    .also { pb -> env.forEach { (k, v) -> pb.environment()[k] = v } }
                    .start()

                val stdout = process.inputStream.bufferedReader().readText()
                val stderr = process.errorStream.bufferedReader().readText()
                val exitCode = process.waitFor()
                val duration = System.currentTimeMillis() - startTime

                val diagnostics = parseCompilerOutput(stderr, sourceFile.parentFile?.absolutePath ?: "")

                CompileResult(
                    success = exitCode == 0,
                    outputPath = if (exitCode == 0) outFile else null,
                    stdout = stdout,
                    stderr = stderr,
                    exitCode = exitCode,
                    diagnostics = diagnostics,
                    durationMs = duration,
                )
            } catch (e: Exception) {
                CompileResult(
                    success = false,
                    stderr = "编译器执行失败: ${e.message}",
                    durationMs = System.currentTimeMillis() - startTime,
                )
            }
        }
    }

    /**
     * 运行编译后的可执行文件
     */
    suspend fun run(
        executablePath: String,
        args: List<String> = emptyList(),
        stdin: String? = null,
        timeoutMs: Long = 10_000,
    ): RunResult {
        return withContext(Dispatchers.IO) {
            val startTime = System.currentTimeMillis()
            try {
                val cmd = mutableListOf(executablePath)
                cmd.addAll(args)
                val process = ProcessBuilder(cmd)
                    .directory(File(executablePath).parentFile)
                    .redirectErrorStream(false)
                    .start()

                if (stdin != null) {
                    process.outputStream.bufferedWriter().use { it.write(stdin) }
                }

                val completed = waitForWithTimeout(process, timeoutMs)
                val stdout = process.inputStream.bufferedReader().readText()
                val stderr = process.errorStream.bufferedReader().readText()

                if (!completed) {
                    process.destroy()
                    return@withContext RunResult(
                        stdout = stdout,
                        stderr = stderr + "\n[程序执行超时 (${timeoutMs}ms)]",
                        exitCode = -1,
                        durationMs = timeoutMs,
                    )
                }

                RunResult(
                    stdout = stdout,
                    stderr = stderr,
                    exitCode = process.exitValue(),
                    durationMs = System.currentTimeMillis() - startTime,
                )
            } catch (e: Exception) {
                RunResult(
                    stderr = "运行失败: ${e.message}",
                    exitCode = -1,
                    durationMs = System.currentTimeMillis() - startTime,
                )
            }
        }
    }

    /**
     * 编译并运行
     */
    suspend fun compileAndRun(
        sourcePath: String,
        args: List<String> = emptyList(),
        stdin: String? = null,
        extraFlags: List<String> = emptyList(),
    ): Pair<CompileResult, RunResult?> {
        val compileResult = compile(sourcePath, extraFlags = extraFlags)
        if (!compileResult.success || compileResult.outputPath == null) {
            return Pair(compileResult, null)
        }
        // 设置可执行权限
        File(compileResult.outputPath).setExecutable(true)
        val runResult = run(compileResult.outputPath, args, stdin)
        return Pair(compileResult, runResult)
    }

    /**
     * 获取编译器版本信息
     */
    suspend fun getCompilerVersion(): String {
        if (compilerPath == null) detectToolchain()
        val compiler = compilerPath ?: return "未找到编译器"
        return withContext(Dispatchers.IO) {
            try {
                val process = ProcessBuilder(compiler, "--version").start()
                process.inputStream.bufferedReader().readLine() ?: "未知版本"
            } catch (_: Exception) {
                "获取版本失败"
            }
        }
    }

    fun isAvailable(): Boolean = compilerPath != null

    fun getToolchainType(): ToolchainType = toolchainType

    /**
     * 解析编译器错误输出为 DiagnosticItem
     * 支持 gcc/clang 输出格式: file.c:line:col: error/warning: message
     */
    private fun parseCompilerOutput(stderr: String, basePath: String): List<DiagnosticItem> {
        val diagnostics = mutableListOf<DiagnosticItem>()
        val pattern = Regex("""(.+?):(\d+):(\d+):\s*(error|warning|note):\s*(.+)""")

        for (line in stderr.lines()) {
            val match = pattern.find(line) ?: continue
            val filePath = match.groupValues[1].let { path ->
                if (File(path).isAbsolute) path else "$basePath/$path"
            }
            val lineNum = match.groupValues[2].toIntOrNull() ?: continue
            val col = match.groupValues[3].toIntOrNull() ?: 1
            val severity = when (match.groupValues[4]) {
                "error" -> DiagnosticSeverity.ERROR
                "warning" -> DiagnosticSeverity.WARNING
                "note" -> DiagnosticSeverity.INFO
                else -> DiagnosticSeverity.INFO
            }
            diagnostics.add(DiagnosticItem(filePath, lineNum, col, match.groupValues[5], severity))
        }
        return diagnostics
    }

    private fun buildCompilerEnv(): Map<String, String> {
        val env = mutableMapOf<String, String>()
        // Termux 环境变量
        if (toolchainType == ToolchainType.TERMUX_CLANG || toolchainType == ToolchainType.TERMUX_GCC) {
            val termuxPrefix = "/data/data/com.termux/files/usr"
            env["PREFIX"] = termuxPrefix
            env["PATH"] = "$termuxPrefix/bin:${System.getenv("PATH") ?: ""}"
            env["LD_LIBRARY_PATH"] = "$termuxPrefix/lib"
            env["CPATH"] = "$termuxPrefix/include"
        }
        return env
    }

    /**
     * 兼容 API 23+ 的超时等待
     */
    private fun waitForWithTimeout(process: Process, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            try {
                process.exitValue()
                return true // 进程已结束
            } catch (_: IllegalThreadStateException) {
                Thread.sleep(50)
            }
        }
        return false // 超时
    }
}

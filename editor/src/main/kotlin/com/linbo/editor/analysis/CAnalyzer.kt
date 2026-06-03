package com.linbo.editor.analysis

import com.linbo.editor.model.DiagnosticItem
import com.linbo.editor.model.DiagnosticSeverity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * C 语言代码分析器
 * 提供基础的静态分析、语法检查、代码提示
 * 对标 VS Code 的 C/C++ IntelliSense (精简版)
 */
class CAnalyzer {

    /**
     * 分析 C 文件，返回诊断信息
     */
    suspend fun analyze(filePath: String, content: String): List<DiagnosticItem> {
        return withContext(Dispatchers.Default) {
            val diagnostics = mutableListOf<DiagnosticItem>()
            val lines = content.lines()

            lines.forEachIndexed { index, line ->
                val lineNum = index + 1
                val trimmed = line.trimStart()

                // 括号匹配检查
                checkBracketBalance(trimmed, lineNum, filePath, diagnostics)

                // 常见 C 编程错误检查
                checkCommonErrors(trimmed, lineNum, filePath, diagnostics)

                // 安全性检查
                checkSecurityIssues(trimmed, lineNum, filePath, diagnostics)

                // 代码风格检查
                checkStyle(line, lineNum, filePath, diagnostics)
            }

            // 全局检查
            checkGlobalIssues(content, lines, filePath, diagnostics)

            diagnostics
        }
    }

    private fun checkCommonErrors(
        line: String,
        lineNum: Int,
        filePath: String,
        diagnostics: MutableList<DiagnosticItem>,
    ) {
        // if 语句赋值误用
        val ifAssignPattern = Regex("""if\s*\(\s*\w+\s*=[^=]""")
        if (ifAssignPattern.containsMatchIn(line)) {
            diagnostics.add(DiagnosticItem(
                filePath, lineNum, 1,
                "可能将赋值 '=' 误用为比较 '=='，如果有意使用赋值请加括号",
                DiagnosticSeverity.WARNING,
            ))
        }

        // 除零风险
        if (Regex("""/\s*0[^.]""").containsMatchIn(line) || Regex("""%\s*0\b""").containsMatchIn(line)) {
            diagnostics.add(DiagnosticItem(
                filePath, lineNum, 1,
                "可能的除零错误",
                DiagnosticSeverity.ERROR,
            ))
        }

        // sizeof 误用于指针
        if (Regex("""sizeof\s*\(\s*\w+\s*\*\s*\)""").containsMatchIn(line)) {
            diagnostics.add(DiagnosticItem(
                filePath, lineNum, 1,
                "sizeof 作用于指针类型，可能不是期望的行为",
                DiagnosticSeverity.WARNING,
            ))
        }

        // 空 if/while/for 体
        if (Regex("""(if|while|for)\s*\(.*\)\s*;""").containsMatchIn(line)) {
            diagnostics.add(DiagnosticItem(
                filePath, lineNum, 1,
                "空语句体，可能是意外添加了分号",
                DiagnosticSeverity.WARNING,
            ))
        }

        // 无返回值但声明了返回类型的函数结尾
        // (简单判断: 非 void 函数包含 return; 无值)
        if (Regex("""\breturn\s*;""").containsMatchIn(line)) {
            // 需要上下文判断函数返回类型，此处作为 hint
            diagnostics.add(DiagnosticItem(
                filePath, lineNum, 1,
                "空 return 语句，请确认函数返回类型是否为 void",
                DiagnosticSeverity.HINT,
            ))
        }
    }

    private fun checkSecurityIssues(
        line: String,
        lineNum: Int,
        filePath: String,
        diagnostics: MutableList<DiagnosticItem>,
    ) {
        // 不安全的字符串函数
        val unsafeFuncs = mapOf(
            "gets" to "gets() 不安全且已废弃，使用 fgets() 代替",
            "strcpy" to "strcpy() 无边界检查，考虑使用 strncpy() 或 snprintf()",
            "strcat" to "strcat() 无边界检查，考虑使用 strncat()",
            "sprintf" to "sprintf() 可能缓冲区溢出，使用 snprintf() 代替",
            "scanf" to "scanf(\"%s\") 无边界检查，考虑指定宽度如 %99s",
        )

        for ((func, msg) in unsafeFuncs) {
            if (Regex("""\b$func\s*\(""").containsMatchIn(line)) {
                diagnostics.add(DiagnosticItem(
                    filePath, lineNum, 1, msg, DiagnosticSeverity.WARNING,
                ))
            }
        }

        // malloc 无 NULL 检查 (简单启发式)
        if (Regex("""\w+\s*=\s*(malloc|calloc|realloc)\s*\(""").containsMatchIn(line)) {
            diagnostics.add(DiagnosticItem(
                filePath, lineNum, 1,
                "内存分配后应检查返回值是否为 NULL",
                DiagnosticSeverity.INFO,
            ))
        }
    }

    private fun checkBracketBalance(
        line: String,
        lineNum: Int,
        filePath: String,
        diagnostics: MutableList<DiagnosticItem>,
    ) {
        // 单行内的括号匹配 (简单检查)
        var parenDepth = 0
        var bracketDepth = 0
        var inString = false
        var inChar = false
        var escaped = false

        for (ch in line) {
            if (escaped) { escaped = false; continue }
            if (ch == '\\') { escaped = true; continue }
            if (ch == '"' && !inChar) { inString = !inString; continue }
            if (ch == '\'' && !inString) { inChar = !inChar; continue }
            if (inString || inChar) continue
            when (ch) {
                '(' -> parenDepth++
                ')' -> parenDepth--
                '[' -> bracketDepth++
                ']' -> bracketDepth--
            }
            if (parenDepth < 0) {
                diagnostics.add(DiagnosticItem(filePath, lineNum, 1, "多余的右括号 ')'", DiagnosticSeverity.ERROR))
                return
            }
            if (bracketDepth < 0) {
                diagnostics.add(DiagnosticItem(filePath, lineNum, 1, "多余的右方括号 ']'", DiagnosticSeverity.ERROR))
                return
            }
        }
    }

    private fun checkStyle(
        line: String,
        lineNum: Int,
        filePath: String,
        diagnostics: MutableList<DiagnosticItem>,
    ) {
        // 行过长
        if (line.length > 120) {
            diagnostics.add(DiagnosticItem(
                filePath, lineNum, 121,
                "行宽超过 120 字符 (${line.length})",
                DiagnosticSeverity.INFO,
            ))
        }

        // 行尾空格
        if (line.endsWith(" ") || line.endsWith("\t")) {
            diagnostics.add(DiagnosticItem(
                filePath, lineNum, line.length,
                "行尾有多余空白字符",
                DiagnosticSeverity.HINT,
            ))
        }

        // Tab 与空格混用
        if (line.contains('\t') && Regex("""^ +\t""").containsMatchIn(line)) {
            diagnostics.add(DiagnosticItem(
                filePath, lineNum, 1,
                "缩进中混用了 Tab 和空格",
                DiagnosticSeverity.INFO,
            ))
        }
    }

    private fun checkGlobalIssues(
        content: String,
        lines: List<String>,
        filePath: String,
        diagnostics: MutableList<DiagnosticItem>,
    ) {
        // 花括号全局平衡检查
        var braceDepth = 0
        var inString = false
        var inChar = false
        var inLineComment = false
        var inBlockComment = false
        var escaped = false
        var lastOpenBraceLine = 0

        for ((idx, line) in lines.withIndex()) {
            inLineComment = false
            for (i in line.indices) {
                val ch = line[i]
                val next = if (i + 1 < line.length) line[i + 1] else ' '

                if (escaped) { escaped = false; continue }
                if (ch == '\\' && (inString || inChar)) { escaped = true; continue }

                if (inBlockComment) {
                    if (ch == '*' && next == '/') { inBlockComment = false }
                    continue
                }
                if (inLineComment) continue

                if (ch == '/' && next == '/') { inLineComment = true; continue }
                if (ch == '/' && next == '*') { inBlockComment = true; continue }

                if (ch == '"' && !inChar) { inString = !inString; continue }
                if (ch == '\'' && !inString) { inChar = !inChar; continue }
                if (inString || inChar) continue

                if (ch == '{') { braceDepth++; lastOpenBraceLine = idx + 1 }
                if (ch == '}') braceDepth--
            }
        }

        if (braceDepth > 0) {
            diagnostics.add(DiagnosticItem(
                filePath, lastOpenBraceLine, 1,
                "花括号不匹配：缺少 ${braceDepth} 个 '}'",
                DiagnosticSeverity.ERROR,
            ))
        } else if (braceDepth < 0) {
            diagnostics.add(DiagnosticItem(
                filePath, lines.size, 1,
                "花括号不匹配：多余 ${-braceDepth} 个 '}'",
                DiagnosticSeverity.ERROR,
            ))
        }

        // 检查 #include 保护 (头文件)
        if (filePath.endsWith(".h")) {
            val hasGuard = content.contains("#ifndef") && content.contains("#define") && content.contains("#endif")
            val hasPragmaOnce = content.contains("#pragma once")
            if (!hasGuard && !hasPragmaOnce) {
                diagnostics.add(DiagnosticItem(
                    filePath, 1, 1,
                    "头文件缺少 include guard (#ifndef/#define/#endif 或 #pragma once)",
                    DiagnosticSeverity.WARNING,
                ))
            }
        }

        // 检查 main 函数存在性 (仅.c文件)
        if (filePath.endsWith(".c") && !content.contains("main")) {
            // 不报错，只是信息提示
        }
    }

    /**
     * 获取光标处的自动补全建议
     */
    fun getCompletions(content: String, line: Int, column: Int): List<CompletionItem> {
        val lines = content.lines()
        if (line < 1 || line > lines.size) return emptyList()
        val currentLine = lines[line - 1]
        if (column < 1 || column > currentLine.length + 1) return emptyList()

        val prefix = currentLine.substring(0, minOf(column - 1, currentLine.length))
        val word = prefix.takeLastWhile { it.isLetterOrDigit() || it == '_' }
        if (word.isEmpty()) return emptyList()

        val results = mutableListOf<CompletionItem>()

        // C 关键字补全
        C_KEYWORDS.filter { it.startsWith(word, ignoreCase = false) }.forEach {
            results.add(CompletionItem(it, CompletionKind.KEYWORD, "keyword"))
        }

        // C 标准库函数补全
        C_STDLIB_FUNCS.filter { it.name.startsWith(word, ignoreCase = false) }.forEach {
            results.add(CompletionItem(it.name, CompletionKind.FUNCTION, it.signature, it.doc))
        }

        // C 标准类型补全
        C_TYPES.filter { it.startsWith(word, ignoreCase = false) }.forEach {
            results.add(CompletionItem(it, CompletionKind.TYPE, "type"))
        }

        // 预处理指令补全
        if (prefix.trimStart().startsWith("#")) {
            C_PREPROCESSOR.filter { it.startsWith(word, ignoreCase = false) }.forEach {
                results.add(CompletionItem(it, CompletionKind.KEYWORD, "preprocessor"))
            }
        }

        // 从当前文件提取标识符补全
        val identifiers = extractIdentifiers(content)
        identifiers.filter { it.startsWith(word) && it != word && it.length > 2 }.forEach {
            results.add(CompletionItem(it, CompletionKind.VARIABLE, "identifier"))
        }

        return results.distinctBy { it.label }.take(30)
    }

    /**
     * 获取符号信息 (hover)
     */
    fun getHoverInfo(content: String, word: String): String? {
        // 标准库函数
        C_STDLIB_FUNCS.firstOrNull { it.name == word }?.let {
            return "${it.signature}\n\n${it.doc}"
        }
        // 关键字
        C_KEYWORD_DOCS[word]?.let { return it }
        return null
    }

    /**
     * 获取文件中定义的符号 (outline)
     */
    fun getSymbols(content: String): List<SymbolInfo> {
        val symbols = mutableListOf<SymbolInfo>()
        val lines = content.lines()

        for ((idx, line) in lines.withIndex()) {
            val trimmed = line.trimStart()

            // 函数定义: type name(params) {
            val funcMatch = Regex("""^(\w[\w\s*]+?)\s+(\w+)\s*\(([^)]*)\)\s*\{?\s*$""").find(trimmed)
            if (funcMatch != null && !trimmed.startsWith("#") && !trimmed.startsWith("//")) {
                val returnType = funcMatch.groupValues[1].trim()
                val funcName = funcMatch.groupValues[2]
                val params = funcMatch.groupValues[3]
                if (funcName !in setOf("if", "for", "while", "switch", "return")) {
                    symbols.add(SymbolInfo(funcName, SymbolKind.FUNCTION, idx + 1, "$returnType $funcName($params)"))
                }
            }

            // struct/union/enum 定义
            val structMatch = Regex("""^\s*(typedef\s+)?(struct|union|enum)\s+(\w+)""").find(trimmed)
            if (structMatch != null) {
                val kind = when (structMatch.groupValues[2]) {
                    "struct" -> SymbolKind.STRUCT
                    "union" -> SymbolKind.STRUCT
                    "enum" -> SymbolKind.ENUM
                    else -> SymbolKind.STRUCT
                }
                symbols.add(SymbolInfo(structMatch.groupValues[3], kind, idx + 1, trimmed.take(60)))
            }

            // #define 宏
            val macroMatch = Regex("""^#\s*define\s+(\w+)""").find(trimmed)
            if (macroMatch != null) {
                symbols.add(SymbolInfo(macroMatch.groupValues[1], SymbolKind.MACRO, idx + 1, trimmed.take(60)))
            }

            // typedef
            val typedefMatch = Regex("""^typedef\s+.*\s+(\w+)\s*;""").find(trimmed)
            if (typedefMatch != null) {
                symbols.add(SymbolInfo(typedefMatch.groupValues[1], SymbolKind.TYPE_DEF, idx + 1, trimmed.take(60)))
            }

            // 全局变量 (顶层的 type name = ... 或 type name;)
            if (!trimmed.startsWith("#") && !trimmed.startsWith("//") && !trimmed.startsWith("/*")) {
                val globalVar = Regex("""^(static\s+)?(const\s+)?(int|char|float|double|long|short|unsigned|void\s*\*?|size_t|FILE)\s+\*?(\w+)\s*[=;]""").find(trimmed)
                if (globalVar != null && globalVar.groupValues[4] !in setOf("main")) {
                    symbols.add(SymbolInfo(globalVar.groupValues[4], SymbolKind.VARIABLE, idx + 1, trimmed.take(60)))
                }
            }
        }

        return symbols
    }

    private fun extractIdentifiers(content: String): Set<String> {
        return Regex("""\b[a-zA-Z_]\w{2,}\b""").findAll(content).map { it.value }.toSet()
    }

    // ─── C 语言知识库 ─────────────────────────────────────

    companion object {
        val C_KEYWORDS = listOf(
            "auto", "break", "case", "char", "const", "continue", "default", "do",
            "double", "else", "enum", "extern", "float", "for", "goto", "if",
            "inline", "int", "long", "register", "restrict", "return", "short",
            "signed", "sizeof", "static", "struct", "switch", "typedef", "union",
            "unsigned", "void", "volatile", "while",
            "_Alignas", "_Alignof", "_Atomic", "_Bool", "_Complex",
            "_Generic", "_Imaginary", "_Noreturn", "_Static_assert", "_Thread_local",
        )

        val C_TYPES = listOf(
            "int", "char", "float", "double", "void", "long", "short",
            "unsigned", "signed", "size_t", "ssize_t", "ptrdiff_t",
            "int8_t", "int16_t", "int32_t", "int64_t",
            "uint8_t", "uint16_t", "uint32_t", "uint64_t",
            "intptr_t", "uintptr_t", "intmax_t", "uintmax_t",
            "bool", "FILE", "time_t", "clock_t", "pid_t",
            "off_t", "mode_t", "dev_t", "ino_t", "nlink_t",
        )

        val C_PREPROCESSOR = listOf(
            "include", "define", "undef", "ifdef", "ifndef", "if", "else", "elif",
            "endif", "pragma", "error", "warning", "line",
        )

        val C_STDLIB_FUNCS = listOf(
            StdFunc("printf", "int printf(const char *format, ...)", "格式化输出到标准输出"),
            StdFunc("fprintf", "int fprintf(FILE *stream, const char *format, ...)", "格式化输出到文件流"),
            StdFunc("sprintf", "int sprintf(char *str, const char *format, ...)", "格式化输出到字符串"),
            StdFunc("snprintf", "int snprintf(char *str, size_t size, const char *format, ...)", "安全的格式化输出到字符串"),
            StdFunc("scanf", "int scanf(const char *format, ...)", "从标准输入读取格式化数据"),
            StdFunc("malloc", "void *malloc(size_t size)", "分配指定字节数的内存"),
            StdFunc("calloc", "void *calloc(size_t nmemb, size_t size)", "分配并清零内存"),
            StdFunc("realloc", "void *realloc(void *ptr, size_t size)", "重新分配内存大小"),
            StdFunc("free", "void free(void *ptr)", "释放已分配的内存"),
            StdFunc("memcpy", "void *memcpy(void *dest, const void *src, size_t n)", "内存复制"),
            StdFunc("memmove", "void *memmove(void *dest, const void *src, size_t n)", "安全的内存移动（支持重叠区域）"),
            StdFunc("memset", "void *memset(void *s, int c, size_t n)", "内存填充"),
            StdFunc("memcmp", "int memcmp(const void *s1, const void *s2, size_t n)", "内存比较"),
            StdFunc("strlen", "size_t strlen(const char *s)", "返回字符串长度"),
            StdFunc("strcpy", "char *strcpy(char *dest, const char *src)", "字符串复制"),
            StdFunc("strncpy", "char *strncpy(char *dest, const char *src, size_t n)", "带长度限制的字符串复制"),
            StdFunc("strcat", "char *strcat(char *dest, const char *src)", "字符串拼接"),
            StdFunc("strncat", "char *strncat(char *dest, const char *src, size_t n)", "带长度限制的字符串拼接"),
            StdFunc("strcmp", "int strcmp(const char *s1, const char *s2)", "字符串比较"),
            StdFunc("strncmp", "int strncmp(const char *s1, const char *s2, size_t n)", "带长度限制的字符串比较"),
            StdFunc("strstr", "char *strstr(const char *haystack, const char *needle)", "查找子串"),
            StdFunc("strchr", "char *strchr(const char *s, int c)", "查找字符首次出现的位置"),
            StdFunc("strrchr", "char *strrchr(const char *s, int c)", "查找字符最后出现的位置"),
            StdFunc("strtol", "long strtol(const char *nptr, char **endptr, int base)", "字符串转长整数"),
            StdFunc("strtoul", "unsigned long strtoul(const char *nptr, char **endptr, int base)", "字符串转无符号长整数"),
            StdFunc("strtod", "double strtod(const char *nptr, char **endptr)", "字符串转双精度浮点数"),
            StdFunc("atoi", "int atoi(const char *nptr)", "字符串转整数"),
            StdFunc("atol", "long atol(const char *nptr)", "字符串转长整数"),
            StdFunc("atof", "double atof(const char *nptr)", "字符串转浮点数"),
            StdFunc("fopen", "FILE *fopen(const char *pathname, const char *mode)", "打开文件"),
            StdFunc("fclose", "int fclose(FILE *stream)", "关闭文件"),
            StdFunc("fread", "size_t fread(void *ptr, size_t size, size_t nmemb, FILE *stream)", "从文件读取数据"),
            StdFunc("fwrite", "size_t fwrite(const void *ptr, size_t size, size_t nmemb, FILE *stream)", "向文件写入数据"),
            StdFunc("fgets", "char *fgets(char *s, int size, FILE *stream)", "读取一行字符串"),
            StdFunc("fputs", "int fputs(const char *s, FILE *stream)", "写入字符串到文件"),
            StdFunc("fseek", "int fseek(FILE *stream, long offset, int whence)", "移动文件指针"),
            StdFunc("ftell", "long ftell(FILE *stream)", "获取当前文件指针位置"),
            StdFunc("fflush", "int fflush(FILE *stream)", "刷新文件流缓冲区"),
            StdFunc("exit", "void exit(int status)", "正常终止程序"),
            StdFunc("abort", "void abort(void)", "异常终止程序"),
            StdFunc("qsort", "void qsort(void *base, size_t nmemb, size_t size, int(*compar)(const void*, const void*))", "快速排序"),
            StdFunc("bsearch", "void *bsearch(const void *key, const void *base, size_t nmemb, size_t size, int(*compar)(const void*, const void*))", "二分查找"),
            StdFunc("rand", "int rand(void)", "生成伪随机数"),
            StdFunc("srand", "void srand(unsigned int seed)", "设置随机数种子"),
            StdFunc("time", "time_t time(time_t *tloc)", "获取当前时间"),
            StdFunc("clock", "clock_t clock(void)", "获取处理器时间"),
            StdFunc("abs", "int abs(int j)", "整数绝对值"),
            StdFunc("labs", "long labs(long j)", "长整数绝对值"),
            StdFunc("getenv", "char *getenv(const char *name)", "获取环境变量"),
            StdFunc("system", "int system(const char *command)", "执行系统命令"),
            StdFunc("assert", "void assert(scalar expression)", "断言宏，表达式为假时终止程序"),
            StdFunc("perror", "void perror(const char *s)", "打印错误信息"),
            StdFunc("strerror", "char *strerror(int errnum)", "获取错误描述字符串"),
        )

        val C_KEYWORD_DOCS = mapOf(
            "auto" to "auto — 自动存储类型（函数内局部变量默认为 auto）",
            "break" to "break — 跳出当前 for/while/do-while/switch 循环体",
            "case" to "case — switch 语句的分支标签",
            "const" to "const — 声明常量变量，值不可修改",
            "continue" to "continue — 跳过当前循环迭代的剩余部分",
            "default" to "default — switch 语句的默认分支",
            "do" to "do — do-while 循环，至少执行一次循环体",
            "enum" to "enum — 声明枚举类型",
            "extern" to "extern — 声明外部变量或函数（在其他文件中定义）",
            "goto" to "goto — 无条件跳转到标签位置（尽量避免使用）",
            "inline" to "inline — 建议编译器内联展开函数",
            "register" to "register — 建议将变量存储在 CPU 寄存器中",
            "restrict" to "restrict — 指针限定符，保证指针是唯一访问途径",
            "return" to "return — 从函数返回值并退出函数",
            "sizeof" to "sizeof — 返回类型或变量占用的字节数",
            "static" to "static — 静态存储/内部链接：局部变量保持值，全局变量/函数限定文件作用域",
            "struct" to "struct — 声明结构体类型，包含多个不同类型的成员",
            "switch" to "switch — 多路分支选择语句",
            "typedef" to "typedef — 为已有类型定义别名",
            "union" to "union — 联合体，所有成员共享同一块内存",
            "volatile" to "volatile — 告知编译器变量可能被外部修改，禁止优化",
        )
    }
}

data class StdFunc(val name: String, val signature: String, val doc: String)

data class CompletionItem(
    val label: String,
    val kind: CompletionKind,
    val detail: String,
    val documentation: String = "",
)

enum class CompletionKind { KEYWORD, FUNCTION, VARIABLE, TYPE, MACRO, SNIPPET, CONSTANT }

data class SymbolInfo(
    val name: String,
    val kind: SymbolKind,
    val line: Int,
    val detail: String,
)

enum class SymbolKind { FUNCTION, STRUCT, ENUM, MACRO, VARIABLE, TYPE_DEF, CONSTANT }

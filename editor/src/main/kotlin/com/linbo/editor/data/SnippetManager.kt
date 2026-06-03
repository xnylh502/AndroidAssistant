package com.linbo.editor.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * 代码片段/模板管理器
 * 管理内置和用户自定义的代码模板，支持变量占位符
 */
class SnippetManager(context: Context) {

    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val userSnippetsFile = File(context.filesDir, "user_snippets.json")
    private val allSnippets = mutableListOf<CodeSnippet>()

    init {
        allSnippets.addAll(BUILTIN_C_SNIPPETS)
        loadUserSnippets()
    }

    /**
     * 获取匹配前缀的代码片段
     */
    fun getSnippets(prefix: String, language: String = "c"): List<CodeSnippet> {
        return allSnippets.filter {
            (it.language == language || it.language == "all") &&
                (it.prefix.startsWith(prefix, ignoreCase = true) ||
                    it.name.contains(prefix, ignoreCase = true))
        }
    }

    /**
     * 展开代码片段，替换占位符变量
     */
    fun expandSnippet(snippet: CodeSnippet, variables: Map<String, String> = emptyMap()): String {
        var body = snippet.body
        for ((key, value) in variables) {
            body = body.replace("\${$key}", value)
        }
        // 移除未替换的占位符标记
        body = body.replace(Regex("""\$\{[^}]+\}"""), "")
        return body
    }

    /**
     * 添加用户自定义代码片段
     */
    suspend fun addUserSnippet(snippet: CodeSnippet) {
        allSnippets.removeAll { it.prefix == snippet.prefix && it.isUserDefined }
        allSnippets.add(snippet.copy(isUserDefined = true))
        saveUserSnippets()
    }

    /**
     * 删除用户自定义代码片段
     */
    suspend fun removeUserSnippet(prefix: String) {
        allSnippets.removeAll { it.prefix == prefix && it.isUserDefined }
        saveUserSnippets()
    }

    /**
     * 获取所有用户自定义片段
     */
    fun getUserSnippets(): List<CodeSnippet> {
        return allSnippets.filter { it.isUserDefined }
    }

    /**
     * 获取所有内置片段
     */
    fun getBuiltinSnippets(): List<CodeSnippet> {
        return allSnippets.filter { !it.isUserDefined }
    }

    private fun loadUserSnippets() {
        if (!userSnippetsFile.exists()) return
        try {
            val data = userSnippetsFile.readText()
            val snippets = json.decodeFromString<List<CodeSnippet>>(data)
            allSnippets.addAll(snippets.map { it.copy(isUserDefined = true) })
        } catch (_: Exception) {
            // 文件损坏则忽略
        }
    }

    private suspend fun saveUserSnippets() {
        withContext(Dispatchers.IO) {
            val userSnippets = allSnippets.filter { it.isUserDefined }
            userSnippetsFile.writeText(json.encodeToString(userSnippets))
        }
    }

    companion object {
        val BUILTIN_C_SNIPPETS = listOf(
            // ── 基本结构 ──
            CodeSnippet(
                prefix = "main",
                name = "main 函数",
                description = "C 程序入口函数",
                body = """
#include <stdio.h>

int main(int argc, char *argv[]) {
    ${'$'}{cursor}
    return 0;
}
""".trimIndent(),
                language = "c",
            ),
            CodeSnippet(
                prefix = "mainsimple",
                name = "简单 main 函数",
                description = "无参数的 main 函数",
                body = """
#include <stdio.h>

int main(void) {
    ${'$'}{cursor}
    return 0;
}
""".trimIndent(),
                language = "c",
            ),

            // ── 控制流 ──
            CodeSnippet(
                prefix = "if",
                name = "if 语句",
                description = "条件判断语句",
                body = """
if (${'$'}{condition}) {
    ${'$'}{cursor}
}
""".trimIndent(),
                language = "c",
            ),
            CodeSnippet(
                prefix = "ifelse",
                name = "if-else 语句",
                description = "条件分支语句",
                body = """
if (${'$'}{condition}) {
    ${'$'}{cursor}
} else {
    
}
""".trimIndent(),
                language = "c",
            ),
            CodeSnippet(
                prefix = "for",
                name = "for 循环",
                description = "标准 for 循环",
                body = """
for (int ${'$'}{i} = 0; ${'$'}{i} < ${'$'}{n}; ${'$'}{i}++) {
    ${'$'}{cursor}
}
""".trimIndent(),
                language = "c",
            ),
            CodeSnippet(
                prefix = "while",
                name = "while 循环",
                description = "while 循环",
                body = """
while (${'$'}{condition}) {
    ${'$'}{cursor}
}
""".trimIndent(),
                language = "c",
            ),
            CodeSnippet(
                prefix = "dowhile",
                name = "do-while 循环",
                description = "至少执行一次的循环",
                body = """
do {
    ${'$'}{cursor}
} while (${'$'}{condition});
""".trimIndent(),
                language = "c",
            ),
            CodeSnippet(
                prefix = "switch",
                name = "switch 语句",
                description = "多路分支选择",
                body = """
switch (${'$'}{expression}) {
    case ${'$'}{value1}:
        ${'$'}{cursor}
        break;
    case ${'$'}{value2}:
        break;
    default:
        break;
}
""".trimIndent(),
                language = "c",
            ),

            // ── 函数 ──
            CodeSnippet(
                prefix = "func",
                name = "函数定义",
                description = "自定义函数模板",
                body = """
${'$'}{returnType} ${'$'}{name}(${'$'}{params}) {
    ${'$'}{cursor}
}
""".trimIndent(),
                language = "c",
            ),
            CodeSnippet(
                prefix = "funcvoid",
                name = "void 函数",
                description = "无返回值函数",
                body = """
void ${'$'}{name}(${'$'}{params}) {
    ${'$'}{cursor}
}
""".trimIndent(),
                language = "c",
            ),

            // ── 数据结构 ──
            CodeSnippet(
                prefix = "struct",
                name = "结构体",
                description = "结构体定义",
                body = """
typedef struct {
    ${'$'}{cursor}
} ${'$'}{Name};
""".trimIndent(),
                language = "c",
            ),
            CodeSnippet(
                prefix = "structnamed",
                name = "命名结构体",
                description = "带标签的结构体定义",
                body = """
struct ${'$'}{name} {
    ${'$'}{cursor}
};
""".trimIndent(),
                language = "c",
            ),
            CodeSnippet(
                prefix = "enum",
                name = "枚举",
                description = "枚举类型定义",
                body = """
typedef enum {
    ${'$'}{VALUE1},
    ${'$'}{VALUE2},
    ${'$'}{cursor}
} ${'$'}{Name};
""".trimIndent(),
                language = "c",
            ),
            CodeSnippet(
                prefix = "union",
                name = "联合体",
                description = "联合体定义",
                body = """
typedef union {
    ${'$'}{cursor}
} ${'$'}{Name};
""".trimIndent(),
                language = "c",
            ),

            // ── 数组与指针 ──
            CodeSnippet(
                prefix = "array",
                name = "数组声明",
                description = "静态数组声明与初始化",
                body = "${'$'}{type} ${'$'}{name}[${'$'}{size}] = {${'$'}{cursor}};",
                language = "c",
            ),
            CodeSnippet(
                prefix = "malloc",
                name = "动态内存分配",
                description = "malloc + NULL 检查 + free",
                body = """
${'$'}{type} *${'$'}{name} = (${'$'}{type} *)malloc(${'$'}{count} * sizeof(${'$'}{type}));
if (${'$'}{name} == NULL) {
    perror("malloc failed");
    return ${'$'}{errorReturn};
}
${'$'}{cursor}
free(${'$'}{name});
${'$'}{name} = NULL;
""".trimIndent(),
                language = "c",
            ),

            // ── 文件操作 ──
            CodeSnippet(
                prefix = "fopen",
                name = "文件打开",
                description = "打开文件 + 错误检查 + 关闭",
                body = """
FILE *${'$'}{fp} = fopen("${'$'}{filename}", "${'$'}{mode}");
if (${'$'}{fp} == NULL) {
    perror("fopen failed");
    return ${'$'}{errorReturn};
}
${'$'}{cursor}
fclose(${'$'}{fp});
""".trimIndent(),
                language = "c",
            ),
            CodeSnippet(
                prefix = "fread",
                name = "文件读取循环",
                description = "按行读取文件",
                body = """
char ${'$'}{buf}[1024];
while (fgets(${'$'}{buf}, sizeof(${'$'}{buf}), ${'$'}{fp}) != NULL) {
    ${'$'}{cursor}
}
""".trimIndent(),
                language = "c",
            ),

            // ── 常用模式 ──
            CodeSnippet(
                prefix = "linkedlist",
                name = "链表节点",
                description = "单链表节点定义",
                body = """
typedef struct Node {
    ${'$'}{type} data;
    struct Node *next;
} Node;

Node *createNode(${'$'}{type} data) {
    Node *node = (Node *)malloc(sizeof(Node));
    if (node == NULL) return NULL;
    node->data = data;
    node->next = NULL;
    return node;
}
""".trimIndent(),
                language = "c",
            ),

            // ── 头文件 ──
            CodeSnippet(
                prefix = "header",
                name = "头文件模板",
                description = "带 include guard 的头文件",
                body = """
#ifndef ${'$'}{GUARD}_H
#define ${'$'}{GUARD}_H

${'$'}{cursor}

#endif /* ${'$'}{GUARD}_H */
""".trimIndent(),
                language = "c",
            ),
            CodeSnippet(
                prefix = "headerp",
                name = "头文件模板 (pragma)",
                description = "使用 pragma once 的头文件",
                body = """
#pragma once

${'$'}{cursor}
""".trimIndent(),
                language = "c",
            ),

            // ── 调试 ──
            CodeSnippet(
                prefix = "dbg",
                name = "调试打印",
                description = "带文件名行号的调试输出",
                body = """fprintf(stderr, "[DEBUG %s:%d] ${'$'}{format}\n", __FILE__, __LINE__${'$'}{cursor});""",
                language = "c",
            ),
            CodeSnippet(
                prefix = "assert",
                name = "断言",
                description = "#include <assert.h> + assert",
                body = """
#include <assert.h>
assert(${'$'}{condition});
""".trimIndent(),
                language = "c",
            ),

            // ── 预处理 ──
            CodeSnippet(
                prefix = "inc",
                name = "#include",
                description = "包含头文件",
                body = "#include <${'$'}{header}.h>",
                language = "c",
            ),
            CodeSnippet(
                prefix = "inclocal",
                name = "#include 本地",
                description = "包含本地头文件",
                body = "#include \"${'$'}{header}.h\"",
                language = "c",
            ),
            CodeSnippet(
                prefix = "define",
                name = "#define",
                description = "宏定义",
                body = "#define ${'$'}{NAME} ${'$'}{value}",
                language = "c",
            ),
            CodeSnippet(
                prefix = "ifdef",
                name = "#ifdef 块",
                description = "条件编译块",
                body = """
#ifdef ${'$'}{MACRO}
${'$'}{cursor}
#endif
""".trimIndent(),
                language = "c",
            ),
        )
    }
}

@Serializable
data class CodeSnippet(
    val prefix: String,
    val name: String,
    val description: String = "",
    val body: String,
    val language: String = "c",
    val isUserDefined: Boolean = false,
)

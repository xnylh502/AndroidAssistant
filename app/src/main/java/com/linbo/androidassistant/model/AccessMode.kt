package com.linbo.androidassistant.model

enum class AccessMode(
    val label: String,
    val description: String,
    val canWrite: Boolean,
) {
    PLANNING(
        label = "规划模式",
        description = "只读分析，全局思考，输出方案文档与任务清单，等待你审查",
        canWrite = false,
    ),
    READ_ONLY(
        label = "默认权限",
        description = "可读取与检索工作区文件",
        canWrite = false,
    ),
    FULL_ACCESS(
        label = "完全访问权限",
        description = "允许智能体写入工作区文件",
        canWrite = true,
    ),
}

package com.linbo.androidassistant.model

data class HelpDocument(
    val id: String,
    val title: String,
    val summary: String,
    val fileName: String,
    val body: String,
    val available: Boolean = true,
)

object HelpDocumentCatalog {
    val documents: List<HelpDocument> = listOf(
        HelpDocument(
            id = "android-terminal-guide",
            title = "安卓终端使用总教程",
            summary = "讲清 Android PTY、Termux Runner、AI 附着、常用命令、限制和排障。",
            fileName = "Linodx-安卓终端使用总教程.md",
            body = ANDROID_TERMINAL_GUIDE.trimIndent(),
            available = true,
        ),
        HelpDocument(
            id = "apk-workflow",
            title = "APK 工作流文档",
            summary = "后续会补齐解包、修补、重打包和签名的完整流程。",
            fileName = "Linodx-APK-工作流文档.md",
            body = "这篇文档的框架已经预留，后续会补成完整教程。",
            available = false,
        ),
        HelpDocument(
            id = "agent-automation",
            title = "AI 自动化编程文档",
            summary = "后续会补齐 AI 如何调度工具、终端、工作区和前端预览。",
            fileName = "Linodx-AI-自动化编程文档.md",
            body = "这篇文档的框架已经预留，后续会补成完整教程。",
            available = false,
        ),
    )

    fun documentFor(id: String): HelpDocument =
        documents.firstOrNull { it.id == id } ?: documents.first()
}

private val ANDROID_TERMINAL_GUIDE = """
# Linodx 安卓终端使用总教程

## 1. 这篇文档是干什么的

这是一篇专门给 Linodx 安卓终端准备的长教程。它不是一句两句的提示，也不是只告诉你点哪里，而是把终端为什么这样设计、两个后端分别做什么、你应该怎么输入命令、AI 会怎么附着到终端、哪些命令适合在 Android PTY 里跑、哪些命令应该交给 Termux Runner、哪些命令目前不适合、卡住时怎么排查，全部写清楚。你可以把它当作这套手机端 CLI 编程环境的说明书。

Linodx 里的“安卓终端”现在不是一个摆设，而是两个能力层叠起来的系统：

1. Android PTY  
这是更像电脑命令行的持续交互会话。它会保留当前目录、保留部分 shell 上下文、可以连续跑 `cd`、`pwd`、`ls`、`echo`、`git status` 这种线性命令，适合你像平时敲 CLI 一样使用，也适合 AI 逐步探查当前目录和工程结构。

2. Termux Runner  
这是连接 Termux 的真实工具链通道。它适合跑你手机上真正的开发命令，比如 `./gradlew assembleDebug`、`node xxx.js`、`python xxx.py`、`apktool`、`jadx`、`rg`、`unzip` 等等。它更偏“实战工具链执行”，尤其适合编译、构建、解包、批处理。

你可以把它理解成这样：

- Android PTY 更像“交互桌面 shell”
- Termux Runner 更像“带完整工具链的执行后端”

这两个后端都已经接入 Linodx 的终端页，并且 AI 会跟着当前终端会话的后端工作。也就是说，你把当前会话切到 Android PTY，AI 调终端时就优先走 Android PTY；你把当前会话切到 Termux Runner，AI 调终端时就优先走 Termux 通道。

## 2. 先理解终端页面上每个区域

进入“安卓终端”后，你会看到几个主要区域。

### 2.1 顶部状态卡

这里会显示：

- 当前会话标题
- 当前 cwd
- 运行中 / 空闲
- 最近一条命令
- 教程按钮

如果你不知道当前处在哪个目录，第一眼先看 `cwd`。如果 AI 连着工作了几轮，路径可能已经不是你刚打开时的那个目录了，这很正常。

### 2.2 后端切换按钮

这里会有两个核心后端：

- `Android PTY`
- `Termux Runner`

切换后端的作用不是换皮肤，而是换“命令去哪跑”。

#### Android PTY 适合：

- 看目录
- 切目录
- 连续做多步检查
- 让 AI 做线性排查
- 做真正像 CLI 一样的会话式操作

#### Termux Runner 适合：

- 编译 Android 项目
- 跑 Node / Python / Java
- 跑 apktool / jadx / unzip / zipalign / apksigner
- 批量 grep / rg / 脚本处理
- 手机侧正式开发工具链

### 2.3 会话标签

每个终端会话相当于一个独立的命令空间。你可以开多个：

- 一个会话盯当前项目
- 一个会话盯 APK 解包目录
- 一个会话盯 `/sdcard/Download`
- 一个会话专门给 AI 跑任务

会话之间最重要的差别是：

- 它们的 cwd 可以不同
- 它们的后端可以不同
- 它们的输出记录互不干扰

### 2.4 主终端输出区

这块黑底区域就是你真正应该盯着看的地方。你输入的命令、AI 帮你跑的命令、系统提示、标准输出、错误输出，都会流到这里。

颜色大致可以这样理解：

- 青色：命令行本身
- 白色：正常输出
- 红色：错误输出
- 金色：系统提示

### 2.5 底部输入框

这是你手敲命令的地方。敲完点击“运行”，Linodx 就会把命令发给当前会话对应的后端。

### 2.6 Agent Console

这一块不是普通聊天框，它是“让 AI 带着终端干活”的地方。你不是在这里聊闲天，而是在这里给 AI 下任务，比如：

```text
检查当前项目终端环境，确认工作目录，再列出需要修复的 TODO。
```

或者：

```text
先检查当前目录是不是 Android 项目，然后执行构建并把报错整理出来。
```

AI 如果判断需要终端命令，就会附着到当前终端会话。

## 3. 两个后端到底该怎么选

很多人第一次看到两个终端后端，会本能地问一句：那我到底选哪个？

最实用的回答不是一句“看情况”，而是直接按任务来分。

### 3.1 你在做目录探索、项目梳理、上下文检查

优先选 `Android PTY`。

典型命令：

```bash
pwd
ls
cd /sdcard/Download
git status
echo hello
```

为什么？

因为 Android PTY 是持续 shell。你前面 `cd` 过哪里，后面就会记住；你在一个会话里连续敲五条命令，它们是带上下文的。这种体验更像电脑上的 CLI。

### 3.2 你在做编译、脚本、构建、解包、真实工具链执行

优先选 `Termux Runner`。

典型命令：

```bash
./gradlew assembleDebug
node index.js
python main.py
apktool d app.apk
jadx -d out app.apk
rg MainActivity
```

为什么？

因为这些命令依赖 Termux 的实际工具链，Android PTY 并不天然拥有完整的 Termux 包环境。它更像一个持续交互 shell，而不是 Termux 全家桶本体。

### 3.3 你要让 AI 干活

你先决定当前会话应该是什么后端，再给 AI 发任务。

例如：

- 想让 AI 先排查目录结构、看代码树、逐步检查，就切 `Android PTY`
- 想让 AI 编译、跑脚本、跑 apktool，就切 `Termux Runner`

AI 不是凭空猜你的意图，它会优先跟随当前终端会话。

## 4. 最常用的入门命令

这一节不讲抽象概念，直接讲你能马上敲什么。

### 4.1 查当前位置

```bash
pwd
```

这是第一条命令。只要你怀疑自己当前路径不对，就敲它。

### 4.2 看当前目录有哪些文件

```bash
ls
```

如果想更详细，可以继续尝试：

```bash
ls -la
```

### 4.3 切目录

```bash
cd /sdcard
cd /sdcard/Download
cd /storage/emulated/0
```

注意：如果你是在 Android PTY 里切目录，这个 cwd 是会保留的；后面再敲 `pwd` 时会看到已经切过去了。

### 4.4 查看仓库状态

```bash
git status
```

如果当前目录不是 git 仓库，它会直接告诉你。这个命令非常适合让 AI 先跑一遍，判断自己是不是站在了正确项目里。

### 4.5 搜代码或文本

```bash
rg MainActivity
rg "TODO"
rg "compose"
```

这个命令在 Termux Runner 里最有价值，因为通常手机上真正完整的 `rg` 是 Termux 提供的。

### 4.6 构建安卓项目

```bash
./gradlew assembleDebug
```

这条命令建议在 `Termux Runner` 后端下使用。

### 4.7 跑 Node 或 Python 脚本

```bash
node index.js
python main.py
python crawler.py
```

这也建议在 `Termux Runner` 下使用。

## 5. AI 应该怎么用这个终端

AI 和你不是两套终端系统。Linodx 的目标就是把它们打成一套。

### 5.1 最推荐的方式

你先手工把当前会话切到正确后端，再在 Agent Console 输入任务。

例如：

```text
检查当前目录是不是 Android 项目。如果是，就列出 build 失败点，并开始修复。
```

或者：

```text
先看当前 APK 工作区里都有哪些文件，再找 html、js、css 资源，最后把能预览的入口列出来。
```

### 5.2 AI 什么时候适合用 Android PTY

当任务偏“连续探索”时特别合适：

- 一步一步看目录
- 跳路径
- 检查几个文件位置
- 逐步验证工作区和终端有没有对齐
- 需要连续保留上下文的 shell 工作

### 5.3 AI 什么时候适合用 Termux Runner

当任务偏“工具链执行”时更合适：

- 构建
- 解包
- 跑脚本
- 跑大型搜索
- 安装工具
- 执行 Node / Python / Java 相关命令

### 5.4 给 AI 下任务的写法

不要只写一句“帮我看看”。最好给 AI 明确动作。

推荐写法：

```text
先确认当前 cwd，再列出当前目录文件；如果是 Android 项目，继续执行 ./gradlew assembleDebug，把第一处报错整理出来。
```

```text
先检查当前终端后端和当前工作区是否一致，再搜索 MainActivity，最后把相关文件列出来。
```

```text
在当前 APK 工作区里寻找 html、js、css 资源入口，如果存在 web 页面就整理出预览路径。
```

这样的任务，AI 才更容易真正借助终端执行，而不是只停留在聊天文字层面。

## 6. Android PTY 能敲哪些命令

这一节很重要，因为你明确要求“能敲哪些，不能敲哪些”，所以这里给你一个工程化结论。

### 6.1 Android PTY 当前最适合的命令类型

它最适合线性 shell 命令，尤其是这些：

- `pwd`
- `ls`
- `ls -la`
- `cd xxx`
- `echo xxx`
- `mkdir`
- `rm`、`cp`、`mv` 这种基础 shell 操作
- `git status`
- `git diff`
- `cat`
- `find`
- 读取普通文本输出的脚本

### 6.2 Android PTY 可以做但不一定最优的命令

- `sh script.sh`
- 一些短小的 shell 管道
- 不依赖复杂 TTY 能力的命令
- 不依赖 Termux 特有包管理环境的命令

### 6.3 Android PTY 当前不建议作为主战场的命令

以下这些命令，更建议你切到 `Termux Runner`：

- `./gradlew assembleDebug`
- `apktool`
- `jadx`
- `python`
- `node`
- `npm`
- `pip`
- `rg`
- `java`
- `apksigner`
- `zipalign`

原因很简单：这些命令依赖的不是“有个 shell 就行”，而是依赖完整工具链和手机端开发环境。

### 6.4 Android PTY 当前不适合的程序类型

这部分一定要说明白。

目前这层虽然是持续交互 shell，但它还不是一个完整桌面级 PTY 仿真器，所以以下程序类型不建议你拿它当主入口：

- `vim`
- `nano`
- `top`
- `htop`
- 交互式 Python REPL
- curses / ncurses 全屏程序
- 会频繁重绘屏幕的复杂终端 UI

不是说完全百分之百不能跑，而是即便跑起来，显示和输入体验也不一定理想。这类程序后面如果继续增强原生 PTY 仿真，可以再扩大支持范围。

## 7. Termux Runner 能敲哪些命令

如果你要把手机当成真正开发机，这一节最关键。

### 7.1 构建类

```bash
./gradlew assembleDebug
./gradlew test
./gradlew clean
```

### 7.2 脚本类

```bash
node index.js
node server.js
python main.py
python tool.py
java -version
```

### 7.3 搜索和处理类

```bash
rg MainActivity
rg "TODO"
unzip app.apk -d out
zip -r out.zip out
```

### 7.4 APK / 逆向链路里的工具类

```bash
apktool d app.apk -o app_src
apktool b app_src -o rebuilt.apk
jadx -d out app.apk
apksigner sign --ks xxx.jks rebuilt.apk
zipalign -f 4 in.apk out.apk
```

这些都更适合放在 Termux Runner 下执行。

## 8. 一套推荐工作流

这里给你一套非常适合手机编程助手的标准工作流。

### 8.1 项目检查流

1. 切到 `Android PTY`
2. 执行 `pwd`
3. 执行 `ls`
4. 执行 `git status`
5. 确认目录没问题后，在 Agent Console 输入：

```text
检查当前项目结构，列出关键模块，然后把接下来需要修的点做成 TODO。
```

### 8.2 构建排错流

1. 切到 `Termux Runner`
2. `cd` 到项目目录
3. 执行：

```bash
./gradlew assembleDebug
```

4. 如果失败，再把报错交给 AI：

```text
根据当前终端报错修复构建问题，必要时继续运行构建命令直到通过。
```

### 8.3 APK 工作流

1. 接入 APK 或已安装应用
2. 切到 `Termux Runner`
3. 跑解包、搜索、重打包相关命令
4. 需要看目录、快速切路径时，再回 `Android PTY`

### 8.4 前端预览工作流

1. AI 先在工作区生成 html / css / js
2. 你在资源工作台直接点入口文件预览
3. 如果要调整路径和资源组织，用终端配合：

```bash
ls
find .
rg "index.html"
```

## 9. 终端和工作区是怎么联动的

Linodx 不是把终端和文件管理拆开做的，它们应该是联动的。

### 9.1 会话 cwd 会跟工作区靠拢

当你已经打开一个工作区时，新开的终端会尽量继承当前项目路径，而不是把你丢到一个完全无关的位置。

### 9.2 AI 跑终端时会附着当前会话

这意味着你可以在终端页盯着输出，而不是 AI 在背后悄悄跑一堆命令，你完全看不到。

### 9.3 资源工作台和终端是互相服务的

- 终端帮你探查目录、构建、搜索
- 资源工作台帮你看文件树、编辑文件、预览前端页面

## 10. 现在最常见的故障和怎么排

### 10.1 点运行没反应

先看三件事：

1. 当前会话是不是选对后端
2. Termux 有没有安装
3. `RUN_COMMAND` 权限是不是已经授予

### 10.2 Termux Runner 能打开，但命令跑不起来

大概率检查：

- Termux 是否首启过
- `allow-external-apps=true` 是否已经写进 `~/.termux/termux.properties`
- 是否执行过初始化脚本

### 10.3 Android PTY 路径不对

直接先敲：

```bash
pwd
```

再：

```bash
cd /sdcard
ls
```

### 10.4 AI 调了终端但结果不对

先确认当前终端后端。很多时候不是 AI 坏了，而是你当前会话停在了不合适的后端上。

### 10.5 构建命令报找不到工具

这类几乎都应该去 `Termux Runner`，而不是 Android PTY。

## 11. 一份非常实用的命令清单

### 11.1 每次开工先敲

```bash
pwd
ls
git status
```

### 11.2 看搜索

```bash
rg MainActivity
rg "TODO"
rg "compose"
```

### 11.3 构建

```bash
./gradlew assembleDebug
```

### 11.4 前端

```bash
find . -name "*.html"
find . -name "*.js"
find . -name "*.css"
```

### 11.5 APK

```bash
apktool d app.apk -o app_src
jadx -d out app.apk
```

## 12. 最后给你的使用建议

如果你想把 Linodx 真正当成“手机上的 Codex / Claude Code / 编程代理终端”，那最稳的习惯是：

1. 先选后端，再下命令  
不要命令发出去以后才发现自己还停在不适合的后端。

2. 先 `pwd`，再开工  
路径错了，后面所有操作都会歪。

3. 探索走 Android PTY，工具链走 Termux Runner  
这条经验能帮你少踩很多坑。

4. 给 AI 下任务时写成动作链  
别只写“帮我修一下”，要写“先检查什么，再执行什么，最后输出什么”。

5. 终端输出要盯着看  
因为它不是背景装饰，而是你和 AI 的真实工作现场。

如果你后面继续增强这套系统，最值得往前推的方向有三个：

- 更强的原生 PTY 仿真
- 更完整的 Termux 工具链自检
- 更细的 AI 终端策略，让 AI 能自动判断当前任务更适合 Android PTY 还是 Termux Runner

这就是目前 Linodx 安卓终端的第一篇完整说明书。后面两篇文档再继续补上，整个手机编程助手的“终端、工作区、APK、AI 自动化”体系就会越来越完整。
"""

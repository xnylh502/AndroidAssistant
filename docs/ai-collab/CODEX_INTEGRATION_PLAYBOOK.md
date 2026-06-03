# Codex 接线整合说明

这份文档是 Gemini 改完视觉之后，Codex 接手整合时的操作说明。目标是形成互补关系：

- Gemini 负责美术、视觉、前端体验升级
- Codex 负责把这些视觉成果稳稳接到现有 AndroidAssistant 的真实逻辑上

## 1. 协作分工

### Gemini 负责
- 主题升级
- 页面重新排版
- 视觉组件拆分
- 更高级的卡片、面板、输入区、标签、终端皮肤
- 局部动效、玻璃质感、层次优化

### Codex 负责
- 保持行为正确
- 检查 callback 没断
- 检查 ViewModel 状态有没有丢
- 检查 agent / tool / terminal / workspace / preview / settings 的交互是否仍然可用
- 把 Gemini 用的局部 UI 状态接回真实状态
- 修适配、修边界、修横竖屏、修性能

## 2. Gemini 输出完成后，Codex 的接手顺序

### 第一步：读 Gemini 的变更说明

优先阅读：
- `GEMINI_VISUAL_CHANGESET.md`
- 新增的 theme / token / UI 组件
- 所有被改过的 screen 文件

重点看三件事：
- 哪些改动是纯 UI
- 哪些地方只是用了临时状态
- 哪些地方 callback 还在但事件链没接完整

### 第二步：先保视觉，再修逻辑

不要一上来就大回退。

优先策略：
1. 保留 Gemini 的视觉结构
2. 将真实状态重新接回去
3. 只在必要时对视觉做轻微工程化调整

### 第三步：逐页验功能

按这个顺序验：
1. 聊天页
2. 安卓终端页
3. 代码空间
4. 资源工作台
5. 前端预览
6. 设置页

每页至少检查：
- 点击是否有效
- 入口是否还在
- 状态是否同步
- 滚动是否正常
- 深色主题下可读性是否正常

## 3. Codex 接线时最容易出问题的地方

### 聊天页
- 发送按钮被换皮后 callback 丢失
- 输入区高度变化导致键盘遮挡
- 模型和权限入口变成纯展示

### 安卓终端
- 终端主面板被视觉容器裁剪
- 会话 tabs 改完后 current session 状态没同步
- Agent Console 看起来在，但没发到真实任务链

### 资源工作台 / 代码空间
- 文件条目视觉重构后，点击事件没传到真实 open / preview 逻辑
- 预览卡片看起来对，但没有绑定 preview state
- 路径条和 breadcrumb 只剩 UI，没有跳转

### 设置页
- 表单项被包了一层以后，状态写不回设置仓库
- 模型 provider 选择项样式升级后失去真实值绑定

## 4. 最推荐的接线方法

### 方法 A：保留旧参数接口

如果 Gemini 重做了 composable，Codex 最优先做法是：
- 保留原参数
- 在新 UI 壳里继续调用旧 callback
- 不重新发明状态流

### 方法 B：做薄适配层

当 Gemini 的视觉结构和旧布局差异太大时：
- 新建一个小适配 composable
- 只做 UI state 到真实 state 的映射
- 不把业务逻辑塞进视觉组件内部

### 方法 C：先通主链

如果某个页面改得很漂亮但功能有多处未接完：
- 先打通关键主流程
- 次级动画和修饰放到后面

## 5. Codex 最终交付标准

Codex 接手完以后，应满足：
- Gemini 的视觉升级大部分被保留
- 现有核心工作流全部可用
- 没有把界面打回朴素工程样式
- 结构比之前更清晰
- 后续再让 Gemini 迭代，也仍然能继续合作

## 6. 推荐给 Gemini 的一次性投喂方式

把下面这三份一起发给 Gemini：
- `docs/ai-collab/GEMINI_VISUAL_BRIEF.md`
- `docs/ai-collab/VISUAL_SAFE_BOUNDARIES.md`
- `HANDOFF.md`

然后再补一句：

“你只负责视觉升级，不要改系统提示词、工具链、ViewModel 语义、文件系统语义和模型路由。你改完后输出 GEMINI_VISUAL_CHANGESET.md，我会再让 Codex 接手把你的美术稳稳接回真实逻辑。”

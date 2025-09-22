LangChain4j + Spring Boot 3.5 + Ollama (qwen3:4b)

说明
- 使用 Spring Boot 3.5 + LangChain4j 验证本地 Ollama 大模型。
- 目标模型：`qwen3:4b`（需提前在本机通过 Ollama 拉取）。
- 通过控制台日志打印流式 token（边生成边输出）。

准备
1) 安装并启动 Ollama（https://ollama.com/）
2) 拉取模型：
   ```bash
   ollama pull qwen3:4b
   # 可选：启动模型（若未显式启动也会按需加载）
   ollama run qwen3:4b
   ```
3) 确保 Ollama 默认监听 `http://localhost:11434`。

运行
- 使用 Maven：
  ```bash
  mvn spring-boot:run
  ```

前端演示页面
- 打开浏览器访问：`http://localhost:8080/`
- 特色：
  - 多轮对话：自动生成并持久化 `sessionId`（本地存储），保持上下文
  - 流式展示：消息区逐 token 渲染，同时“完整响应”区域在完成后展示最终文本
  - 主题切换：右上角“主题”按钮支持亮/暗主题
  - 新会话：点击“新会话”重置对话（并清理后端会话内存）
- 智能体（ReAct）演示：下半部分“运行智能体”将调用 `/api/agent/stream`，实时展示 plan/step/thought/action/observation/reflection 等事件，并输出最终结果与判定
  - 控制面板：
    - 工具开关：文件/Shell 可单独开关
    - 温度：0–2 可调，覆盖本次运行
    - 系统提示词：影响规划、反思与最终回答风格
    - 高危命令确认：默认需用户确认，也可勾选自动允许
  - 导出报告：可下载本次智能体执行的日志与最终结果

接口
- GET `/api/chat?prompt=你好，做个自我介绍`
  - 返回最终汇总文本
  - 同时在应用日志中按 token 打印流式输出

- GET `/api/chat/stream?prompt=你好，做个自我介绍`（SSE）
  - `Content-Type: text/event-stream`
  - 支持多轮对话：需携带 `sessionId` 以维持上下文
  - 实时推送事件：`event: token` 对应每个生成的 token；结束时 `event: done`；异常 `event: error`
  - 示例：
    ```bash
    SID=$(uuidgen || echo 123)
    curl -N "http://localhost:8080/api/chat/stream?sessionId=$SID&prompt=你好，做个自我介绍"
    ```

- GET `/api/agent/stream?task=...&sessionId=<uuid>`（SSE，ReAct 智能体）
  - 事件流：`plan`、`step`、`thought`、`action`、`observation`、`reflection`、`result`、`judge`、`done`、`error`
  - 工具能力：
    - 文件：`file.list`、`file.read`、`file.write`
    - Shell：`shell.exec`（检测高危命令，将在输出中给出 `WARNING` 提示）
  - 可选参数：
    - `tools=file,shell`：限制可用工具（缺省为全开）。也支持直接动作名如 `file.read`
    - `temperature=0.7`：临时覆盖模型温度（仅本次运行）
    - `systemPrompt=...`：系统提示词，影响 ReAct 的思考/反思/总结
    - `autoConfirm=true|false`：高危命令是否自动放行（默认 false）
  - 示例：
    ```bash
    SID=$(uuidgen || echo 123)
    curl -N "http://localhost:8080/api/agent/stream?sessionId=$SID&task=在项目根目录创建一个名为 NOTES.md 的文件，写入一段 50 字以内的自述，然后列出项目根目录。"
    ```
  - 高危命令确认：当检测到高危命令时，后端将发送 `confirm` 事件并挂起等待。前端或其它客户端需调用：
    - `GET /api/agent/confirm?token=<token>&allow=true|false`

配置
- `src/main/resources/application.yml`
  ```yaml
  ollama:
    base-url: http://localhost:11434
    model: qwen3:4b
    # temperature: 0.7

  # 模型行为配置
  model:
    behavior:
      # 为所有系统提示词增加前缀（可为空）
      systemPromptPrefix: ""
      # Qwen3 无思考指令控制（仅对 Qwen* 模型生效）
      qwenNoThinkEnabled: true
      qwenNoThinkToken: "/no_think"
      # 默认系统提示词，可按需调整
      assistantSystem: "You are a helpful assistant."
      reactDeciderSystem: "You are a ReAct agent deciding the next action."
      reflectorSystem: "You are a critical thinker reflecting on the previous observation."
      judgeSystem: "You are a strict evaluator."
  ```

项目结构
- `OllamaProperties` 读取 `ollama.*` 配置
- `ModelsConfig` 创建 `StreamingChatLanguageModel` 与 `ChatLanguageModel`
- `ChatController` 暴露 `/api/chat` 与 `/api/chat/stream`；流式打印日志，并通过 `sessionId` 维护对话
- `ChatSessionMemoryStore` 用于按会话（内存）保存近期消息窗口

注意
- 首次调用会触发模型加载，时间可能较长。
- 如需中文更贴合的回答，可适当降低/调整 `temperature`。

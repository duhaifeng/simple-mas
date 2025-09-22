# langchain4j-learn 项目结构

```
langchain4j-mas-demo/
├── pom.xml                                    # Maven项目配置文件，定义项目依赖和构建配置
├── README.md                                  # 项目说明文档
└── src/                                       # 源代码目录
    └── main/                                  # 主要源代码目录
        ├── java/                              # Java源代码目录
        │   └── com/                           # 基础包目录
        │       └── example/                   # 示例包目录
        │           └── mas/                   # mas演示应用包
        │               ├── Application.java   # 应用程序入口类，Spring Boot应用启动类
        │               ├── agent/             # Agent相关类目录
        │               │   ├── AgentOrchestrator.java  # Agent编排器，协调多个Agent的工作流程
        │               │   ├── ConfirmationHub.java    # 确认中心，处理用户确认逻辑
        │               │   ├── JudgeService.java       # 判断服务，评估Agent执行结果
        │               │   ├── PlannerService.java     # 规划服务，为Agent创建执行计划
        │               │   └── dto/                    # 数据传输对象目录
        │               │       ├── Plan.java           # 计划数据对象，表示Agent执行计划
        │               │       └── PlanStep.java       # 计划步骤数据对象，表示计划中的单个步骤
        │               ├── config/                     # 配置类目录
        │               │   ├── ModelBehaviorProperties.java  # 模型行为属性配置类
        │               │   ├── ModelsConfig.java       # 模型配置类，配置LLM模型
        │               │   └── OllamaProperties.java   # Ollama属性配置类，配置Ollama模型参数
        │               ├── service/                    # 服务类目录
        │               │   └── ChatSessionMemoryStore.java  # 聊天会话内存存储服务，管理会话状态
        │               ├── tools/                      # 工具类目录
        │               │   ├── FileToolService.java    # 文件工具服务，提供文件操作功能
        │               │   └── ShellToolService.java   # Shell工具服务，提供命令行操作功能
        │               ├── util/                       # 实用工具类目录
        │               │   ├── JsonUtils.java          # JSON工具类，提供JSON处理功能
        │               │   └── ModelPromptUtil.java    # 模型提示工具类，处理模型提示信息
        │               └── web/                        # Web控制器目录
        │                   ├── AgentController.java    # Agent控制器，处理Agent相关的HTTP请求
        │                   └── ChatController.java     # 聊天控制器，处理聊天相关的HTTP请求
        └── resources/                         # 资源文件目录
            ├── application.yml                # 应用配置文件，Spring Boot应用的配置信息
            └── static/                        # 静态资源目录
                └── index.html                 # 应用首页HTML文件
```

## 项目相关目录说明

本项目是基于langchain4j的Java演示应用，使用Spring Boot框架构建。主要实现了基于Agent的智能对话系统，包含以下核心组件：

### 核心组件

1. **Agent系统**：
   - `AgentOrchestrator`：Agent编排器，协调多个Agent的工作流程
   - `PlannerService`：规划服务，为Agent创建执行计划
   - `JudgeService`：判断服务，评估Agent执行结果
   - `ConfirmationHub`：确认中心，处理用户确认逻辑

2. **配置系统**：
   - `ModelsConfig`：模型配置类，配置LLM模型
   - `OllamaProperties`：Ollama属性配置类，配置Ollama模型参数
   - `ModelBehaviorProperties`：模型行为属性配置类

3. **工具系统**：
   - `FileToolService`：文件工具服务，提供文件操作功能
   - `ShellToolService`：Shell工具服务，提供命令行操作功能

4. **Web接口**：
   - `AgentController`：Agent控制器，处理Agent相关的HTTP请求
   - `ChatController`：聊天控制器，处理聊天相关的HTTP请求

5. **辅助工具**：
   - `ChatSessionMemoryStore`：聊天会话内存存储服务，管理会话状态
   - `JsonUtils`：JSON工具类，提供JSON处理功能
   - `ModelPromptUtil`：模型提示工具类，处理模型提示信息
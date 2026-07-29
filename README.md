# FileMate（Android 前端）

> 后端实现人员请从 [FileMate 后端开发文档](docs/backend/README.md) 开始阅读。该文档包含技术选型、开发计划、REST/SSE 契约、Android 对接方案、MySQL 建表脚本和部署验收要求。

这是从单文件 Compose 视觉原型发展出的 Android 本地前端工程。已经包含本地文件管理闭环，以及按照 `docs/backend/openapi.yaml` 实现的 Spring Boot 网络对接层。

## 当前包含

- Kotlin + Jetpack Compose + Material 3
- 单 Activity 与 Navigation Compose
- 首页、时间线、收件箱、回收站、我的、Agent 输入页
- 日间/夜间主题与语义化颜色
- 支持系统字体缩放的基础布局
- Room 文件索引、活动记录、目录授权和安全回收站
- SAF 目录选择、递归扫描与 WorkManager 每日校准
- 可选完整文件管理权限与共享存储扫描（默认仍为 SAF）
- 首页、时间线、收件箱、最近文件和收藏的真实数据库状态
- 本地文件名/备注/分类搜索与系统语音输入
- 文件打开、分享、收藏、备注、重命名和标记已处理
- App 私有安全回收区、恢复与永久删除确认
- 大文件排行、SHA-256 精确重复检测
- ZIP 中央目录安全预览（限制 5000 个条目和 2 GB 文件大小）
- Android Keystore 加密保存自带 DeepSeek API Key
- Retrofit/OkHttp 后端客户端、统一响应与错误处理
- 固定账号登录、访客会话、JWT 加密保存与 401 自动刷新
- 对话、消息分页、SSE 流式消息、附件上传和解析状态查询
- Agent 非流式回答、操作计划确认、本地执行和结果回传
- Android 10（API 29）起步的工程配置
- Debug 允许本地 HTTP，Release 默认禁止明文流量

## 目录结构

```text
app/src/main/java/com/example/filemanageragent/
├─ data/local/            Room 数据库、实体和 DAO
├─ data/remote/           Retrofit 契约、网络客户端和远程数据模型
├─ data/repository/       本地仓库与后端仓库
├─ data/scanner/          SAF 文件扫描器
├─ data/security/         API Key 加密存储
├─ domain/model/          领域模型
├─ navigation/            路由与导航图
└─ ui/
   ├─ feature/            按页面拆分的功能 UI
   ├─ theme/              颜色、字体与主题
   └─ FileManagerApp.kt   App Scaffold
```

## 下一步建议

1. 确定正式包名并替换 `com.example.filemanageragent`。
2. 在 Android Studio 中同步依赖并执行真机 SAF/回收站验证。
3. 启动 Spring Boot 后端并按下方说明配置客户端地址。
4. 根据真机文件提供方差异补充移动、重命名和恢复兼容性测试。
5. 后续版本增加相似版本识别、智能重命名和文档正文搜索。

## 本地运行

使用 Android Studio 打开项目，等待 Gradle 同步后运行 `app`。默认接口地址为：

```text
http://10.0.2.2:8080/api/v1/
```

它适用于 Android 模拟器访问电脑上的本地后端。真机测试时，在项目根目录的 `gradle.properties` 中增加：

```properties
FILEMATE_API_BASE_URL=http://电脑局域网IP:8080/api/v1/
```

云测试阶段改为 HTTPS 地址，例如：

```properties
FILEMATE_API_BASE_URL=https://你的测试域名/api/v1/
```

地址必须以 `/` 结尾；代码也会在缺少时自动补全。Debug 版本允许连接本地 HTTP，Release 版本默认禁止明文流量。

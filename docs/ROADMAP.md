# YouChat IM 功能路线图（P0–P4）

本文档用于跨对话记录 YouChat IM（`youchat-server` + `youchat-client`）的当前架构现状与按优先级排列的功能清单。每完成一项后请同步勾选对应条目。

## 项目现状速览（跨对话上下文锚点）

- **后端仓库**：`LingHunHuaShi/youchat-server`
  - 技术栈：Java 21 + Spring Boot 3.3.3、Maven
  - 存储/缓存：可插拔存储连接器（`firestore` / `mysql` / `memory`）+ 缓存连接器（`memory` / `redis`）
  - 协议：单端口 HTTP REST + WebSocket（`/api/ws`）
- **客户端仓库**：`LingHunHuaShi/youchat-client`
  - 技术栈：Kotlin Multiplatform (KMP) + Compose Multiplatform (CMP) + Ktor + kotlinx.serialization
  - 平台：Android + iOS 双端（`:composeApp` 共享业务与 UI，`iosApp/` SwiftUI 宿主工程）
  - CI/CD：GitHub Actions 滚动 `latest` Release 自动覆盖打包 Android APK 与 iOS IPA（同时支持 `v*` 正式版本标签）
- **线上环境（Google Cloud Starter Tier）**
  - GCP 项目：`calm-spanner-d61wv`（区域 `us-west2`）
  - 数据库：Firestore Enterprise 命名库 `youchat-db`（已审计并发布默认拒绝客户端直连的安全规则 `firestore.rules`）
  - 服务：Cloud Run `youchat-server`
  - 自定义域名：`https://youchat-im.cloud.run`（WebSocket：`wss://youchat-im.cloud.run/api/ws`）
  - 默认域名：`https://youchat-server-821306830020.us-west2.run.app`（仍有效）

---

## P0 — 安全基线与工程地基（已完成 ✅）

- [x] 移除仓库硬编码 RSA 私钥/公钥，改为运行时自动生成并持久化到存储层（`_system_config/jwt_rsa_keypair`）
- [x] 密码升级为 BCrypt 哈希存储 + 参数合法性校验
- [x] 鉴权与防越权加固（`@AuthFilter` 严格验签、`AuthContext` 清理、所有写操作绑定 Token UID）
- [x] Access Token + Refresh Token 双令牌机制、刷新轮换与登出吊销
- [x] 图形验证码防刷 + 登录/注册/验证码接口 IP 限流与错误保护
- [x] 可插拔存储/缓存连接器（Firestore / MySQL / Memory + Memory / Redis）
- [x] 客户端迁移为 Android + iOS 双端 KMP/CMP 架构并配置 GitHub Actions 滚动打包 APK/IPA
- [x] 后端部署至 Cloud Run 并绑定 `https://youchat-im.cloud.run`

---

## P1 — IM 最小可用闭环（核心已完成 ✅，剩余收尾项）

- [x] 验证码获取、邮箱注册、登录、会话持久化与自动刷新 Token、退出登录
- [x] 个人资料查看/编辑、修改密码、用户搜索（UID / 邮箱 / 昵称）
- [x] 好友完整闭环：搜索申请、收到/发出申请列表、同意/拒绝、好友列表、删除好友
- [x] 单聊会话管理：创建/打开私聊、会话列表（摘要/未读数/排序）、已读游标上报
- [x] 可靠消息收发：单端口 WebSocket 握手鉴权 + 心跳 + 断线重连 + `afterSeq` 差量补拉 + `beforeSeq` 历史分页 + `clientMsgId` 幂等去重 + 服务端严格递增 `seq` + ACK + HTTP 降级发送
- [x] 客户端本地缓存（会话/联系人/消息/草稿）、发送中/失败重试状态、Emoji 快捷输入、服务器地址配置
- [ ] CI 编译提速：移除 `compose.materialIconsExtended`（替换 9 个扩展图标为轻量内联 `ImageVector`）并在 Actions 缓存 `~/.konan`
- [ ] 后端仓库 `youchat-server` 改动整理并推送到 GitHub
- [ ] Android APK / iOS IPA 真机端到端回归（注册 → 登录 → 加好友 → 实时聊天 → 离线补拉）

---

## P2 — 完整 IM 核心体验（待实现）

- [ ] 群聊全流程（建群、群资料/公告、邀请/审批、踢人/退群/解散、群主转让/管理员、群成员列表、群消息持久化与 `@提醒`；基于现有 `GroupController` 脚手架补齐）
- [ ] 富媒体消息（图片缩略图/原图、语音录制播放、文件、视频）+ 对象存储预签名直传 + 头像上传裁剪
- [ ] 消息交互增强（撤回、引用回复、单条/合并转发、本地删除、正在输入状态、单聊/群聊已读回执展示）
- [ ] 会话与关系管理增强（置顶、免打扰、清空记录、删除会话、黑名单拉黑、好友备注/分组）
- [ ] 离线推送（APNs + FCM 设备 Token 管理、后台系统通知、未读角标、点击直达会话）
- [ ] 客户端本地存储升级为 SQLDelight / Room KMP（SQLite），支持大消息量分页、本地全文搜索与离线待发队列

---

## P3 — 生产级架构、多端同步与高可用（待实现）

- [ ] 多实例水平扩展与跨实例 WS 消息路由（Redis Pub/Sub / Stream，替换单实例 `memory` 缓存；需升级 GCP 计费或独立 Redis）
- [ ] 多端同时在线与漫游同步（在线设备管理/踢下线、已读/撤回/草稿多端同步、统一 Sync 游标）
- [ ] 邮箱验证与账号安全（注册邮箱校验、忘记密码重置、异常登录提醒）
- [ ] 可观测性与运维（TraceId 结构化日志、指标监控与告警、数据备份、后端 CI/CD）
- [ ] 发布规范化（Android 正式签名 + R8/ProGuard、iOS 正式证书 + TestFlight、应用内更新检查、正式独立域名）

---

## P4 — 进阶能力（待实现）

- [ ] 实时音视频通话（WebRTC 信令 + STUN/TURN + 1v1 语音/视频通话）
- [ ] 安全隐私进阶（端到端加密 Signal Protocol、阅后即焚、敏感词/内容审核、举报封禁后台）
- [ ] Desktop（macOS/Windows/Linux）与 Web（Wasm/JS）端扩展
- [ ] 生态增强（贴纸/表情包、消息 Reactions、Markdown/代码渲染、AI 助手/摘要机器人）

# Admin Console Revamp + Banner/Notifications - HANDOFF

> 2026-06-20。目标:改进管理后台 + 新增全局 Banner 与系统通知公告。方向已与用户逐项确认(见下「已定决策」)。
> 本档记录现状基线、六大工作块的实现落点与编码红线;细粒度勾选清单见 TODO.md。

## 已定决策(用户确认)

1. **用户状态合并**:`enabled/locked/canceled` 三个正交布尔 → 单一互斥枚举 `UserStatus`(`ACTIVE/DISABLED/LOCKED/CANCELED`)。
2. **Token 统计**:复用已有的 `chat_message.metadata` 列(token 已在写入),只做聚合查询,不动写入路径。
3. **公告形态**:全局 Banner + 站内通知中心(未读红点、历史列表、已读状态)。
4. **配置页**:按模块分组折叠 + 顶部搜索 + 单项即时保存,同时保留「整组/全部」批量保存。
5. **风格**:延续 `rounded-lg border border-border/60`、无阴影、少用 Card;主组件用 shadcn-vue。无需数据兼容。
6. **notification 归属**:作为 **push 模块的子模块**(push 已是 outbound 通道,notification = 站内公告/通知)。
7. **公告范围**:admin 后台配置,**全量推送**(全部用户)。目标范围枚举可留扩展位,首版只实现全部。

## 现状基线(调研结论)

- **用户状态**:无枚举。`AttributedUser`(user-api)定义 `isEnabled()/isLocked()/isCanceled()` + `isNormal()`;
  `User.java`(11 字段构造器 + Builder)、`UserEntity.kt`(三个布尔列)、`AttributedUserDetails` 都在这条链上。
  Spring Security 的 `isEnabled` 经 `AttributedUserDetails` 暴露。后台仅有 `PUT /users/{id}/enabled` 与 `/role`。
- **关联数据**:大多已有 `findByUser(userId)` 仓储方法,散在三模块。
  - agent: `ConversationRepository`(有 `countAll`,缺全站分页 `findAll`)、`ChatMessageRepository`、`UserMemoryRepository`。
  - portfolio: `HoldingRepository`、`TransactionRecordRepository`、`DailyPnlRepository`、`WatchlistRepository`(均有 `findByUser`)。
  - security: `InvitationCodeUsageRepository.findAllByUserId`;user 模块 `UserPreferenceEntity`。
- **Token**:`AdvisoryService.kt:166` 已把 `inputTokens/outputTokens/totalTokens/model` 写入 assistant 消息的
  `metadata`(`ChatMessageMetadata`,JSON 列);`ConversationCompactorImpl` 已在读。聚合即可,**无需新写入**。
- **配置**:`AdminConfigController`(`GET /config`、`PUT /config/{key}`、`DELETE /config/{key}`)。
  `ConfigSpecification` **无 category/group 字段**,只有 key/type/default/secret(`AttributedConfigSpecification`)。
  前端 `ConfigView.vue` 全部平铺 + 单个 Save All(逐项串行 PUT + 保存后全量重载)。
- **Banner/公告**:完全没有。仅 vue-sonner 瞬时 toast。i18n admin 块无相关 key。
- **后台页**:`AdminLayout.vue` 侧边栏 5 项(Overview/Users/Config/Invitation/Collection);`UsersView.vue` 无详情、无分页。

## 六大工作块 - 实现落点

### 块 1:UserStatus 合并

- 新建枚举 `UserStatus { ACTIVE, DISABLED, LOCKED, CANCELED }`(user-api,一类一文件)。
- `AttributedUser`:用 `getStatus(): UserStatus` 取代三个布尔方法;`isNormal()` 改为 `status == ACTIVE`。
  Spring Security 派生:`isEnabled = status == ACTIVE`、`isAccountNonLocked = status != LOCKED`(在 `AttributedUserDetails`/实现处收敛)。
- `User.java`:构造器/Builder/equals/hashCode/toString 用单个 `status` 替换三布尔。
- `UserEntity.kt`:三个布尔列 → 单个 `@Enumerated(EnumType.STRING) @Column(name = "status") status: UserStatus`。
- 全量替换读 `enabled/locked/canceled` 的调用点(注册首用户置 ACTIVE、登录策略、`UserManageService` 等)。
- 后端接口:`PUT /users/{id}/enabled` → `PUT /users/{id}/status`(入参 `UserStatus`)。
- 前端:用户行状态用 Badge + 下拉切换,替代 Enable/Disable 按钮。

### 块 2:用户详情 + 关联数据(lampray 风格)

- 新增 `GET /admin/users/{id}` 返回用户详情 + 各类关联数据计数(conversations/holdings/transactions/watchlist/memory/invitation usage)。
- 各关联数据按 userId 分页拉取的 `@AdminApi` 接口(server 层聚合;portfolio/agent 侧按需补 admin 查询方法,prefer 接口 + Impl)。
- 前端:`UsersView` 行可点 → `UserDetailView.vue`(顶部基本信息分区 + 「关联数据」分区,每类一个入口 + 计数)。
- 每类关联数据进入对应**列表查看页**(满足「看数据列表」),分页;表格用 shadcn 风格的 border 行,不堆 Card。

### 块 3:看所有对话(全站)

- `ConversationRepository` 补全站分页 `findAll(pageRequest)`(已有 `countAll`)。
- 新增 `GET /admin/conversations`(分页,可按 userId 过滤)+ `GET /admin/conversations/{id}/messages`(下钻消息明细)。
- 前端:后台新增「对话」页,分页列表 + 进入单会话查看 transcript(复用现有渲染或只读简版)。

### 块 4:Token 统计

- 仓储聚合:按 userId / conversationId / 时间段 SUM `metadata` 内 token。
  注:metadata 是 JSON text 列,聚合优先在应用层对消息求和(避免依赖 DB JSON 函数,保持跨库可移植);若量大再评估落统计列。
- 接口:用户详情页与全站 overview 暴露 token 汇总(today/total 用嵌套结构,遵循 API 约定)。
- 前端:详情页一个 token 用量分区(输入/输出/合计 + 按模型/时间维度)。

### 块 5:配置页重构

- 分组:无后端 category 字段 → 前端按 key 前缀推导分组(`database.`/`server.`/`agent.`/`registration.`/`mail.`/`market.`/`macro.`/`news.`)。
  可在前端维护「前缀 → 分组标题/排序」映射;**避免改后端 ConfigSpecification**(改动面大)。如评审要求,再考虑后端补 `group` 元数据。
- 交互:折叠分区 + 顶部搜索框(按 key/description 过滤);每项独立保存(单 PUT),分区头「保存本组」、页顶「保存全部」。
- secret 字段:占位提示「已设置/未设置」,输入即覆盖,单独保存;不回显原值。
- 复用既有 `PUT /config/{key}`,无需新后端接口。

### 块 6:全局 Banner + 通知中心

- **模块归属(决策点)**:推荐新建 `notification` 模块(`notification-api` + `notification-service`),与 `push`(outbound 邮件通道)区分;
  notification = 站内公告 + 通知中心。若评审倾向轻量,可暂放 server。**落地前在 TODO 勾定**。
- 实体(各自 `@Id`/`created_at`/`updated_at`/`@PrePersist`,无 BaseEntity;时间列 `xxx_at`):
  - `AnnouncementEntity`:`type`(`AnnouncementType: INFO/WARNING/MAINTENANCE`)、`title`、`body`、`enabled`、
    `published_at`、`expires_at`(生效起止)、目标范围(全部/角色)。
  - `AnnouncementReadEntity`:`announcement_id` + `user_id` + `read_at`(已读状态;唯一约束 (announcement_id, user_id))。
- 服务:`AnnouncementProvider`(接口)+ `AnnouncementProviderImpl`;避免 `Service/Manager` 后缀。
- 接口:
  - `@AdminApi`:公告 CRUD + 启停。
  - `@Api`:`GET /announcements/active`(当前生效 Banner)、`GET /announcements`(通知中心历史 + 已读态)、`POST /announcements/{id}/read`。
- 前端:
  - 登录后页面顶部全局 **Banner**(可关闭,按 type 配色,放 App.vue,遵循 navbar 归属约定)。
  - 导航栏铃铛 + 未读红点 → 通知中心(历史列表 + 标记已读)。
  - 后台「公告管理」页(列表 + 编辑表单,shadcn 组件,border 风格)。
  - i18n(en + zh-Hans)补 banner/notification/announcement 文案。

## 块 2/4 分层决策(用户反馈:不要 server 端聚合 Service,不要暴露 Entity)

**反对的做法**:在 server 建 `UserDataService` 直接注入各模块 repository、返回 Entity。
**正确做法**:每个模块在自己的 api/service 层提供**面向 admin 的领域查询**(返回领域模型,非 Entity);
server 只做编排 + View 映射(复用 AdminService 的薄编排风格)。

各模块现状与待补:
- portfolio:`HoldingProvider.listHoldings(userId)` ✅、`PortfolioWatchlistProvider.list(userId)` ✅;
  **交易记录无 provider** → 补 `TransactionProvider`(api 接口)+ impl(返回 `TransactionRecord` 领域模型,需新建领域类)。
- user:`UserPreferenceProvider.getAll(userId): Map` ✅ 够用。
- agent:**无 UserMemory 领域模型/provider** → 补 `UserMemory` 领域类 + `UserMemoryProvider.listForUser`;
  **token 聚合无归处** → 在 agent 加 `ConversationHistory.aggregateTokenUsage(userId)` 或新 `TokenUsageProvider`,
  返回领域级 token 汇总(不暴露 ChatMessageEntity)。
- security:`InvitationCodeProvider.listUsages` 已有(按 code);按 user 用 `InvitationCodeUsageRepository.findAllByUserId`,
  可在 provider 补 `listUsagesByUser(userId)` 返回领域模型。
- server:`AdminUserDataController` 编排上述 provider，映射到 `*View`;`UserDetailView` 聚合计数+token。

## 决策点 / 开放问题

- [ ] notification 的模块归属:新建 `notification` 模块(推荐) vs 放 server。
- [ ] 公告目标范围:仅「全部用户」起步,还是首版即支持按角色定向?(倾向先全部,枚举留扩展)
- [ ] token 聚合:应用层求和(推荐,跨库安全) vs DB JSON 聚合。
- [ ] 关联数据列表的展示组件:统一抽一个分页表格还是各页自管。

## 跨 Agent 协作:per-user 通知(scheduling agent 提供,2026-06-20)

并行的 scheduling agent(`2026-06-20-agent-scheduling-memory-models`)在**本模块**新增了
**per-user 通知**,与你的全局 `Announcement` 互补(用户已确认「新增 per-user 通知表」):

- 已落地(请勿当成你的、也请勿删改):`UserNotification` / `UserNotificationType` /
  `UserNotificationProvider` / `UserNotificationParams`(notification-api);`UserNotificationEntity`
  /`Dao`/`Repository`/`*Impl`(notification-service);`user_notification` 表(已进 baseline)。
  其 `readAt` 为内建已读列(单收件人),不走你的 `announcement_read` 联表。
- **铃铛需聚合两源**:你的 `Announcement`(广播)+ 这边的 `UserNotification`(个人,如定时任务/价格预警触达)。
  请把铃铛设计成可同时展示两类;scheduling agent 会提供 `UserNotificationController`(`GET /notifications`、
  `/notifications/unread-count`、`POST /notifications/{id}/read`、`/notifications/read-all`),未读红点取两者之和。
- ⚠️ 你的 `AnnouncementProviderImpl.kt` 当前引用了未定义的 `ReadBitset`/`readBits`/`EMPTY_BITS`,
  导致 `:push:notification-service` 整体编译失败。scheduling agent 的 `UserNotification*` 文件本身无误,
  等你这边重构落定模块即可恢复绿。

## 编码红线(本次必须遵守,见 .agents/memory/code-style-conventions.md)

- 代码内**英文 + ASCII only**,少用 dash;注释只解释 why,KDoc/JSDoc **多行块**形式。
- `if/for/while` 体**始终带花括号、分行**,禁止单行。
- **Java-style Kotlin**:一类一文件,无顶层函数/属性,工厂入 companion object。
- JPA 实体各自声明 `@Id`/`created_at`/`updated_at`/`@PrePersist`,**无 BaseEntity**;时间点列以 `xxx_at` 命名(参考 `SystemConfigEntity`)。
- 命名避免 `Service/Manager` 后缀,优先角色名;Spring bean 用接口 + `*Impl`。
- 代码体内**不写全限定类名**,一律 import 用简单名;Java 用 JSpecify 标注可空性。
- API:`/api/v1` via `@Api`,admin via `@AdminApi`(`@RolesAllowed("ADMIN")`);`*Controller`,`*Request`/`*View` 放 `model/`。
- 前端:**shadcn-vue 主组件**;少用 Card,用 `rounded-lg border border-border/60`;无阴影;字号按约定(text-xs 仅标签);navbar 只在 App.vue;Money 用 `formatMoney`;instrument 显示 code + type Badge。

## 构建验证

- 后端:`./gradlew compileKotlin compileJava`(可加 `test`)。
- 前端:`pnpm vue-tsc --noEmit`(注意区分既有无关报错)。

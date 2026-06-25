# Admin Console Revamp + Notifications - TODO

> 顺序建议:块 1(状态合并,牵动面最广,先做)→ 块 5(配置页,纯前端为主)→ 块 6(公告,新增独立)→ 块 2/3/4(关联数据,后端聚合 + 前端列表)。
> 每块完成后跑构建验证。

## 块 1:UserStatus 合并 [DONE]

- [x] 新建 `UserStatus` 枚举(user-api,一类一文件):`ACTIVE/DISABLED/LOCKED/CANCELED`
- [x] `AttributedUser`:`getStatus()` 为单一真相源;`isEnabled/isLocked/isCanceled/isNormal` 改为从 status 派生的 default 方法(Spring Security 适配层零改动)
- [x] `User.java`:构造器(11→9 参) + Builder + equals/hashCode/toString 用单 `status`
- [x] `UserEntity.kt`:三布尔列 → `@Enumerated(EnumType.STRING)` 单 `status` 列(含 Builder/lock/toEntity)
- [x] `UserOperator.setStatus(UserStatus)` 取代三 setter;`UserOperatorImpl` 同步
- [x] 调用点:`UserServiceImpl.createUser`(enable→ACTIVE/DISABLED)、`setUserStatus`、`UserOperatorImpl.delete`(CANCELED)、`LoginRegisterService`(激活→ACTIVE)
- [x] `PUT /users/{id}/enabled` → `PUT /users/{id}/status`(新 `UserStatusRequest`);`UserView` 暴露 status
- [x] 前端:`UserVo.status`、`UserStatus` 类型、`adminApi.setUserStatus`、UsersView 状态下拉切换;i18n `admin.userStatus.*`(en + zh-Hans)
- [x] 构建验证:后端 user/security/server 编译绿,前端 vue-tsc 绿

## 块 5:配置页重构(前端为主) [DONE]

- [x] 按 key 第一段前缀分组(agent/database/server/mail/registration/market + other 兜底),GROUP_ORDER 固定顺序
- [x] `ConfigView.vue` 重构:分组折叠分区 + 顶部搜索框(按 key/description 过滤)
- [x] 单项即时保存(单 PUT + refreshItem 局部刷新);分区头「保存本组」+ 未保存计数;页顶「保存全部」
- [x] secret 字段:已设置/未设置标识,输入覆盖,单独保存,不回显;回车即保存
- [x] i18n `admin.configGroups.*` + configSearch/configSaveAll/configSaveGroup/configUnsaved/configSecret*(en + zh-Hans)
- [x] 构建验证:vue-tsc 绿;复用既有 `hover-surface` 样式

## 块 6:全局 Banner + 通知中心

> 决策:notification = push 子模块(`push:notification-api` + `push:notification-service`),已建。
> 跨 agent 协作:并行 scheduling agent 在同模块加了 per-user `UserNotification`(单收件人,自带 readAt),
> 与本块的全局 `Announcement`(广播 + 水位线已读)互补。**铃铛聚合两源,未读数取两者之和。**
> `UserNotificationController`(`/notifications` 系列)由 scheduling agent 提供,本块不建。

### 后端(Announcement 侧)[DONE]
- [x] settings + build.gradle:`push:notification-api` / `push:notification-service` 注册,server 依赖 service
- [x] `AnnouncementType` 枚举(INFO/WARNING/MAINTENANCE)
- [x] `Announcement`(Kotlin 接口,继承 TimeAttributed,对外 `resourceId`)
- [x] `AnnouncementEntity`(双 ID:自增 id + 生成 resourceId;type/title/content/enabled/published_at/expires_at)
- [x] `AnnouncementReadEntity`(每用户一行水位线 `read_until`,不依赖内部 id,存储最省)
- [x] `AnnouncementProvider` 接口(显式字段,无 Params 包装类)+ `*Impl`;Repository(active/published/byResourceId)
- [x] `@AdminApi`:`POST/GET /announcements`、`GET/PUT/DELETE /announcements/{id}`、`PUT /announcements/{id}/enabled`
- [x] `@Api`:`GET /announcements/active`、`GET /announcements`、`GET /announcements/unread-count`、`POST /announcements/{id}/read`、`POST /announcements/read-all`
- [x] 后端编译:notification-service + server 全链路绿

### 前端 [DONE]
- [x] 类型 announcement.ts(AnnouncementVo + UserAnnouncementVo + UserNotificationVo)+ barrel 导出
- [x] notification.service.ts:adminAnnouncementApi(CRUD)+ notificationApi(聚合两源 + 各自 read 端点)
- [x] stores/notifications.ts:聚合 banners/feed/unread,水位线兼容、两源容错(端点缺失→空)、dismissed 持久化
- [x] GlobalBanner.vue + App.vue 顶部挂载(可关闭,按 type 配色,无阴影左边框)
- [x] NotificationBell.vue + AppNavbar 铃铛 + 未读红点(聚合两源)+ 通知中心下拉(历史 + 标记已读 + 轮询)
- [x] AnnouncementsView.vue 后台公告管理(border 行 + Dialog 编辑表单)+ 侧边栏 Megaphone + 路由
- [x] 登出 reset 通知缓存
- [x] i18n `admin.announcement.*` + `notification.*`(en + zh-Hans)
- [x] 前端 vue-tsc 绿 + 后端 server 全链路绿

## 块 2 + 块 4:用户详情 + 关联数据 + Token(一起做,分层重构)

> 关键修正(用户反馈):**不在 server 建 UserDataService 直接注入 repo / 暴露 Entity**。
> 各模块在自己的 api/service 层提供 admin 查询(返回领域模型),server 只编排 + View 映射。

### 后端 - 各模块 provider(返回领域模型)
- [x] agent:`AgentAdminQuery`(api)+ Impl —— `listAllConversations`(给块3用)+ `aggregateTokenUsage(userId)`+ `userAgentStats(userId)`;`TokenUsageSummary`/`UserAgentStats` 领域类;`ChatMessageRepository.findByConversationIds`、`ConversationRepository.findAllPaged`
- [x] agent:`UserMemory` 领域类 + `UserMemoryProvider`(api)+ Impl + 实体 toUserMemory()
- [x] portfolio:`TransactionRecord` 领域类 + `TransactionProvider`(api)+ Impl + 实体 toTransactionRecord();持仓/自选已有 `HoldingProvider.listHoldings`/`PortfolioWatchlistProvider.list`
- [x] user:`UserPreferenceProvider.getAll(userId)` 已够用
- [x] security:`InvitationCodeProvider` 补 `countUsagesByUser(userId)`+ `InvitationCodeUsageRepository.countByUserId`
- [x] agent/portfolio/security 模块编译绿

### 后端 - server 编排层 [DONE]
- [x] `AdminUserDataController`:`GET /admin/users/{id}`(UserView + 计数 + token)+ `/holdings`/`/transactions`/`/watchlist`/`/memory`/`/preferences` 列表端点
- [x] View:`UserDetailView`/`UserDataCountsView`/`TokenUsageView`(已建)+ `HoldingView`/`TransactionView`/`WatchlistItemView`/`UserMemoryView`/`UserPreferenceView`(映射领域模型,非 Entity) + `UserAgentStats`
- [x] server 全链路编译绿

### 前端 [DONE]
- [x] 类型 user-data.ts(HoldingVo/TransactionVo/WatchlistItemVo/UserMemoryVo/UserPreferenceVo/UserDetailVo)+ barrel 导出
- [x] adminApi.userDetail/userHoldings/userTransactions/userWatchlist/userMemory/userPreferences
- [x] `UserDetailView.vue`:用户信息 + token 分区 + 关联数据计数入口(点击跳列表)
- [x] 列表页:`UserHoldingsView`/`UserTransactionsView`/`UserWatchlistView`/`UserMemoryView`(border 行,不堆 Card)
- [x] `UsersView` 行可点跳详情(`admin-user-detail`路由+`cursor-pointer`+`@click.stop`防冲突)
- [x] 路由:`users/:userId`(详情)+ `users/:userId/holdings`等
- [x] i18n `admin.userDetail.*`(en + zh-Hans)
- [x] vue-tsc 绿

## 块 3:看所有对话(全站) [DONE]

- [x] `ConversationRepository.findAllPaged(pageRequest)` 全站分页(已建)
- [x] `AgentAdminQuery.listAllConversations`(领域模型)(已建)
- [x] `AdminConversationController`:`GET /admin/conversations`(分页)+ `GET /admin/conversations/{id}/messages`(inline 映射 ChatMessage→ChatMessageView)
- [x] 前端:ConversationsView(分页列表)+ ConversationMessagesView(只读 transcript)+ 侧边栏 MessageSquare + 路由
- [x] i18n `admin.conversations`(en + zh-Hans)
- [x] 构建验证:后端 server 绿 + 前端 vue-tsc 绿

## 块 7:数据管理 - 采集数据浏览(用户追加) [DONE]

- [x] `AdminDataController`:`GET /admin/data/instruments`/`/quotes`/`/news`/`/macro`(分页)
- [x] View:`DataInstrumentView`/`DataQuoteView`/`DataNewsView`/`DataMacroView`
- [x] Repository 分页:InstrumentRepository/QuoteRepository/MarketNewsRepository/MacroDataRepository 各加 `findAllPaged`
- [x] UserMemory/UserMemoryView 同步 scheduling agent 的实体重构(name/description/content/type 取代 key/value)
- [x] 前端:DataView(单页 4 tab:标的/行情/资讯/宏观)+ 侧边栏 Database + 路由
- [x] i18n `admin.data`/`admin.dataInstruments`/`dataQuotes`/`dataNews`/`dataMacro`(en + zh-Hans)
- [x] 构建验证:后端 server 绿 + 前端 vue-tsc 绿

## 收尾

- [x] 后端 server 全链路 + 前端 vue-tsc 绿
- [ ] 更新 `.agents/memory/`(user-status 合并、notification 模块、config 分组约定)
- [ ] 归档本 workflow(移入 .workflow/archive/)

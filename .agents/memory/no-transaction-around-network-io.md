---
name: no-transaction-around-network-io
description: Never wrap upstream HTTP/collector calls in @Transactional — it pins a JDBC connection and exhausts the pool
metadata:
  type: feedback
---

# 禁止用 @Transactional 包住网络 I/O(抓取/读路径)

任何会发起上游抓取(`collector.fetch*`、`*Client.get*`、captcha 求解等)的方法**一律不得加 `@Transactional`**。
读路径与定时采集都适用。

**Why:** 事务一开就独占一条 JDBC 连接,直到方法结束。上游 HTTP 很慢(`MarketHttpConfiguration`
响应超时 30s + `RateLimiter` sleep + 被封时 `EastMoneyCaptchaSolver` 重试 20~40s),连接被绑在网络
往返期间,并发上来后 20 条连接(HikariCP `maximumPoolSize=20`)瞬间打满,后续请求等满
`connectionTimeout=30s` 抛 `Connection is not available, request timed out`。这是"连接池耗尽但扩容
解决不了"的真因——连接被慢 I/O 绑架,不是池子太小。曾导致线上 `MarketController.candles`
→ `MarketQueryImpl.dailyCandles` 路径雪崩。

**这类事务本就多余**:写入侧 `CandleRepository.saveCandle`/`QuoteRepository.saveQuote`/`updateExisting`、
`InstrumentRepository.upsertName` 已是 `@Transactional(REQUIRES_NEW)` 独立提交;读取是单条查询;
`open-in-view: false` 且实体读出即转 DTO、无懒加载。外层事务对正确性零贡献。

**How to apply:**
- 读 + 缺失补抓的方法保持非事务(范式见 `MarketQueryImpl.candles()`、`MarketCollectScheduler.collect()`,
  注释均写明 "Intentionally NOT @Transactional")。落库靠各 repository 的 `REQUIRES_NEW` 自提交。
- 抓取后需重读 DB,用普通 auto-commit 查询即可(READ_COMMITTED 能看到刚提交的行),勿为此包事务。
- `@Transactional` 只用于**纯 DB 多语句原子性**且不跨网络的场景:`NewsIngestionImpl.ingest`、
  `WatchlistServiceImpl.*`、`FundHoldingRepository.replaceReportDate`、各 `REQUIRES_NEW` 写。
- 已清理的 6 处:`MarketQueryImpl.dailyCandles/dailyChanges/dailyChangesInRange`、`BoardQueryImpl.refresh`、
  `MacroCollectScheduler.collect`、`NewsCollectScheduler.collect`。
- 排查复发:可把 `database.pool.leak-detection-threshold` 设为 ~20000ms,Hikari 会打印超时持有连接的栈。

关联:[[market-query-strategy]](三级读取与 scheduler 去事务)、[[eastmoney-captcha]](慢路径来源)。

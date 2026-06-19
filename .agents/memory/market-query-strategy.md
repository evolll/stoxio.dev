---
name: market-query-strategy
description: Quote/candle/forex query priority, caching, batch fetch, and concurrency strategy
metadata:
  type: project
---

## 查询策略

统一三级数据读取架构:**L1 进程内 Caffeine 缓存 → L2 Postgres → L3 实时上游 collector**。
全部读取在 `MarketQueryImpl` 编排,缓存 key 一律基于 `id.canonical`(`TYPE.code`),**天然覆盖所有
InstrumentType**(STOCK/CURRENCY/FUND/INDEX/ETF/BOND/FUTURES),无 per-type 分支。

### 报价(Quote)— L2 新鲜则优先 DB(非实时优先)
1. L1 quoteCache(TTL 45s)命中即返回
2. L2:DB 有快照且非零价且新鲜(≤ `QUOTE_STALE_SECONDS`=300s)→ 直接用
3. L3:否则实时拉取,成功则落库 + 写缓存
4. L3 失败:DB 旧值兜底

**Why:** 报价虽实时,但 push2 被封是按请求频率触发的,实时优先会推高请求量与降频目标冲突。
故"DB 新鲜则优先"是刻意取舍(用户拍板),用 45s 缓存 + 300s DB 新鲜阈值压制穿透。
`fetchQuoteOnDemand` 也复用 quoteCache(同 canonical key),避免 agent 每轮穿透。

### K线(Candle)— L2 优先,缺失补抓回填
1. L1 缓存:`dailyCandlesCache`(key `canonical#limit`,10min)/ `candleSeriesCache`(默认日线,10min)/
   `rangeCandleCache`(周月/分钟/带 range,key `canonical#klt#start#end`,5min)
2. L2 优先:`hasUsableSeries` 判定足够(条数 + 最新 bar 在 5 天内)→ 直接返回
3. L3:缺失/不足/过期才实时拉取,**补进 DB**(append)。`CandleRepository.saveCandle` 按 code+date
   去重(`existsByCodeAndDate`),天然 append-only,不产生重复行
- `closePriceOnDate`:历史收盘价不可变,`closePriceCache` key `canonical#date`,TTL 12h
- 拉取落库后调 `invalidateCandleCaches()` 失效相关缓存
- `dailyChanges` 复用 `dailyCandles`,不单独缓存
- `dailyChangesInRange(symbol, start, end)`:日历翻历史月按区间**实时取数 + 落库**。先
  `findByCodeAndDateRange` 查库,区间内无 bar 才 `collector.fetchCandles(DAILY, fetchStart, end)` 拉取并
  逐根 `persistCandle`,然后 `invalidateCandleCaches` + 重查库(DB 为单一真值)。**不走 L1 缓存**(区间语义
  与 `canonical#limit` 不同,查库本身快)。为算区间首日涨跌,查询窗口向前扩 `BASELINE_LOOKBACK_DAYS`=14d
  取基准交易日,`toDailyChanges` 后再 `filter { !it.date.isBefore(start) }` 裁掉基准日。非交易日上游本就
  不返回,故"非交易日不写 0 占位"天然满足。后端 `GET /market/calendar/{symbol}?start&end` 触发此路径,
  无 start/end 时仍走 `dailyChanges(limit)`。前端 `CalendarCard`/`InstrumentView` 按 date Map 累加翻页结果。

**Why:** K线是历史数据,落库不变(除当日),DB 比实时更快更稳。

### 汇率(CURRENCY)与基金(FUND)
- 汇率走与股票相同的 push2 接口(`EastMoneyForexCollector`,secid 前缀来自 `ForexMarketMap` 119/120/133),
  纳入统一缓存与批量
- `ExchangeRateProvider` 自己另有缓存(换算后汇率 + 30min 负缓存),与服务层 quoteCache **不重复**
  (一个缓存"原始报价",一个缓存"三角换算结果"),是叠加关系,勿合并
- 基金走独立端点(`EastMoneyFundClient`,fundgz/fund.eastmoney.com),**无批量接口**,逐个 + 限流

## 批量拉取(降频核心)— 仅 Quote 有

- 批量接口:`push2/api/qt/ulist.np/get?secids=1.600519,0.000001,...&fields=f43,f57,f58,f170,f12,f13`,
  返回 `data.diff[]`,一次多只(混市场 OK)。`f12`=代码 `f13`=市场,用于回映射 secid。
- `MarketDataCollector.fetchQuotes(ids): Map<canonical, Quote>` 是 **default 方法**:默认逐个调
  `fetchQuote` 跳过失败(Tencent/Sina/Fund 零改动);`EastMoneyMarketCollector`/`EastMoneyForexCollector`
  覆盖为真批量。
- **Candle 无批量接口**(实测 push2his `secids=` 返回 rc:102;AkShare 全单只)。candle 降压靠 L2 优先 +
  缓存 + 每日一次。
- Scheduler(`MarketCollectScheduler`):quote 按 `groupBy { quoteCollector(type) }` 分组,每源一次批量;
  candle 逐个靠 client 限流。已去掉方法级 `@Transactional`(网络调用移出事务,每次 save 自提交)。

## 全局约束:限流 + 并发

- **限流**:`collector/RateLimiter.kt`(Guava 令牌桶,`acquire()` 不持外部锁 + 可选 jitter)。每个上游主机
  独立实例:`EastMoneyClient`(push2,200ms+150ms 抖动)、`EastMoneyFundClient`(独立)。固定节奏加抖动是
  为避免被识别为爬虫(push2 按频率封)。**收集层只做底层限流,不在 scheduler 再 sleep**。
- **并发**:全局启用虚拟线程(`spring.threads.virtual.enabled=true` + `AsyncConfiguration` 的
  `mainScheduledExecutorService` 改 `VirtualThreadTaskExecutor`,覆盖 Tomcat/@Scheduled/@Async 全路径)。
  Java 25 + Spring Boot 4。同步阻塞 HTTP 栈(RestClient/Apache HttpClient5)固有的阻塞在虚拟线程下近乎零成本。
  **原则:尽量避免阻塞/浪费资源** —— 阻塞式限流因此可接受。
- 失败计入 `SourceHealthMonitor`(连续 3 次→不健康 5min),`CollectorRegistry` 按 @Order 路由到下一个源
  (EastMoney→Tencent→Sina)。
- 被封解封见 [[eastmoney-captcha]]:per-IP,靠滑块 Validate→`/api/valid`,与 cookie/指纹无关。

**How to apply:** 新增查询方法必须走 `MarketQueryImpl` 三级编排并加缓存(canonical key);所有查询走服务层,
勿绕过(scheduler 是唯一直连 collector 的例外,因是写入侧定时任务)。只缓存有效结果,失败不进缓存。

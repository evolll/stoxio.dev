# Market Module Capabilities

## Instrument types
`STOCK_CN`, `STOCK_US`, `STOCK_HK`, `FUND`, `ETF`, `INDEX`, `BOND`, `FUTURES`, `CURRENCY`, `CRYPTO`

## Unified instrument model
`Instrument(symbol, name, type, market?, currency?, meta)` — flat model, type-specific metadata in `meta` map.

## Unified quote model
`Quote(symbol, name, last, changePercent, timestamp, open?, high?, low?, volume?)` — optional fields null for types where not applicable.

## Collectors
- `EastMoneyStockCollector` — A-share (Shanghai/Shenzhen prefix routing)
- `EastMoneyUsStockCollector` — US stocks (NASDAQ 105 / NYSE 106 / AMEX 107 lookup)
- `EastMoneyIndexCollector` — A-share indices (000xxx -> Shanghai, 399xxx -> Shenzhen)
- `EastMoneyBondCollector` — Exchange-traded bonds
- `EastMoneyFundCollector` — Open-ended funds (JSONP endpoint, no OHLCV)
- `EastMoneyInstrumentDiscovery` — Browse upstream via clist/get API, 1-hour cache per type
- `EastMoneyMacroCollector` — GDP/CPI/PPI/PMI/M2/LPR via datacenter API

## Scheduler
`MarketCollectScheduler` reads from instrument table (user-selected watchlist). No hardcoded symbols. Cron from `market.collect.cron` config.

## Candle periods
`CandlePeriod` enum: MIN_1, MIN_5, MIN_15, MIN_30, MIN_60, DAILY, WEEKLY, MONTHLY. Maps to EastMoney `klt` parameter.

## REST endpoints
- `GET /market/quote/{symbol}` — latest quote
- `GET /market/candles/{symbol}?limit=30` — daily candles
- `GET /market/instruments/search?keyword=&type=&limit=` — browse upstream
- `GET /market/instruments` — list watched instruments
- `POST /market/instruments` — add to watchlist
- `DELETE /market/instruments/{symbol}` — remove from watchlist
- `GET /macro/indicator/{indicator}` — latest macro value
- `GET /macro/indicator/{indicator}/history` — macro history

## Config
- `market.collect.cron` (default `0 0 9 * * ?`)
- `market.macro.collect.cron` (default `0 0 6 * * ?`)
- `market.macro.enabled-indicators` (default all 6)
- `market.news.collect.cron` (default `0 */30 * * * ?`)
- `market.news.categories` (default all 7)

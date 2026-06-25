# 未被前端使用的后端 API 端点

> 2026-06-25. 对照后端 Controller 与前端 service 文件，统计出以下端点在前端**无任何调用**（包括 service 方法不存在，或 service 方法已定义但无组件/view/store 调用）。

## 无前端 service 方法（4个）

| # | 方法 | 路径 | Controller | 说明 |
|---|------|------|-----------|------|
| 1 | GET | `/api/v1/common/health` | `HealthController` | 负载均衡/探针可用 |
| 2 | POST | `/api/v1/admin/users` | `AdminUserController.createUser()` | 管理员创建用户 |
| 3 | GET | `/api/v1/admin/system/errors` | `StoxioSystemExceptionHandler` | 调试用错误记录 |
| 4 | GET | `/api/v1/advisor/conversations/generating` | `AdvisorController.generating()` | 轮询 fallback，前端用 SSE `/events/stream` 替代 |

## service 方法已定义但无调用（12个）

| # | 方法 | 路径 | service | 备注 |
|---|------|------|---------|------|
| 5 | GET | `/api/v1/market/instruments` | `marketApi.instruments()` | 与 `portfolioApi.watchlist()` 功能重复，后者被使用 |
| 6 | POST | `/api/v1/market/instruments` | `marketApi.addInstrument()` | 与 `portfolioApi.addWatch()` 功能重复 |
| 7 | DELETE | `/api/v1/market/instruments/{instrumentId}` | `marketApi.removeInstrument()` | 与 `portfolioApi.removeWatch()` 功能重复 |
| 8 | GET | `/api/v1/portfolio/holdings` | `portfolioApi.holdings()` | 前端只用 `positions()`（聚合持仓+行情） |
| 9 | DELETE | `/api/v1/portfolio/watchlist/{instrumentId}` | `portfolioApi.removeWatch()` | 前端目前只有添加到自选，无删除功能 |
| 10 | GET | `/api/v1/news/search` | `newsApi.search()` | 前端按 id/symbol/category 查询即可 |
| 11 | GET | `/api/v1/macro/{region}/indicator/{indicator}` | `macroApi.indicator()` | 前端只用 `latest()` 批量获取 |
| 12 | GET | `/api/v1/macro/{region}/indicator/{indicator}/history` | `macroApi.indicatorHistory()` | — |
| 13 | GET | `/api/v1/admin/announcements/{id}` | `adminAnnouncementApi.get()` | 公告列表中未提供详情查看入口 |
| 14 | GET | `/api/v1/scheduled-tasks/{id}` | `scheduleApi.get()` | 任务列表未提供单条详情入口 |
| 15 | GET | `/api/v1/admin/users/{id}/preferences` | `adminApi.userPreferences()` | — |
| 16 | GET | `/api/v1/admin/models/{tier}` | `adminApi.getModel()` | `adminApi.models()` 批量获取即可 |

## 建议优先清理

- **#5-#7**：`MarketController` 中的 watchlist 管理（POST/DELETE/GET /market/instruments）与 `PortfolioController` 的 `/portfolio/watchlist` 完全重复，可以先移除 MarketController 中的 watchlist 三件套。
- **#8**：`GET /api/v1/portfolio/holdings` 裸持仓（无行情），目前所有入口都用 `positions()`，可移除。
- **#4**：`GET /advisor/conversations/generating` 是轮询 fallback，SSE 方案已稳定，可移除。

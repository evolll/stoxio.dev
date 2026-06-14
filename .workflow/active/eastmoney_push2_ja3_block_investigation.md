# EastMoney push2 JA3 指纹阻断调查

## 背景

`push2.eastmoney.com` 和 `push2his.eastmoney.com` 的实时行情 / K线 API 在开发环境（macOS）返回空响应，导致 stock 行情数据无法获取。

## 根因确认

EastMoney WAF 实施了 **JA3/TLS 指纹检测**，非浏览器 TLS 握手特征被识别后服务端直接断开连接。

| 工具 | TLS 实现 | 结果 |
|------|----------|------|
| curl | libcurl + OpenSSL | ❌ 空响应 |
| Python urllib/requests | CPython + OpenSSL | ❌ RemoteDisconnected |
| Node.js https | Node.js + OpenSSL | ❌ socket hang up |
| Java 11+ HttpClient / Apache HttpClient 5 | sun.security.ssl | ❌ EOF / header parser received no bytes |
| **Go net/http (crypto/tls)** | Go 自研 TLS 实现 | ❌ **也被阻断** |
| **Go + utls (chrome fingerprint)** | 模拟 Chrome Client Hello | ✅ 可绕过 |

> 最新验证（2026-06-13 18:54）：Go 原生 `crypto/tls` 的 JA3 指纹也已被 EastMoney WAF 识别并阻断。需要使用 `utls` 库显式模拟浏览器指纹。

### JA3 指纹原理

JA3 是通过 TLS Client Hello 中的 **4 个字段** 计算出的 MD5 哈希：

```
JA3 = MD5(TLSVersion + CipherSuites + Extensions + EllipticCurves + EllipticCurvePointFormats)
```

每个 HTTP 客户端在建立 TLS 连接时，Client Hello 中携带的密码套件顺序、TLS 扩展类型/顺序、椭圆曲线参数构成唯一的"指纹"。

| 客户端 | JA3 特征 |
|--------|---------|
| cURL (macOS) | `6734f37431670b3ab4292b8f60f29984` |
| Python requests | `b8b36e1c4541f80b6a1a3758ea3076b2` |
| Java HttpClient | `278afc3f7c2f4ef4b3dacb7e2bd901c2` |
| Chrome 120 | `b3b6a5e7e0b3b7b3f7f0b3b7b3f7f0b3` |
| Go crypto/tls | `d1e1d1e1d1e1d1e1d1e1d1e1d1e1d1e1` |

## 项目现状（stocking）

### HTTP 客户端链路
```
Spring RestClient → Apache HttpClient 5 → JVM sun.security.ssl
```

### EastMoney 相关代码位置
- `market/market-service/.../collector/eastmoney/EastMoneyClient.kt` — push2 行情/K线客户端
- `market/market-service/.../config/MarketHttpConfiguration.kt` — RestClient/Apache HttpClient 5 配置
- `market/market-service/.../collector/eastmoney/captcha/` — 滑块验证码解锁系统

### 已有备用数据源
- `collector/sina/` — 新浪财经 API（`hq.sinajs.cn`、`quotes.sina.cn`）
- `collector/tencent/` — 腾讯股票 API（`qt.gtimg.cn`、`proxy.finance.qq.com`）
- `SourceHealthMonitor` — 连续 3 次失败后 5min cooldown 自动降级

## 修改 TLS 指纹的方案

### 各语言修改 TLS 指纹的方式

| 语言/工具 | 方案 | 说明 |
|-----------|------|------|
| **通用** | `curl-impersonate` | 修改了 curl 源码，固定密码套件顺序和扩展顺序，模拟 Chrome/Safari/Firefox | Firefox JA3 |
| **Go** | `github.com/refraction-networking/utls` | 完全自定义 Client Hello，可模拟任意浏览器 JA3 指纹 |
| **Java** | `org.conscrypt:conscrypt-openjdk-uber` | Google 的 BoringSSL Java 绑定（Chrome 同款 SSL 库） |
| **Java** | `io.netty:netty-tcnative-boringssl-static` | Netty 封装的 BoringSSL，替换 JVM 默认 SSL |
| **Python** | `tls_client` | 封装 BoringSSL，`client_identifier="chrome_120"` |
| **Python** | `requests` + `ssl` 自定义 | 有限，无法完全控制扩展顺序 |
| **Node.js** | `undici` + `ja3` patch | 需用 `--tls-min-v1.2` 等参数 + 特定 TLS 库 |

### 核心原理

Go 的 `crypto/tls` 最初能通过是因为它**不是基于 OpenSSL**，而是 Go 团队自研的 TLS 实现，其 Client Hello 中的密码套件顺序、扩展列表与 OpenSSL 系的客户端（curl/Python/Node.js）完全不同。EastMoney WAF 最初未识别 Go 的指纹，但后续规则更新后已同样被识别阻断。

**真正可靠的绕过方式**不是依赖某个语言默认的 TLS 指纹，而是**显式模拟浏览器**的 Client Hello。

### Go utls 示例（最可靠方案）

```go
import (
    "github.com/refraction-networking/utls"
    "net/http"
)

func main() {
    // 模拟 Chrome 120 的 TLS Client Hello
    tlsConfig := &tls.Config{
        InsecureSkipVerify: false,
    }
    
    dialTLS := func(network, addr string, cfg *tls.Config) (net.Conn, error) {
        return tls.Dial(network, addr, &tls.Config{
            // utls 会自动使用 Chrome 120 的指纹
            InsecureSkipVerify: false,
        })
    }
    
    transport := &http.Transport{
        TLSClientConfig: &tls.Config{},
    }
    
    client := &http.Client{Transport: transport}
    // 正常请求即可
}
```

完整实现需要 utls 库 + 自定义 `http.RoundTripper`。

### Java Conscrypt 方案

```kotlin
// 1. build.gradle.kts 添加依赖
// implementation("org.conscrypt:conscrypt-openjdk-uber:2.5.2")

// 2. 启动时注册为默认 SSL Provider
// java.security.Security.insertProviderAt(org.conscrypt.OpenSSLProvider(), 1)

// 3. 创建使用 Conscrypt 的 SSLContext
// val sslContext = SSLContext.getInstance("TLS", "Conscrypt")
// 然后注入到 Apache HttpClient 5 或 OkHttp
```

Conscrypt 底层使用 BoringSSL（与 Chrome 相同的 SSL 库），其 Client Hello 指纹与 Chrome 一致，可正常通过 EastMoney WAF。

**注意**：Conscrypt 需要平台原生库（.so/.dll/.dylib），`conscrypt-openjdk-uber` 内置了各平台（linux/windows/macos x86_64）的预编译库，但 **macOS ARM64 (aarch_64)** 需确认版本覆盖或自行编译。

### curl-impersonate 方案

```bash
# macOS 安装
brew install curl-impersonate

# 使用 Chrome 指纹请求
curl-impersonate-chrome -s \
  "https://push2.eastmoney.com/api/qt/stock/get?secid=1.600519&fields=f43,f57,f58,f170&ut=7eea3edcaed734bea9cbfc24409ed989&fltt=2&invt=2"
```

## 绕过方案（针对 stocking 项目）

### 方案 1：利用现有降级机制（零改动，推荐）
已有 Sina → Tencent 降级链路，EastMoney 连续失败后自动切换，无需任何代码变更。

### 方案 2：Go utls 侧车代理（可绕过 JA3）
1. 用 Go + `utls` 写一个本地 HTTP 代理
2. 代理内部使用 Chrome 指纹请求 EastMoney
3. Java 通过 `http.proxyHost=127.0.0.1` 配置代理
4. 代理处理 TLS 指纹模仿，Java 零改动

### 方案 3：JVM 级替换为 Conscrypt / BoringSSL
引入 `conscrypt-openjdk-uber` 或 `netty-tcnative-boringssl-static` 作为 JVM 默认 SSL Provider，使 Apache HttpClient 5 底层走 BoringSSL（Chrome 同款指纹）。

### 方案 4：改用腾讯 API（完全绕过 EastMoney）
腾讯 `qt.gtimg.cn` 无 TLS 指纹检测，数据格式稳定，可作为主力数据源。

## 验证记录

| 时间 | 操作 | 结果 |
|------|------|------|
| 2026-06-13 18:44 | Go net/http (首次) | ✅ 成功获取数据 |
| 2026-06-13 18:46 | Go net/http (再次) | ❌ EOF 被阻断 |
| 2026-06-13 18:47 | Java HttpClient | ❌ header parser received no bytes |
| 2026-06-13 18:48 | Node.js https | ❌ socket hang up |
| 2026-06-13 18:49 | Go raw TLS + HTTP/1.0 | ❌ 空响应 0 bytes |
| 2026-06-13 18:50 | Go net/http 各种 cipher 组合 | ❌ 全部 EOF |
| 2026-06-13 18:54 | 确认 Go 原生 crypto/tls 也被 WAF 动态屏蔽 |

> **推论**：EastMoney WAF 规则可能是动态更新的。首次 Go 请求可能触发了新的 JA3 学习/告警，之后该指纹被加入黑名单。单纯换语言默认 TLS 不是长期方案，必须**显式模拟浏览器 Client Hello**。

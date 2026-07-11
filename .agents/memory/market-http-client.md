---
name: market-http-client
description: Shared network egress, market RestClient, and the central malformed Content-Type guard
metadata:
  type: project
---

## Shared Network Egress

`:network` owns `network.http`, `network.health`, `network.throttle`, and `network.profile`. Its HTTP layer owns
`ExternalHttpChannelRegistry`, `ExternalHttpRequestFactory`, connection pools, channel health, cookie stores, proxy
credentials, DNS pinning, and TLS profiles. Market and agent web clients use the same egress infrastructure while
keeping their own response handling policy.

Runtime configuration is shared:

- `http.egress.proxies`
- `http.egress.proxy-fallback-to-direct` (default false)
- `http.egress.insecure-tls-hosts`

Configured proxy egress must reject private, loopback, link-local, multicast, unique-local, and cloud metadata
destinations when used by Web Fetch. The client pins validated addresses for direct connections, but an HTTP CONNECT
or SOCKS proxy resolves its own target.

Each materialized channel uses one TLS profile for all of its connection pools. The profile preserves the first three
JDK-default cipher suites and shuffles the remaining suites, following SearXNG's `network/client.py` approach. This
changes cipher-suite ordering only; it does not claim to impersonate a browser JA3 or alter TLS extensions. Agent web
requests use a coherent Chrome header profile selected by destination host and a six-hour rotation window. Do not
rotate headers independently per request: cookies, keep-alive connections, and request headers must remain coherent.

## Shared Market RestClient (`MarketHttpConfiguration`)

All market collectors share ONE primary `RestClient` bean (`market/.../market/config/MarketHttpConfiguration.kt`),
backed by the shared Apache HttpClient 5 channel pool (maxPerRoute 10, maxTotal 50; 10s connect / 30s response
timeout; redirects on). It carries a full Chrome browser fingerprint via `defaultHeader` (User-Agent, sec-ch-ua,
Sec-Fetch-*, Accept-Language zh-CN) because EastMoney and friends reject non-browser clients.

All background work, including agent search/fetch, uses the application-level `applicationTaskExecutor`. It is a
`VirtualThreadTaskExecutor`; `spring.threads.virtual.enabled=true` is set during server bootstrap for Spring-managed
executors as well.

Message converters: `StringHttpMessageConverter(UTF-8)` + `ByteArrayHttpMessageConverter` with
`supportedMediaTypes = [MediaType.ALL]`. Most collectors read `.body(String::class.java)` (~30 call sites);
a few read `.body(ByteArray::class.java)` then decode GBK by hand because the upstream is GBK-encoded and
the name field carries Chinese (`TencentQuoteClient`, `SinaStockClient`).

## Malformed Content-Type guard (added 2026-06-16)

**Problem:** EastMoney fund host `fundgz.1234567.com.cn` sometimes returns a malformed
`Content-Type: application/javascript; charset=UTF-8,gbk` (two charsets joined by a comma — not a valid
media-type token). Spring's `MediaType` parser throws `InvalidMediaTypeException` while selecting a
converter, so the ENTIRE read fails (`MarketQueryImpl` logged "Quote fetch skipped for FUND.xxx via
eastmoney-fund"). Any source emitting a bad header would hit the same wall.

**Fix (central, not per-call):** a `requestInterceptor` on the shared RestClient wraps every response via
`sanitizeContentType()`. If the `Content-Type` fails to parse, it is rewritten to its bare base type
(parameters dropped → String converter falls back to default UTF-8); a well-formed header is left
untouched. `SanitizedContentTypeResponse` is a `ClientHttpResponse by delegate` that overrides only
`getHeaders()`/`getBody()`. This one fix protects all ~30 String read sites, so collectors keep using plain
`.body(String::class.java)` — do NOT special-case malformed headers in individual clients (an earlier
ByteArray patch in `EastMoneyFundClient` was reverted in favor of this).

**Why base-type drop (not "pick UTF-8 from the two charsets"):** the real charset in the comma-joined value
is ambiguous; dropping params and letting `StringHttpMessageConverter` use its configured UTF-8 default is
correct for these JS/JSON text endpoints and needs no per-host charset table.

Related: [[data-source-reachability]] (EastMoney fund endpoints), [[market-query-strategy]].

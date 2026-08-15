# EastMoney Titan Slider Captcha (reverse-engineered, pure-Java)

> ## COOKIE IS REQUIRED FOR push2 (2026-06-16 browser HAR/CDP, SUPERSEDES the "NO cookie" claim below)
>
> **Decisive browser experiment (agent-browser headed + HAR + CDP, ground truth):**
> Same browser / IP / UA: clearing cookies -> push2 `ERR_EMPTY_RESPONSE`; passing the slider re-seeds
> cookies -> push2 `200` immediately. Keeping only `qgqp_b_id`+`wsc_checkuser_ok` (dropping the `st_*`
> fingerprints) ALSO -> `ERR_EMPTY_RESPONSE`. So push2 needs a fuller cookie set, not just the flag.
> **=> push2 access is gated on a browser cookie identity, not pure IP.** The 2026-06-14 note "needs NO
> cookie" was a coincidence of testing inside a transient `block:false` window AND of push2's separate
> IP rate-limiter (rapid bare-curl probing poisons the egress IP and confuses single-shot tests).
> The IP rate-limiter (the older `eastmoney-access` finding) is a SECOND, independent layer; both exist.
>
> **No `Set-Cookie` anywhere** (confirmed across the full HAR): `qgqp_b_id` / `st_pvi` / `st_nvi` /
> `st_si` / `wsc_checkuser_ok=1` are all written by page JS via `document.cookie`, none HttpOnly. A bare
> Java HttpClient never acquires them on its own -> must seed them in code.
>
> **Unblock chain ties to the visitor id:** real browser POSTs `getcontextid` with body
> `browserid=<qgqp_b_id>`; on success the widget writes `wsc_checkuser_ok=1`. So the identity that
> clears the IP (captcha) MUST equal the identity push2 later rides on -> share ONE `qgqp_b_id`.
>
> **FIX IMPLEMENTED 2026-06-16 (cookie injection, plan 2):**
> - `EastMoneyCookieIdentity` (`@Component`, captcha pkg): process-scoped visitor identity. Generates
>   `qgqp_b_id` (SecureRandom 16-byte hex, once), `st_pvi`/`st_si`/`st_nvi` (shaped like the real
>   values), seeds them into a shared `BasicCookieStore` at `@PostConstruct`. `browserId()` returns the
>   `qgqp_b_id`; `markCheckUserOk()` writes `wsc_checkuser_ok=1`. NOT persisted (server doesn't validate
>   qgqp history; restart re-clears via captcha).
> - `MarketHttpConfiguration`: new `eastMoneyCookieStore()` bean; `restClient` does
>   `.setDefaultCookieStore(...)`. Shared by all 28 RestClient users but cookies are domain-scoped, so
>   only `eastmoney.com` subdomains receive them (Sina/Tencent/Yahoo/FinnHub/fundgz unaffected).
> - `CaptchaHttpClient.getContextId(browserId)`: now form-urlencoded with `browserid=<qgqp_b_id>`.
> - `EastMoneyCaptchaSolver`: injects `EastMoneyCookieIdentity`; `fetchContextId()` passes
>   `browserId()`; `finalizeUnblock` calls `markCheckUserOk()` on RC:0+ValidtyCode:1.
> - **THE LOAD-BEARING TRAP (httpclient5 5.5.2 `BasicDomainHandler.match`):** a programmatic cookie is
>   only sent to a SUBDOMAIN when it sets `Cookie.DOMAIN_ATTR`; otherwise it requires exact host match,
>   so `setDomain("eastmoney.com")` ALONE never sends to `push2.eastmoney.com` (silent, looks like the
>   fix was never applied). MUST also `setAttribute(Cookie.DOMAIN_ATTR, "eastmoney.com")`. Also set
>   `creationDate=now` or `addCookie` may treat it as expired and drop it. Pinned by the first project
>   test `EastMoneyCookieIdentityTest` (incl. the no-DOMAIN_ATTR negative control).
> - Fallback (plan 1) untouched: `MarketQueryImpl.fetchAndStoreQuote` iterates `quoteCollectors`,
>   EastMoney failure -> Tencent(@Order 30)/Sina(@Order 50); user confirmed Tencent INDEX fallback works.

> ## CRITICAL FINDINGS (2026-06-14 session, supersede ALL older claims below)
>
> **CONFIRMED BY LIVE PACKET CAPTURE (HAR + CDP) of a human-completed drag (ground truth):**
> The full unblock chain has TWO submit steps, not one:
>   1. Titan `Validate?...&request=<enc>` → JSONP, `ReturnCode:0` with a `Data.Result.validate=<token>`.
>   2. **`POST i.eastmoney.com/websitecaptcha/api/valid`** (plain JSON, not JSONP), form body
>      `contextid=<ctx>&validateresult=<token>` → IP cleared only when it returns `ReturnCode:0` AND
>      `Data.ValidtyCode:1`. After this, push2 recovers (rc:0).
>
> **The 2026-06-13 claim "NO /api/valid call happens, it was WRONG" is ITSELF WRONG.** The real-user
> HAR this session clearly shows `POST /api/valid` firing right after Titan Validate (sequence:
> `Titan/api/captcha/Validate` 200 → `i.eastmoney.com/websitecaptcha/api/valid` 200 → success icon).
> Construction reversed from `slidervalid.js`:
> `$.ajax({url:"./api/valid",type:"POST",data:{contextid:c.getValidate().contextId, validateresult:c.getValidate().validate}})`
> success check: `0==t.ReturnCode && t.Data && "1"==t.Data.ValidtyCode`.
> **This was the real reason "slider passed but push2 stayed EMPTY": the solver stopped at Titan RC:0
> and never posted /api/valid.** FIXED 2026-06-14 (see Code section).
>
> **Unblock is per-IP and needs NO cookie (re-confirmed this session, decisive test):** after a human
> drag, bare `curl` with NO cookie at all hit push2 `rc:0` (Kweichow Moutai) 3× in a row. Disproved hypotheses,
> each by controlled experiment:
> - ❌ TLS/JA3 fingerprint — curl_cffi with a perfect Chrome131 impersonation is STILL `closed abruptly`.
> - ❌ missing browser context — at the same instant a HEADED real Chrome also got ERR_EMPTY_RESPONSE.
> - ❌ missing / blacklisted cookie — bare curl with NO cookie passes once the IP is cleared; old/fresh/
>   no cookie all behave identically. The earlier "cookie matters" reading was a coincidence of testing
>   inside a transient `block:false` window. EastMoney homepage JS (bigdata_tracker → qgqp_b_id,
>   ewtsdk `POST /backend/api/webreport` → nid18/gviem) sets those cookies, but they do NOT gate push2.
>
> **The ONE REMAINING BLOCKER is still gap-detection accuracy** so Titan Validate hits RC:0 on the
> first (un-refreshed) try. Distance formula `u = round(sliceLeftNative * 0.813)` with slice-template
> matching at ypos=`sliceTop` is correct when the right slot is picked; accuracy work = reliably
> picking the real slot vs decoys (roadmap at end of file).
>
> **Other confirmed facts:**
> - push2 block ↔ homepage `slidervalid` popup are linked (appear/clear together).
> - **DO NOT auto-retry/refresh aggressively** — the refresh button has its own rate limit; looping a
>   low-accuracy detector triggers a "too many refreshes" lockout. Retry must be slow/capped/jittered.
> - CDP CAN drive the real homepage popup slider (trusted input), but the cheap/safe verification path
>   is: let a human drag once, capture Titan Validate + /api/valid via `agent-browser network`/HAR.
>
> **A CLEAN FIRST-TRY PASS IS REQUIRED — retrying is harmful:** accumulated failed Validate submissions
> from the same IP degrade its standing; a Validate that returns RC:0 AFTER several failures may STILL
> not unblock, and excess tries trigger RC:4 "too many tries". Solver: `DEFAULT_MAX_ATTEMPTS=2`, 20-40s
> jittered pause, abort immediately on RC:4 (AttemptResult.RATE_LIMITED). EastMoneyUnblocker cooldown
> 10 min. The real fix is still accuracy (first-try hit), not retry tuning.

When push2/push2his returns empty, the source IP is blocked and EastMoney requires passing a slider
captcha to re-whitelist it (see [[eastmoney-access]]). This documents the fully reverse-engineered
flow.

Code: `market/market-service/src/main/java/com/lamprism/stoxio/market/upstream/eastmoney/captcha/`
- `XxteaCipher.kt` — request encryption (verified byte-exact)
- `CaptchaImageDescrambler.kt` — un-shuffle the bg/fullbg strips
- `GapDetector.kt` — slice-template match → slider distance
- `TrajectoryBuilder.kt` — human-like drag track
- `CaptchaHttpClient.kt` / `CaptchaConstants.kt` — transport + fixed values; `postValid()` does the
  final `/api/valid` POST, `VALID_URL` / `VALIDTY_CODE_OK` constants.
- `EastMoneyPush2SiteDefense.kt` / `EastMoneyFundSiteDefense.kt` — network `SiteDefense` SPI
  implementations (preflight/checkuser/unblock) with narrow source-name matching; push2 is the
  verified captcha path, fund is the guarded reuse. `EastMoneyUnblocker.kt` and the former broad
  `EastMoneySiteDefense` were removed when the shared chain landed.
- `EastMoneyCaptchaSolver.kt` — orchestrates the whole flow; `submitValidate()` now finalizes via
  `finalizeUnblock()` (Titan RC:0 → take `Data.Result.validate` → POST /api/valid → PASSED only on
  `ReturnCode:0`+`Data.ValidtyCode:1`).


> NOTE: the solver is wired through per-subdomain defenses. `EastMoneyPush2SiteDefense` is the only
> live-verified full captcha path (push2/push2his quote family). `EastMoneyFundSiteDefense` handles
> fund.eastmoney.com/fundf10.eastmoney.com with two hard paths: IP blocked -> same Titan solve;
> otherwise fund session recovery by re-fetching fundranking.html with Referer on the failed channel.
> Live probe 2026-08-15: rankhandler `ErrCode=-999` is triggered by a missing `Referer`, not the
> slider captcha (with Referer the same request returns rankData). News/datacenter/1234567 subdomains
> use session reset plus warmup, not the slider. `SiteUnblockCoordinator` (network) runs every
> matching defense in priority order on the failed channel.

## Endpoints (all JSONP/HTTP, no DOM needed)

1. `GET  i.eastmoney.com/websitecaptcha/api/checkuser?callback=wsc_checkuser` → `{"block":true}` when this IP must verify.
2. `POST i.eastmoney.com/websitecaptcha/api/getcontextid` → `{"contextid":"..."}`.
3. `GET  smartvcode2.eastmoney.com/Titan/api/captcha/get?callback=cb&ctxid=..&request=<enc>&_=<ms>`
   - Current widget returns `CaptchaType:slide` on the FIRST call for a fresh ctxid (2026-08 live
     capture). `CaptchaInfo` is a JSON STRING carrying `fullbg`, `bg`, `slice`,
     `static_servers[0]`, `ypos`, `height`, and `appid`. Image URL = `https://` + static_servers[0]
     + fullbg/bg/slice.
4. `GET  smartvcode2.eastmoney.com/Titan/api/captcha/Validate?...&request=<enc>` → `ReturnCode`:
   `0`=ok, `2`=fail, `4`=too many tries, `5`=upgrade, `10`=invalid/expired ctxid.

Referer `https://i.eastmoney.com/` required. No cookies needed. Each ctxid allows ONE slide submit;
a miss is consumed (must getcontextid again). Response bodies are JSONP `cb({...})` — strip wrapper.
Calling `get` twice on the same ctxid now returns `ReturnCode:10` (invalid ctxid); the older
init-then-slide two-call flow is obsolete.

## request encryption = XXTEA + Base64 (verified byte-exact, both directions)

- Classic Ma Bingyao XXTEA, delta `0x9E3779B9`: UTF-8 encode → append original-length word →
  little-endian 32-bit word packing → key right-padded to 4 words → standard Base64.
- Key (hard-coded in captcha `main.js`): `e98ae8878c264a7e`.
- get plaintext:      `appid=202504083785|ctxid=<ctx>|a=quoteapi|p=|r=<rand>`
- Validate plaintext: `appid=202504083785|ctxid=<ctx>|type=slide|u=<dist>|d=<track>|a=quoteapi|p=|t=<ms>|r=<rand>`
- Fixed config: appid=`202504083785`, account=`quoteapi`, password empty, r=`0.<random>`.
- Live 2026-08 capture: `slidervalid.js` passes `appid=202504083785` to `EMCaptcha` and the
  response `CaptchaInfo` echoes `appid:202504083785`; Titan host is `smartvcode2.eastmoney.com`.

## Image descramble (anti-scraping, MANDATORY before any diff/match)

`bg` and `fullbg` are cut into 52 strips (26 cols × 2 rows; each strip `width/26` px wide,
half-height tall) and shuffled. The `slice` PNG is NOT scrambled (match it as-is).
Reassemble with the permutation generated from seed `6_11_7_10_4_12_3_1_0_5_2_9_8`:
```
n = 2*seed[(r%26)/2] + r%2
if ((r/2)%2 == 0) n += (r%2 ? -1 : 1)
if (r < 26)       n += 26
```
Display slot `l` is painted from source block `a[l]`: source col = `a[l]%26`, source row = LOWER half
when `a[l]<=25` else upper. All sizes from the actual image (resolution-tolerant). `CaptchaImageDescrambler.kt`.

## Gap detection → slider distance `u` (the hard part; CONFIRMED working method)

The challenge renders SEVERAL notch-shaped slots on the same horizontal line; only one matches the
slider piece. A plain full-vs-bg column diff (or "widest/strongest run") picks a DECOY. The working
method (confirmed by RC:0) is **slice-template matching**:
1. Build the slice alpha mask (pixels with alpha > 40 = the puzzle shape).
2. Map the slider's vertical band to native: `ytop = round(ypos * h / 162)`.
3. Slide the mask across the descrambled bg; for each x sum `|fullbg - bg|` under the mask. The
   real notch is where the mask overlaps the cut-out → max masked-diff. That x is `ox` (slice-left, native).
4. Distance: `u = round(ox * 0.813)`. The 0.813 is the effective display/native ratio, calibrated
   from confirmed successes (ox=214→u=174, ox=208→u=169). It is close to but not exactly 260/312
   (≈0.833) + a few-px correction — the discrepancy is what caused the early "always slightly behind".

`GapDetector.kt` implements exactly this.

## Trajectory `d` (NOT the blocker — behaviour defense was a misdiagnosis)

`d` = points `"x,y,t:x,y,t:..."`, first `0,0,0`; x relative to start, y small vertical wobble, t ms
since drag start; `t` field = final timestamp. Human reference: 135 px in ~444 ms, ~14 ms sampling
(~3 ms/px). `TrajectoryBuilder.kt` produces ease-in-out + jitter + slight overshoot/pull-back +
occasional pauses. This IS accepted by the server (confirmed). Trajectories that are far too slow
(e.g. 5 s from per-process CLI calls) or perfectly uniform may be rejected — keep ~14 ms steps.

## CONFIRMED RESULT and how it was driven

Confirmed `ReturnCode:0` on bg `714661b0` (u=169) and `d59fbae1` (u=174), reproducibly, via a CDP
headed browser harness. Two things mattered that were initially missed:
- **HEADED browser**: `agent-browser --headed`. Headless UA was literally `HeadlessChrome`
  (detectable); headed UA is normal `Chrome/149`. Also hide `navigator.webdriver` via CDP
  `Page.addScriptToEvaluateOnNewDocument`.
- **slice-template matching** (above), not bounding-box diff, to beat the decoy slots.

NOTE: the production `EastMoneyCaptchaSolver` is pure-Java HTTP (no browser). The headed-CDP harness
was only the lab rig to confirm the math and capture ground truth. Whether pure-Java HTTP (no browser
context at all) also passes was NOT separately reconfirmed after the fix — see roadmap.

### Reusable lab harness (for further tuning)
- CDP ws: `agent-browser get cdp-url`; connect with
  `websocket.create_connection(url, suppress_origin=True)` — Chrome returns HTTP 403 on the ws
  WITHOUT suppress_origin.
- `Target.attachToTarget(flatten=true)` the slidervalid page; `Network.enable`; `Runtime.enable`.
- To reach slide: navigate, click `.em_init`, then the 2nd `get` returns type=slide.
- Drive with `Input.dispatchMouseEvent` (mousePressed → N×mouseMoved @ ~14 ms → mouseReleased).
- Read get/Validate via `Network.responseReceived` + `Network.getResponseBody`.

## OPEN PROBLEM: accuracy on multi-slot challenges (~2/12 hit rate)

Update 2026-08-15: `GapDetector` now keeps the strongest-masked-diff winner for unambiguous images and
only ranks near-tie template peaks (within 5% of the best score) by signed darkness and original-vs-
flipped orientation advantage. The `u = a*ox + b` recalibration still needs the labelled (bg, slice,
ypos, ox, RC) set; current scale remains 0.813 with zero correction.

Same bg → deterministic result (d59fbae1 always passes; 13f7651a always fails) ⇒ NOT ctxid pollution
or behaviour. Successes have the notch on the right (ox≈208–214). Mid-range ox often fail even when
the red-outline overlay LOOKS aligned (e.g. e187d761 ypos=100 ox=132 overlay perfect, still RC=2;
de9c5589 ypos=79 picked ox=171 but real notch was ~185, ~15 px left of truth).

### Roadmap to raise accuracy (IMPORTANT — do this next)
1. **Distinguish the real notch from the orientation-flipped decoy.** The user observed: on one line
   there is the correct slot AND a "very similar but wrong-direction" slot. The slice alpha shape is
   identical for both, so alpha-mask diff alone can't separate them. Add an ORIENTATION check: the
   real notch's bump/indent direction matches the slice; the decoy is mirrored/rotated. Match the
   slice's *signed shape* (which side the tab protrudes), or correlate slice luminance gradient with
   the bg notch edge, not just the alpha footprint.
2. **Prefer the "darkened/masked" slot.** At the true notch, bg is a semi-transparent mask → it is
   measurably DARKER than fullbg (observed: real slot bg−fullbg ≈ −59 vs decoy ≈ −23). Weight
   candidates by darkening, not just |diff| magnitude. (A first attempt at this regressed because it
   was applied globally; apply it only to rank near-tie template-match peaks.)
3. **Sub-pixel / per-ox calibration.** The 0.813 scale + small correction was fit from 2 right-side
   points; verify it holds for mid/left ox. If the residual is ox-dependent, fit `u = a*ox + b` from
   ≥5 confirmed (ox,u) pairs across the x-range.
4. **Build a labelled set the right way.** Use the CDP harness to collect (bg, slice, ypos, ox, RC)
   tuples; treat RC:0 as ground truth. ~15 samples across slot positions are enough to fit the model
   and validate the orientation discriminator offline (no more burning ctxids by guessing online).
5. With a solid detector, retry on miss is cheap insurance: `solve()` already retries with a fresh
   ctxid and a 3–7 s jittered pause (looks like a human reloading). Even 50–70 % single-shot accuracy
   × a few retries clears the IP reliably.

## Pitfalls already hit (don't repeat)
- Do NOT diff full-vs-bg by bounding box / strongest run — picks decoys.
- Do NOT forget to descramble before matching; raw JPEG gaps are wrong (scrambled-image diff put a
  notch at x=96 that was really at x=47 after unscramble).
- Do NOT trust an UNCONFIRMED Validate as ground truth (an early "u=135 success" was never RC-checked
  and sent the calibration off for many rounds).
- Do NOT drag via many separate `agent-browser mouse` CLI calls (≈250 ms/process → 5 s drag, too slow).
- agent-browser synthetic MouseEvents via `eval` are `isTrusted=false` and do NOT drive this slider;
  use CDP `Input.dispatchMouseEvent`.

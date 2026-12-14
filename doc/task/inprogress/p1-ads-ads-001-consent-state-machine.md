# ADS-001 — Make advertising consent-driven

| Field | Value |
|---|---|
| Type | fix |
| Status | inprogress — superseded in part by AdmobApplovinWrapper 1.8.5 (2026-12-13), xem Update |
| Priority | P1 |
| Evidence | confirmed |
| Epic | Ads and privacy |
| Estimate | 8 SP |
| Risk | High |
| Dependencies | None |
| External prerequisites | AdMob/UMP console, wrapper SDK contract |

## Ownership note (2026-09-06)

Handed to the Ad SDK team for implementation; excluded from this repo's code-loop until they deliver. Remains `inprogress` per the push-gate rule for named external ownership. VIP-001 stays blocked on this until it lands.

## Context and evidence

`RApplication.setupAdmob()` initializes advertising before an Activity resolves consent. `ActSettings.checkShowAd()` receives `canRequestAds` but loads ads regardless; its offline branch marks consent as resolved. This conflicts with the intended flow documented in `doc/AD_PROMPT_AOS.MD`.

## User story

As a user, I want my consent choice respected before advertising SDKs request ads or identifiers.

## Acceptance criteria

- [ ] A single state machine represents unknown, requesting, denied, allowed, unavailable, and error/timeout states.
- [ ] No load/show call occurs while `canRequestAds=false` or consent is unknown.
- [ ] Offline startup never equates network failure with consent approval and never blocks the UI.
- [ ] Privacy-options entry point appears when required and consent revocation takes effect without reinstall.
- [ ] Banner/interstitial/app-open initialization remains idempotent across lifecycle events.

## Required test matrix

- [ ] Unit tests cover deterministic logic, validation, state and failure branches; otherwise record a reviewed `Not applicable` reason.
- [ ] Widget/UI tests cover visible behavior, accessibility and lifecycle; otherwise record a reviewed `Not applicable` reason.
- [ ] Integration tests cover affected subsystem boundaries and process/persistence behavior; otherwise record a reviewed `Not applicable` reason.
- [ ] Smoke test the exact candidate on the designated Tecno device and record model, Android/HiOS version, build SHA, network state, timestamp and log evidence.

## Verification and Definition of Done

- [ ] Automated tests cover allow, deny, required form, no form, timeout, offline→online, and revoke.
- [ ] Manual EEA/UK debug-geography matrix passes using test ad units.
- [ ] Data Safety and privacy documentation match actual SDK behavior.

## Update 2026-12-13

- Wrapper 1.8.5 đã migrate. Bytecode: `AdManager.initialize` hoãn provider init (`WAITING_FOR_CONSENT`, log "DEFERRED — chờ consent decision"); `loadInterstitial` bỏ qua khi consent chưa cho phép.
- ĐÍNH CHÍNH 2026-12-14: dòng "logcat không có request" ghi ngày 2026-12-13 trên TECNO KHÔNG hợp lệ, vì bộ lọc grep sai định dạng log (`-v time` dùng `I/Ads`, không phải ` I Ads `). Bỏ kết luận đó.
- Chạy thật trên S24U `SM-S928B` (devDebug, cài mới, ngôn ngữ vi, Việt Nam): 11:37:51 `provider init DEFERRED`; 11:37:52.852 `consent canRequestAds=true` (UMP không yêu cầu ngoài EEA); 11:37:53 `onProviderInitComplete INITIALIZED (provider=AdMob, gaid=…)`; 11:37:57 `loadBanner`, banner test hiện phía sau hộp. Hộp "Điều khoản và Chính sách bảo mật" của app vẫn đang hiện lúc 11:38:49, chưa ai bấm Đồng ý.
- Kết luận có bằng chứng: SDK chỉ chờ quyết định UMP, KHÔNG chờ hộp Terms của app. Ngoài EEA, khởi tạo AdMob, lấy GAID và request banner chạy trước khi người dùng đồng ý Terms. Chưa kiểm release ký trên S24U; code đường này giống nhau giữa debug và release.
- Chưa chứng minh: luồng sau khi bấm đồng ý, và UMP cho người dùng EEA (máy ở Việt Nam). Mô tả cũ về `RApplication.setupAdmob()` và `ActSettings.checkShowAd()` ở trên là hành vi bản 1.1.5, chưa đối chiếu lại từng dòng với code hiện tại.
- Đo lại trên release ký `a584ebc6…c689` ở S24U (2026-12-14): cùng kết quả, banner thật hiện trước khi Terms được đồng ý.
- Owner quyết định 2026-12-14: chấp nhận hiện trạng (không chặn khởi tạo ads tới khi đồng ý Terms ngoài EEA). Không đề xuất lại nếu owner không hỏi.

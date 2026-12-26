# Third Party Notices

## ItosEO/COUI-Kit

The `:sleepdown-coui` source module (`third_party/coui-kit/`, package `com.itos.coui`)
is integrated from [ItosEO/COUI-Kit](https://github.com/ItosEO/COUI-Kit) and provides
COUI-style controls, progressive gradient blur (`CouiGradientBlur`), floating materials,
and menu/dialog primitives.

License: Mozilla Public License, Version 2.0 (MPL-2.0), retained in
`third_party/coui-kit/LICENSE` together with upstream notices (`ICON_SOURCES.md` and
`TRADEMARKS.md`). See [`third_party/coui-kit/SLEEPDOWN_INTEGRATION.md`](third_party/coui-kit/SLEEPDOWN_INTEGRATION.md).

## Kyant0/AndroidLiquidGlass

The `:sleepdown-backdrop` rendering engine (`sleepdown-backdrop/`, package
`com.sleepdown.backdrop`) and portions of the liquid glass controls under
`app/src/main/java/com/xiaomanjun/sleepdownschedule/glass/components/` are
derived from [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass)
(tag `2.0.0`, commit `bebb11a91bd97bf1dabde479f3b332ad9898731f`). The external
`io.github.kyant0:shapes:1.2.0` library is also consumed as a Maven dependency.

License: Apache License, Version 2.0 (retained in `sleepdown-backdrop/LICENSE`).

The engine and controls have been extensively modified for SleepDown-Schedule
(`MaterialBackdrop`, shared filtered raster reuse, viewport culling, transform
compensation, quality tiers, fallback behavior, restrained tint values, and
local interaction styling).

## compose-miuix-ui/miuix

Three vector drawable icons converted from
[compose-miuix-ui/miuix](https://github.com/compose-miuix-ui/miuix) remain in
`app/src/main/res/drawable/` (`ic_dock_week.xml`,
`ic_home_edit.xml`, and `ic_home_more.xml`) with their Apache-2.0
attribution headers retained.

License: Apache License, Version 2.0.

## SharedViewKit

The Android application uses the 金标联盟 SharedViewKit SDK
(`gsai.sdk:sharedview-kit:1.0.0.4`) for shared element transitions on supported
devices. The vendor distributes this binary SDK under its own terms.

## Lucide and Feather

The website uses Lucide SVG icons. The [bundled license notices](sleepdown-site/assets/icons/LUCIDE-LICENSE.txt)
cover Lucide (ISC) and the Feather-derived icons (MIT).

## ShiGuangSchedule/shiguang_warehouse

SleepDown-Schedule consumes education-system adapter indexes and JavaScript
resources online at runtime from
[ShiGuangSchedule/shiguang_warehouse](https://github.com/ShiGuangSchedule/shiguang_warehouse)
(and its Gitee mirror) with local app-private caching; upstream adapter assets
are not bundled inside this repository or packaged into the APK.

License: MIT License.

## RikkaApps/Shizuku-API

The application uses [Shizuku-API](https://github.com/RikkaApps/Shizuku-API)
version 13.1.5 for the optional Xiaomi notification workaround.

License: MIT License.

## Square OkHttp / Okio

WebDAV, feedback and update requests use [OkHttp](https://github.com/square/okhttp) 4.12.0
and its [Okio](https://github.com/square/okio) dependency.

License: Apache License, Version 2.0. Upstream license texts are available in
[OkHttp LICENSE.txt](https://github.com/square/okhttp/blob/parent-4.12.0/LICENSE.txt)
and [Okio LICENSE.txt](https://github.com/square/okio/blob/master/LICENSE.txt).

## Behavioral References (No Copied Source Code)

The optional Xiaomi notification workaround, HSV course text color tuning, and shared
community `edu-ai-dock` connector ecosystem were independently implemented without
copying source code from [HaoZai000/NexioSchedule](https://github.com/HaoZai000/NexioSchedule).

# FileProbe 通用版（FileProbe Universal）

XIKEWORKS 析刻科技出品的移动端文件检测工具。选一个文件，在手机上算哈希，再按你自己填的 Key 去你选中的那一家威胁情报平台查一遍结论。

- 包名：`com.xikeworks.fileprobe.universal`
- 当前版本：1.2.0（versionCode 5）
- minSdk 28 / targetSdk 31
- 语言：Java，无第三方 UI 框架，界面自绘
- 许可：MIT（见 `LICENSE`）

## 和原版 FileProbe 的区别

原版 `com.scanguard.fileprobe` 内置了固定的官方查询接口，依赖一把内置的 CVERC（国家计算机病毒应急处理中心）密钥，所以它必须在界面上反复声明「非 CVERC 出品」。

通用版把这条依赖整个拆掉了：

- 不内置任何官方接口，源码里没有任何可用的 API Key；
- 用哪家平台、填什么 Key，全部由使用者自己在「设置 → 平台 Key 配置」里决定；
- 没有配置的平台直接跳过，并明确提示「未配置 XXX 的 Key」，不会把缺 Key 伪装成网络异常；
- 因此通用版不携带「非 CVERC 出品」那套划清界限声明，因为它跟 CVERC 没有任何关系。

两者包名不同，可以同时安装、互不影响。

## 功能

底部四个页签：文件、哈希、应用、关于，导航栏是自绘的液态玻璃控件（`LiquidNavView`）。

文件与扫描

- 通过系统文件选择器选文件，不需要存储权限；
- 本地流式算 MD5 / SHA-1 / SHA-256（8192 字节一块，大文件不占内存）；
- 可选的安装包深度分析：读 APK 的权限、组件、签名信息，全部本地完成，不联网；
- 文件白名单：命中的文件名直接跳过，不扫描；
- 扫描历史：按时间回看每次检测结果；
- 结果可分享成文本报告，超过两万字符时自动改写成 txt 走 FileProvider，不会撞 Binder 上限；
- 查询开关：关掉「上传云端查询」后只在本机算哈希，不发任何请求。

哈希查询

直接粘贴哈希就能查，同样走下面这套单平台查询。

单平台查询

一次查询只调用一家平台。选哪一家由「设置 → 查询平台」决定，选完之后文件页、哈希页、应用页、结果页都只按这一家的能力与数据结构工作。

为什么不再并发：微步、MetaDefender 这类平台本身就是聚合平台，一家内部就有几十款引擎，其中大量引擎（比如奇虎 360）在好几家聚合平台里都有。几家一起查，同一个引擎会被重复算几遍，既白耗各家的额度，结果页也读不动。改成单平台之后，一次查询的额度只花在一家，结论也不会互相打架。

`cloud/` 目录是可插拔的查询层：`CloudProvider` 接口 + `ProviderRegistry` 注册表，加一家平台只改注册表。已实现四家：

| 平台 | 鉴权方式 | 查询地址 | 提交内容 |
| --- | --- | --- | --- |
| VirusTotal v3 | 请求头 `x-apikey` | `GET https://www.virustotal.com/api/v3/files/{hash}` | 只传哈希；可选由用户手动上传文件 |
| 微步在线 ThreatBook | 查询参数 `apikey` | `GET https://api.threatbook.cn/v3/file/report/multiengines` | 只传哈希 |
| MetaDefender Cloud | 请求头 `apikey` | `GET https://api.metadefender.com/v4/hash/{hash}` | 只传哈希 |
| 自定义接口 | 用户自定（支持 `{key}` 占位） | 用户自填 URL 模板（支持 `{hash}` 占位），GET/POST/PUT/HEAD | 只传哈希 |

平台能力对照（界面按这张表生成，不支持的功能入口不会出现）：

| 平台 | 哈希查询 | 文件上传 | 网页扫描 |
| --- | --- | --- | --- |
| VirusTotal v3 | 支持 | 支持（用户手动确认后上传，受平台配额与 32MB 限制） | 不支持 |
| 微步在线 ThreatBook | 支持 | 不支持 | 不支持 |
| MetaDefender Cloud | 支持 | 不支持 | 不支持 |
| 自定义接口 | 支持（URL 模板里用 `{hash}`） | 不支持 | 不支持 |

这张表不是配置项，而是代码里每家 `CloudProvider` 实际实现了哪些能力：`supportsHashQuery()`、`supportsUpload()`、`supportsUrlScan()`。目前没有任何一家实现了网页扫描，所以相关入口在整个应用里都不出现；以后哪家补上实现，只要在对应 provider 里返回 true，界面会自动多出入口。

单平台内部的多引擎结果也会去重：同一款引擎在一个聚合平台里被列了两遍时（例如名称写成 `Kaspersky` 和 `Kaspersky Lab`），只保留一条，取其中最严重的结论，并在结果里标出被合并的原始引擎名。归一化规则是转小写、去掉空格与标点、剥掉 `Labs` / `Antivirus` / `Security` / `Software` / `GmbH` / `Inc` / `AV` 这类常见后缀。

其它行为：

- 错误分开提示：401/403 鉴权失败、429 配额用尽、404 未收录、超时、JSON 解析失败；
- 单次查询 45 秒截止，超时取消并关闭线程池，不会出现转圈永久挂着；
- 没有可用平台时给的是明确提示（去配置），不是空结果；
- VirusTotal 上传超过 32MB 的文件时，先取 `/files/upload_url` 再上传；
- 结果页可把引擎名与结论尽量译成中文，方便读。

### 切换查询平台

「设置 → 查询平台」里是单选，四家各占一行，行下面标着这家支持哪几种扫描方式。选中即生效并记住，下次进应用还是这一家。

- 存的位置是本机 `SharedPreferences("provider_config")` 的 `selected_provider` 键，不上传；
- 首次启动、或者从没选过时，自动取注册表顺序里第一个已经填好 Key 的平台；
- 选中的那家 Key 被清掉之后，会自动退到下一家可用的平台；一家都没有时查询入口给的是「还没有可用的查询平台」，并带一个去配置的按钮。

「设置 → 平台 Key 配置」页右侧的开关同样是这个单选：打开某家就等于把当前查询平台切到它，一次只有一家是打开的。

### 怎么配置 Key

1. 从首页进「设置」，点「平台 Key 配置」；
2. 点某一家平台那一行，填入你在该平台官网申请的 Key，保存；
3. 右侧开关决定这次查询是否调用它，关掉的平台不会被请求；
4. 该页有验证按钮，只发一次最轻量的请求，用来确认 Key 是否有效。

Key 存在本机 `SharedPreferences("provider_config")` 里，按平台分开存，不上传、不写日志。清除应用数据或卸载即消失。

自定义接口的用法：URL 里用 `{hash}` 表示哈希位置，鉴权头里用 `{key}` 表示密钥位置，请求方法选 GET/POST/PUT/HEAD 之一。比如 `https://example.com/api/scan?md5={hash}`。

## 首次启动与隐私

第一次打开会先出现一页隐私说明，原文要点：

- 文件不会自己跑出去。哈希在手机上算，只有你按下查询，那串哈希才会发给你在设置里填的平台；
- VirusTotal 遇到没收录过的新文件，也要你亲手点一次上传，文件才离开手机；
- 平台返回的引擎结论只写进这台手机的本地数据库，方便在历史里翻回去看，清缓存或卸载即消失；
- 平台密钥由你自己填、自己清，只存在这台手机上。本项目没有服务器，看不到你的密钥，也看不到你查过什么。

必须勾选同意后才能进主界面；不同意可以点「先不用，退出」。

需要的系统权限：`INTERNET`（查询）、`VIBRATE`（触感反馈）、`QUERY_ALL_PACKAGES`（列出已安装应用做本地审计）、`REQUEST_INSTALL_PACKAGES`（仅在你自己配置了更新地址时才用得上）。不申请存储权限。

## 免责声明

- 查询结果来自第三方威胁情报平台，版权与准确性归各平台所有，本项目只做展示与本地留存；
- 结论仅供参考，不能替代专业的安全分析与取证；误报、漏报由对应平台的数据决定；
- 使用各平台 API 需遵守该平台的服务条款与配额限制，Key 的申请、费用与合规由使用者自行负责；
- 本项目按 MIT 协议「按原样」提供，不附带任何明示或暗示的担保。

## 编译

### 方式一：AndroidIDE 整包编译（推荐，手机上就能做）

用 AndroidIDE 直接打开本目录，整包编译即可。工程刻意保留了 manifest 里的旧式 `package` 属性，也不依赖 AppCompat 之外的现代构建特性。

工程里 `app/build/libs/` 下带着 52 个依赖 jar（appcompat、material、recyclerview、okhttp、kotlin-stdlib 等），每个目录里有 `classes.jar`、`classes.dex`、`R.txt` 和部分 `res/`。原因是 AndroidIDE 0.2.9 alpha 不解析 Gradle 依赖，必须靠这些预先放好的 jar 才能整包编译。**不要删这个目录。**

### 方式二：命令行脚本 `build.sh`

`build.sh` 是一条不经过 Gradle 的手工链路：

1. `aapt2 compile` 编译主工程的 res，以及 `app/build/libs/*/res` 里的依赖资源；
2. `aapt2 link` 链接，必须带 `--min-sdk-version 28 --target-sdk-version 31`，并用 `--extra-packages` 把各依赖库的包名传进去，生成依赖 R 类；
3. `javac --release 8` 编译源码与生成的 R 类，classpath 是 `app/build/libs/*/classes.jar`；
4. `d8` 生成 dex（`--min-api 28`）；
5. 把 dex 塞进基础包，`normalize_zip.py` 统一时间戳，`zipalign` 对齐；
6. `apksigner` 签名（脚本默认用调试签名，只为验证产物可安装，正式发布请换成自己的 keystore）。

脚本假定 SDK 是「平铺」布局：`aapt2`、`d8`、`zipalign`、`apksigner` 和 `android.jar` 都在同一个目录里。默认值按作者机器的布局写成 `/opt/android-sdk/android-12`，换机器时用环境变量覆盖：

```bash
ANDROID_SDK=/path/to/sdk ./build.sh
```

产物在 `out/FileProbe-Universal-1.2.0.apk`（脚本里的版本号与文件名随版本一起改）。

注意：仓库里的 Gradle 文件（`build.gradle`、`settings.gradle`、`gradlew`）是 AndroidIDE 生成时的原始状态，`./gradlew assembleDebug` 这条路没有验证过；要走 Gradle 请自行补齐 AGP 配置。

### 构建可重现

`normalize_zip.py` 会把 APK 内每个 zip 条目的时间戳统一成 1980-01-01，压缩方式与属性位保持不变，这样同样的输入能出字节一致的包。

1.1.0 的交付件就是这样验证的：源码包解压到干净目录、整包重编出的 APK 与交付的 APK 用 `cmp` 比对完全一致，SHA-256 为 `b55da3dc1725ae9989d68c311ae9f750515c7300c493ed78ed66f6efc4cc1c0c`。1.2.0 只改了代码与文案，构建链路没有变化，但这一版没有在同样的环境里重新做字节比对，因此不声称 1.2.0 的可重现哈希。

## 代码结构

```
app/src/main/java/com/xikeworks/fileprobe/universal/
  Config.java              全局常量与版本号（刻意不放任何 Key）
  SplashActivity.java      开屏
  WelcomeActivity.java     首次隐私同意页
  MainActivity.java        主界面与四个页签
  FileFragment.java        选文件与扫描
  HashFragment.java        哈希查询
  AppFragment.java         已安装应用列表
  AboutFragment.java       关于页
  ScanFlow.java            扫描流程编排
  ApkDeepAnalyzer.java     APK 权限/组件/签名本地分析
  ApkDownloader.java       安装包下载
  HashUtil.java            流式哈希
  HistoryActivity.java     扫描历史
  HistoryDbHelper.java     历史数据库（公开方法全部加锁）
  HistoryAdapter.java / HistoryItem.java
  WhitelistManager.java    文件白名单
  LocalCache.java          本地缓存
  SettingsActivity.java    设置
  ProvidersActivity.java   平台 Key 配置
  ResultActivity.java      查询结果
  UpdateManager.java       更新检查（UPDATE_URL 默认为空，不发请求）
  CrashLogger.java         全局异常日志
  Ui.java / DialogUi.java / LoadingDialog.java / InfoDialog.java / ConfirmDialog.java / CopyDialog.java / UpdateDialog.java
  Haptics.java             触感反馈
  LiquidNavView.java       液态玻璃底部导航
  DashboardView.java / ScanningOverlayView.java / SkeletonShimmerView.java / LoadingIconView.java / ShareImageDialog.java
  cloud/
    CloudProvider.java          平台接口定义
    ProviderRegistry.java       注册表
    ProviderStore.java          Key 与开关的本地存储
    ProviderResult.java         归一化结果（含 toJson/fromJson）
    EngineRow.java              单引擎一行
    UniversalQuery.java         单平台查询调度（一次只查选中的那一家）
    ProviderCapabilities.java   平台能力：哈希查询 / 文件上传 / 网页扫描
    CloudHttp.java              统一的 HTTP 出口
    VirusTotalProvider.java / VirusTotalUploader.java
    ThreatBookProvider.java
    MetaDefenderProvider.java
    CustomProvider.java
```

## 已知局限

- 四家平台的真实返回结构没有在真机上跑过（开发环境既无真机也无任何平台的 Key），请求地址、鉴权头、字段解析都按各家官方文档实现。Key 填对但解析有偏差时，结果页会以解析失败的形式暴露出来，便于对照官方文档修改。
- 自定义接口只做了「URL + 请求头 + 方法 + `{hash}`/`{key}` 占位」这层通用能力，没有做各家 JSON 结构的适配器。
- 界面用自绘控件，没有做屏幕阅读器语义适配，无障碍支持有限。
- 更新检查默认关闭（`UpdateManager.UPDATE_URL` 为空串），本仓库不提供更新服务器。

## 版本变更记录

### 1.2.0（versionCode 5）

- 改为单平台模式：一次查询只调用一家平台，不再并发多家，重复引擎与重复扣额度的问题从根上消失；
- 新增「设置 → 查询平台」单选，记住选择，默认取第一个已经填好 Key 的平台，没有可用平台时给明确提示而不是空结果；
- `ProviderRegistry` / `UniversalQuery` 只取当前选中那一家，`ProviderStore` 用 `selected_provider` 记选择；
- 结果页按单平台重做：顶部一行写明本次平台、结论与支持方式，下面直接是这一家的引擎明细，不再按平台分行；
- 单平台内部的多引擎结果去重：同名引擎只出一条，保留最严重的结论并标出合并前的引擎名；
- 新增平台能力声明（`supportsHashQuery()` / `supportsUpload()` / `supportsUrlScan()`），文件页与结果页按当前平台能力生成，不支持的入口不出现；
- 「平台 Key 配置」页的开关改为同一个单选，每行标出该平台支持的方式；
- 包名与签名不变，可直接覆盖安装。

### 1.1.0（versionCode 4，2026-11-28）

一轮全量 bug 审计，修掉 15 处，包名与签名不变、可直接覆盖安装。关键几条：

- `HistoryActivity` 没有在 `AndroidManifest` 里声明，点「扫描历史」必崩（`ActivityNotFoundException`）；
- 本地缓存类里残留的调试 `Toast` 在后台线程执行，抛 `Can't toast on a thread that has not called Looper.prepare()`，被外层 catch 成「读取或查询失败」；删除该调用，并加 `Ui` 统一出口，把提示、弹窗、刷新先回主线程再执行；
- 哈希查询异常时「查询中」的转圈永久挂着，改为 `finally` 必关并判断页面是否还活着；
- 首页与应用页的加载框在页面销毁后不关；
- 多平台并发查询整轮超时后还逐个 `get(1 秒)`、线程池不终止，改为统一截止时间 + 超时取消 + `shutdownNow`；
- 历史数据库 helper 被主线程与查询线程共用会抛 already-closed，公开方法全部加锁；
- 设置页「清理缓存与历史」在主线程遍历目录统计大小，改到后台；
- 更新下载流不在 `finally` 关闭、非 200 也写文件、空文件也去安装，逐条收口；
- 导出文本超过两万字符会撞 Binder 上限，改为通过 `FileProvider` 分享 txt；
- VirusTotal 上传超过 32MB 的文件，改为先取 `/files/upload_url` 再上传；
- 删掉没人调用、还会 `Looper.prepare()` 并睡 2.5 秒的死代码 `CrashHandler`。

复查确认无问题的：哈希是 8192 字节流式读，不 OOM；选文件走系统选择器，不需要存储权限；白名单逐行比对不越界；不启用 R8 混淆，反射与序列化不受影响。

同时新增 `normalize_zip.py`，让构建可重现（见上一节）。

### 1.0.2（versionCode 3）

修复首次同意页「点了没反应」：原先未勾选时勾选框被隐藏、主按钮又被禁用，界面上只剩一行灰字，点了既不亮也不报错。改成勾选框常显（空心方框 → 蓝对勾，文字同步加深）、主按钮永不禁用：未勾选时抖动同意行并在按钮下浮出提示，勾选后同步写入同意状态、跳 `MainActivity` 并结束本页，退出重进不再出现。

### 1.0.1（versionCode 2）

整理首次同意流程：删掉独立的 `DisclaimerDialog`，把说明并进 `WelcomeActivity` 的单页布局；`activity_welcome.xml` 与 `activity_settings.xml` 整体重写（深色底、分组卡片、错峰上浮、按压缩放）。

### 1.0.0（versionCode 1，2026-11-28）

首个通用版：抽掉内置官方接口，把查询层改为可插拔 `CloudProvider` + `ProviderRegistry`，实现 VirusTotal v3、微步 ThreatBook、MetaDefender Cloud 与自定义接口四家，Key 全部由用户自填；扫描、哈希查询、安装包本地深度分析、扫描历史、白名单、设置页与首次隐私同意页成型。

# 输入法 v3.6.1-lite 离线测试包（arm64-v8a）

基于 `https://github.com/ximeiorg/Xime.git` 的 `v3.6.0-alpha.6` 标签克隆后改造，共十二轮精简；本轮起应用改名为「输入法」、包名换成 `com.shurufa.ximelite`、版本 `3.6.1-lite`：

1. **离线化**：移除应用内**所有需要网络的功能与全部联网插件**，只打包 arm64-v8a 架构。
2. **方案与入口瘦身**：内置方案只保留「简体拼音」与「拼音九键」；「插件管理」「智能联想」「智能纠错」「模型管理」「语音转文本」五个设置页及其路由、页面代码整体删除。
3. **清理五个页面的连带代码**：把仍被这些页面引用的错误诊断、日志区块等辅助代码重新落位，保证删除后无死引用。
4. **删功能本体**：直接删除**插件运行时**（`plugin-core` 模块、插件执行宿主、工具面板、插件工具栏按钮、插件 ASR/备份/同步通道）与**手写、五笔**两项输入能力。
5. **删语音与作者页**：**离线语音（整套 STT）**从界面到原生层全部移除，`RECORD_AUDIO` 权限消失；「关于」页去掉作者条目。
6. **删笔画与残留清理**：**笔画键盘**整套移除（布局、配置、原生纠错插件），清掉语音、手写、纠错的死文案与死代码。
7. **清远程模型遗留**：删掉 `xime_index` 市场索引配置、模型清单/下载/版本记录这一整条远程链路，只留本地模型加载。
8. **清过期测试 + 修部署报错**：删除仍在调用已删接口的插桩/单元测试（否则测试源集无法编译），并去掉部署时反复尝试复制已删英文方案文件导致的 `Failed to copy` 日志。
9. **删九款配色**：樱花粉黛、晴空浅蓝、薄荷浅绿、丁香浅紫、蜜桃浅橙、奶油米白、夜幕之影、暮色之桥、大漠流金九款主题连同其专用背景图一并移除，只留 13 款。
10. **日志不留空文件**：应用与原生崩溃日志都改为「首次真正写日志/崩溃时才建文件」，没有 warning/error 时 `files/logs/` 里不会出现空白日志。
11. **修「键盘有时完全不出现」**：收严实体键盘判定（避免误进紧凑候选栏空白态），并给键盘内容高度加上下限兜底，防止窗口变成看不见的空壳。
12. **修编码注释 + 面板兜底 + 改名换包名**：单字母音节候选旁注释补 `always_show_comments`；`onCreateInputView` 加异常兜底不让单次失败杀进程；应用名改「输入法」、包名 `com.shurufa.ximelite`、版本 `3.6.1-lite`。

## 产物清单

| 文件 | 说明 |
| --- | --- |
| `Xime-3.6.1-lite-arm64-v8a.apk` | 已签名的 release 安装包（R8 混淆 + 资源优化） |
| `xime-offline-changes.patch` | 相对原仓库的全部代码改动（十二轮合并，`git diff --binary`；已用全新克隆验证 `git apply` + `compileReleaseKotlin` 通过） |
| `xime-test.jks` | 本次签名用的测试密钥（`keyAlias=xime`，`storePassword/keyPassword=xime123456`） |

包信息：

- 应用名「输入法」，包名 `com.shurufa.ximelite`，versionName `3.6.1-lite`，versionCode `20261205`
- minSdk 28 / targetSdk 35 / compileSdk 37
- 体积 14.96 MB（15,679,425 字节），SHA-256 `0880923ab4ba1b22b7911cce65a64001293c3b3be9326025bcd04eb12560a7b9`
- 签名：V2，证书 `CN=Xime Test`（自签测试证书，SHA-256 `d05d04b5954e98fb4dbdf69b982b47b172f5ce87bb3ee86ab0675fb52aaa0623`）

## 构建环境

JDK 17.0.21、Gradle 9.9.2（wrapper）、Android SDK Platform 37.2、Build-Tools 37.0.0、NDK 29.0.14206865、CMake 3.22.1；`ndk.abiFilters` 限定 arm64-v8a，包内 `lib/` 只有四个 so：`libmnn_jni.so`、`librime_jni.so`、`libzstd-jni-1.6.0-1.so`、`libandroidx.graphics.path.so`（`libasr_jni.so` 已随 ASR 原生目标删除，`librime-correction` 插件也已从原生构建中摘除，`librime_jni.so` 由 6.39 MB 降到 6.31 MB）。

## 已移除的内容

**权限（应用层已无联网能力）**

- 删除 `INTERNET`、`ACCESS_NETWORK_STATE`、`ACCESS_WIFI_STATE`，移除 `networkSecurityConfig` 引用。第五轮再删 `RECORD_AUDIO`，最终只剩 `VIBRATE`、`WAKE_LOCK`（外加库自带的 `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`）。

**联网插件与扩展商店（整站移除）**

- `ai-reply`、`ai-write`、`qwen-translate`、`funasr-asr`、`tencent-asr`、`volc-asr`、`webdav-backup`、`webdav-clipboard-sync`、`s3-clipboard-sync`、`ximed-clipboard-sync` 全部删除
- 扩展商店首页与方案/模型/插件/布局市场、远程索引解析、`ModelIndexLoader`/`ModelDownloader`、方案远程下载与依赖自动下载、各处「从 URL 导入」入口
- 局域网无线导入（Ktor）与设备互联（P2P）、剪贴板同步通道

**第二轮：内置方案只剩两个**

- 保留 `pinyin_simp`、`t9_pinyin`；其余五笔/英文/数字等方案及其词典在 Gradle 解包任务 `downloadRimeScheme` 里按白名单过滤
- 重写 `default.yaml` 的 `schema_list`、清掉 `default.custom.yaml` 中的同名 patch；解出的 `assets/rime/` 只剩 24 个文件、3.1 MB

**第二、三轮：五个设置页（代码 + 路由一并移除）**

- 「插件管理」`PluginsSettingsScreen`/`PluginDetailScreen`/`PluginConfigFormScreen`、路由 `plugins`/`plugin_settings`
- 「智能联想」`SmartPredictionSettingsScreen`、路由 `smart_prediction`
- 「智能纠错」`CorrectionSettingsScreen`、路由 `correction`
- 「模型管理」`ModelLocalScreen`、路由 `model_local`
- 「语音转文本」`SpeechToTextSettingsScreen`、路由 `speech_to_text`

## 第四轮：删插件运行时 + 手写 + 五笔

**插件运行时（不只是页面）**

- 模块与目录：`plugin-core`（97 个 Kotlin 文件、7.6 MB）、`plugins/`（`kaomoji`/`meme-bunny`/`quick-phrase`/`typing-stats`）、`app/src/main/assets/plugins/`、`app/.../plugin/`（`ExtensionManager`、`PluginManager` 宿主侧封装、`DevPluginInstaller`、`DevPluginInstallActivity`、加密与宿主 API 实现等 11 个文件）整体删除；`settings.gradle.kts`、`app/build.gradle.kts`、`AndroidManifest.xml` 同步去掉引用
- 事件与变换：`PluginEventDispatcher`、`CandidateTransformCoordinator`（含 `PluginCandidateSnapshot`、`T9CandidateInjection`）删除，输入法服务里的事件派发、候选变换调用与 `text_committed`/`input_changed` 上报一并清除
- 工具面板：`ToolPanel`、`InfoPanel`、`OverlayRoute.ToolPanel`、面板输入框 holder、`openToolPanel`/`closeToolPanel`/面板生成轮询/字段输入/动作分发等一整套删除；键盘回调里的 6 个 `onToolPanel*` 回调、状态模型里的 11 个 `toolPanel*` 字段同步删除
- 工具栏：`ToolbarButtonItem.Plugin` 与 `resolveToolbarButtonItem(id, pluginItems)` 收敛为只解析内置按钮，插件按钮图标分支删除；「工具栏自定义」不再接收插件按钮
- 表情面板：插件分类 tab、插件图片表情网格、`PluginEmojiButton`、`EmojiCategory` 的 6 个插件字段删除，面板只剩内置分类 + 最近使用
- 语音：插件 ASR 后端选择删除，识别固定走本地离线引擎（`SpeechRecognitionManager`、`VoiceRecognitionHandler` 去掉插件分支与插件名显示）
- 备份/同步：云端备份与远端同步的插件通道（`backupNow`/`listRemote`/`restore(plugin…)`/`remoteSync`）删除，只保留本地打包与本地恢复
- 导入：`.xipk` 不再安装，统一返回「不支持的文件类型」；`ImportResult.Plugin` 分支清除
- 其他：`SettingsPreferences` 删除插件启用/插件开发模式等偏好，开发页「插件开发模式」开关删除，日志页插件错误区块与诊断文本函数删除，剪贴板 SHA-256 改为本地实现

**手写**

- 整包删除 `handwriting/`（`HandwritingEngine`、`HandwritingNativeEngine`、`HandwritingInference`、`StrokeRenderer`、`OverlappedHandwritingRecognizer`、`WubiLookup`、`capture/*`）与 `HandwritingKeyboardLayout`、`HandwritingLookupKeyboard`、`HandwritingCaptureScreen`
- `KeyboardPage`/`KeyboardViewState`/`KeyboardView` 去掉手写主类型、手写布局分支、手写候选与工具栏入口；`KeyboardLayoutScreen` 折叠手写找字分支
- 方案层的「手写虚拟方案」机制删除（`SchemeFiles`、`SchemeStore`、`SchemaManager`、`SchemaSettingsViewModel`、`SettingsPreferences`），`xime.yaml` 的 `keyboard.handwriting` 段一并移除
- 服务层删除 `initRimeEngine`/`onStartInput` 的手写分支、手写键盘高度特例、`finalizeHandwritingPrediction` 与引擎释放；AIDL `IInferenceService.recognizeHandwriting`、`InferenceService`/`InferenceClient` 的手写接口、`ModelInfo` 的手写分类删除
- 模型侧删除 `ochwpro.mnn` 常量与 legacy 迁移表项

**五笔**

- `assets/corrector/wubi_freq.bin` 删除；整个 `correction/` 包（`CorrectionNative`、`CorrectionPriors`、`KeyTapLogger`）删除——该「邻键误触纠错」的数据与判据都是五笔专用
- 连带清理：`XimeApplication` 的先验初始化、`ImeKeyRouter` 的 `KeyTapLogger` 记录、`RimeEngine` 的 `correction_translator` 注入、`KeyButton` 的 `recordTap`、开发页「按键坐标日志」开关与设置偏好

## 第五轮：删离线语音 + 关于页作者

**离线语音（整套 STT）**

- `speech/` 整包删除：`SpeechRecognitionManager`、`VoiceRecognitionHandler`、`AsrNative`、`AsrBackend`/`AsrBackendFactory`、`OfflineAsrBackend`、`AsrModelManager`、`AsrSupport`、`SpectrumAnalyzer`、`SpeechTypes`、`models/`
- 服务层删除 `AsrInferenceService`（`:asr` 独立进程）、`AsrInferenceClient`、`VoiceButtonState`；Manifest 去掉该服务与 `RECORD_AUDIO` 权限；`PermissionHelper` 与 `MainActivity` 的录音授权流程删除
- 原生层删除 `app/src/main/jni/asr/`（`asr_jni.cc`、zipformer2 模型、流式识别器、特征提取）与 `mnn_handwriting_jni.cc`，`CMakeLists.txt` 去掉 ASR target、MNN 强校验与 `third_party/knf` 子目录
- 键盘层清理语音模式：`MainType.VOICE`、`ToolbarButton.VOICE`、`GestureAction.VOICE`、语音占位行、空格长按进语音、候选栏识别频谱、九键/笔画空格语音分支、面板 voice 单元格全部删除；`VoiceKeyboardLayout`、`VoiceKeyboardContainer` 换成精简的 `KeyboardContainer`
- 状态模型删除 `isSttEnabled`/`isVoiceMode`/`voiceSticky`/`voiceButtonState`/`voiceRecognitionState`/`voiceRecognizedText`/`voiceAmplitude` 等全部语音字段，`SettingsPreferences` 的 STT 偏好与插件网络授权块删除，`ModelCategory.ASR` 与 `asr_models/` 迁移表项删除
- `xime.yaml` 中 7 处 `long_press: 语音` 删除，空格键不再有语音动作；`OfflineAsrSettings`、`OfflineModelCard`、`OfflineAsrEngineSelector` 等设置组件删除，`R.drawable.voice` 图标删除

**关于页作者**

- `AboutScreen` 删除整块「作者信息」卡片（标题、`Kor1 (kingzcheung)`、GitHub 跳转、人像图标），保留「源代码」卡片；副标题改为「基于 Rime 构建的离线输入法，内置简体拼音与拼音九键」

## 第六轮：删笔画 + 残留清理

**笔画键盘（整套移除）**

- 删除 `StrokeKeyboardLayout.kt`（九宫格笔画布局），`KeyboardLayoutState.Stroke`、`KeyboardViewState.StrokeFull`、`KeyboardLayoutAction.SwitchToStroke`、`KeyboardDispatchAction.SwitchToStroke`、`MainType.STROKE` 全部移除，`MainType` 只剩 `FULL`
- 键盘视图与布局屏里的笔画分支、`strokeOnKeyPress`、`getStrokeSideSymbols()` 左栏符号、笔画键面圆角/间距档删除
- `KeysConfigHelper` 删除 `KeyboardStrokeConfig`/`KeyboardStrokePartial`/`DEFAULT_STROKE_SIDE_SYMBOLS`、笔画段按段装载与缓存、`parseKeyboardStrokeFromAssets`/`mergeStrokeConfigs`/`parseKeyboardStrokeYamlPartial`/`getStrokeKeyGesture`，段类型枚举去掉 `stroke` 与 `handwriting`
- `xime.yaml` 删除整个 `keyboard.stroke` 段（side_symbols、九个笔画键手势与空格上滑）、`key.stroke`/`key.stroke_tablet` 间距覆盖与相关注释
- 原生层摘除 `librime-correction`：删除 `librime_jni/correction_jni.cc`、`CMakeLists.txt` 中的源文件与头文件路径、`Rime.cmake` 里 `librime-correction` 的符号链接；顶层 `correction` 配置段与 `correctionSchemas()`、`FileLogger.correctionSinkPath()` 一并删除

**手写残留**

- `ImportedDictManager` 的 `handwriting` 方案判定删除；`SettingsPreferences` 里手写方案标记相关注释清除；`SECTION_TYPE_HANDWRITING` 从段类型枚举移除
- 相关文案与注释（「手写找字」「请先下载手写模型」「手写数据采集」等）随死文案清理一并删除

**死文案与死资源**

- 以「代码与资源 XML 中是否仍有引用」为准做了一次全量比对：从 `values*` 各语言 `strings.xml` 删除 **587 个字符串（共 1173 条，跨语言）**，`UiTextFallback` 同步删除 574 条映射；语音、笔画、手写、插件、联网相关文案基本清零
- 删除已无任何引用的 `assets/www/`（632 KB 的旧「导入方案」H5 页面）与 `assets/corrector/channel.mnn`（36 KB 纠错模型）
- 「关于」页隐私说明同步校正：删掉「联网与网络访问」「可选插件」「语音与麦克风」三节，权限与剪贴板两节改写为当前真实行为（只有振动、唤醒锁；剪贴板不出设备）；关于页副标题改为「基于 Rime 构建的离线输入法，内置简体拼音与拼音九键」
- 清理单测中引用已删功能的文件（语音 3 个、手写 3 个、插件/候选变换/模型索引各 1 个、笔画手势 1 个），其余测试里的笔画/手写断言一并更正

## 第七轮：清远程模型与市场索引

**配置**

- `xime.yaml` 删除顶层 `xime_index` 段（4 个 jsDelivr / index.ximei.me / raw.githubusercontent 镜像基址）与相关注释；`config-merge-rules` 式说明里不再提 `base_urls`
- `KeysConfigHelper` 删除 `XimeIndexConfig`、`DEFAULT_INDEX_BASE_URLS`、`XimeConfig.xime_index` 字段、`mergeXimeIndex()` 与 `loadXimeIndexConfig()`（后者早已无调用方）
- `SettingsPreferences` 删除 `prediction_model_repo` 键与 `getPredictionModelRepo/setPredictionModelRepo`（默认值是一个 modelscope 仓库地址）

**模型清单与下载链路**

- 删除 `ModelManager`（模型清单/下载/删除的唯一入口，清单恒为空、下载恒返回错误）与 `ModelInfo`（`ModelInfo`/`ModelVersion`/`ModelFile`/`ModelDownloadState`/`ModelCategory`），这些类型原本只服务已删的「模型管理」页
- 删除残留的 `ModelManagementViewModel`、`SmartPredictionSettingsViewModel`（页面在第三轮删除，ViewModel 一直没人引用）
- `MarketVersionStore` 删除模型版本读写（`getModelVersion`/`getAllModelVersions`/`setModelVersion`/`removeModelVersion`），只保留方案包版本
- 「存储空间」页清模型改为直接清空 `files/models/` 目录（模型只能由用户手动放入，没有清单需要逐项对账）

**保留**

- 离线联想本体不变：`ModelStorage`（模型目录、旧路径迁移、废弃 ONNX 清理）、`ModelRuntime`（模型生命期）、`AssociationEngine`/`InferenceService` 都保留，模型仍从 `files/models/<id>/`（`model.mnn` + `vocab.json`）加载
- 单测/设备测同步：删掉 `XimeIndexParserTest`（解析器早在第一轮随市场移除）、`xime_index` 合并相关用例、`predictionModelRepoSettings` 与 `sttSettings` 两个过期用例

## 第八轮：清过期测试 + 修部署日志

**部署报错的根因与修法**

- 日志里的 `RimeConfigHelper: Failed to copy: rime/english.dict.yaml` / `rime/english.schema.yaml` 来自 `ensureBuiltinSchemaFiles()`：它模拟「老版本升级时补齐新增的 english 方案」，每次部署都尝试从 `assets/rime/` 复制 `english.schema.yaml`、`english.dict.yaml`、`lua/english_spacing.lua`——这三个文件在第二轮白名单里已被剔除，`Assets.open()` 必然抛 `FileNotFoundException`，被 `copyAssetFile` 记成 `Failed to copy`
- 整个 `ensureBuiltinSchemaFiles()`（两个重载）删除，`RimeConfigHelper` 初始化与 `SchemeDeployer.deploy()` 里的三处调用同步移除；英文方案已不在内置方案表里，这段补齐逻辑没有任何存在意义
- `downloadRimeScheme` 白名单再剔除 `README.md`（上游五笔方案说明）与 `lua/english_spacing.lua`（只服务英文方案的空格 filter），`assets/rime/` 由 24 个文件降到 22 个

**过期测试清理（测试源集此前无法编译）**

- 插桩测试 `androidTest`：删 `PluginEnabledStateTest`（整文件测已删的插件启用偏好）、`SettingsPreferencesTest` 里两个插件用例、`handwriting`/`plugin`/`speech`/`p2p`/`model`/`clipboard-sync` 六个目录、`MnnPredictionV2ModelTest`、`MnnBackendBenchmarkTest`，以及 `asr_*.wav` 测试素材；`InputMethodIntegrationTest` 只留不依赖插件的 `testRimeDirectorySetup`，`KeyboardViewTest` 去掉已删的 `SpaceKeyButton` 用例，`ClipboardManagerTest` 去掉走 P2P 同步导入的用例
- 单元测试 `test`：删除 25 个整文件（插件 5、P2P 2、语音 2、剪贴板同步 2、市场下载 2、无线导入/文件树/同步管理、`ToolPanelLayout`、插件诊断与设置 schema、`MarketVersionAction`、备份状态文案、英文方案等已删功能的测试），并从 `KeyboardGestureConfigTest`、`KeyboardPanelConfigTest` 一类仍有效的文件里摘掉语音/笔画断言；`SchemaAsciiDefaultTest`（整文件测英文方案）、`ImportManagerUploadTest` 的 `.xipk` 用例同步清掉
- 结果：`compileDebugUnitTestKotlin`、`compileDebugAndroidTestKotlin` 均通过，`testDebugUnitTest` 1004 个用例全绿

## 第九轮：删九款配色

- 从 `assets/xime.yaml` 的 `color_schemes` 删除 9 个主题：`sakura_pink`（樱花粉黛）、`sky_blue`（晴空浅蓝）、`mint_green`（薄荷浅绿）、`lilac_purple`（丁香浅紫）、`peach_orange`（蜜桃浅橙）、`cream_beige`（奶油米白）、`kitosonita_landscape`（夜幕之影）、`mrfawdi_nature`（暮色之桥）、`olivcelso_desert`（大漠流金）
- 三款图片背景主题的专用背景图一并删除：`assets/themes/lll-sh-silhouette-bg.jpg`、`nordseher-bridge-bg.jpg`、`olivcelso-desert-bg.jpg`（共 537 KB，删除主题后已无任何引用，`themes/` 目录整体消失）
- 剩余 13 款：动态配色、薰衣草紫、海洋蔚蓝、落日橙光、沉稳石墨、浪漫玫瑰、青碧如水、极光青蓝、落日余晖、深海渐变、紫梦渐变、玫瑰渐变、森林迷雾；默认亮色 `lavender_purple` / 暗色 `slate_gray` 未受影响
- 主题列表由 `xime.yaml` 动态解析，代码里没有任何按 id 硬编码的引用，删除只需改配置；`rose_pink` 的注释里提到旧主题名的地方一并改写

## 第十轮：没有告警和错误时不生成空白日志

**应用日志（`FileLogger`）**

- 原来 `init()` 里直接 `FileWriter(logFile, true)` 打开当天文件，Release 构建只有 `w`/`e` 级才落盘，于是每次启动都在 `files/logs/` 留下一个 0 字节的 `kime_<日期>.log`
- 改为懒创建：`init()` 只记录日志目录、跑一次旧日志清理并启动写线程，不再建目录、不再建文件；`ensureWriter()` 在**第一次真正写日志**时才 `mkdirs()` + 打开文件（超过 5 MB 的滚动逻辑保留）
- 连带调整：`clearAllLogs()` 先关闭句柄再删文件，且不再立刻重建空文件；`reopenLogFile()`（日志页删掉当天文件后调用）只关句柄、置空，等下次写盘再建；`flushNow()` 无句柄时直接返回；`getCurrentLogFile()` 在未写盘时返回 `null`
- 并发细节：`writer`/`logFile` 加 `@Volatile`，`ensureWriter()` 在 `writeLock` 内创建，避免写线程与崩溃回调重复打开

**原生崩溃日志（`native_crash.log`）**

- `nativeInstallSignalHandler` 原本用 `open(..., O_CREAT)` 预开 `files/logs/native_crash.log`，保证信号处理函数里不做 `open`——代价是每次启动都留一个空文件
- 改为初始化期只备好路径（以及 1 MB 上限的清理），fd 延迟到**真正收到信号时**由 `xime_open_crash_log()` 打开；bionic 的 `open` 是 syscall 包装、不分配内存，在 handler 内调用是安全的
- 崩溃处理器其余逻辑不变：只写 `write`/`_Unwind_Backtrace`/手工格式化，写完 `fsync` 后恢复默认处理器并 re-raise，系统 tombstone 照常生成

## 第十一轮：修「有时无法唤起键盘面板」

**现象**：点输入框后键盘一点不出来，再点也不出来，切到别的应用再回来才正常。

**根因（两处，都会表现成"完全没有键盘"）**

1. **几何塌陷 → 透明空壳**：非浮动模式下输入法窗口背景被设成全透明，键盘全部由 Compose 绘制，容器高度由 Compose 的 `SideEffect` 写回。上一次显示被打断时（拖拽发送收起、方案部署后 `requestHideSelf`）容器高度可能停在 0，窗口又按内容高度自撑成 0 高：系统认为键盘已弹出，用户看到的却是一片空。此时再点输入框不会重新走测量流程，必须切应用触发一次完整显示才恢复。
2. **实体键盘误判 → 紧凑候选栏空白态**：原判定只看 `Configuration.keyboard != KEYBOARD_NOKEYS`，ROM 在折叠屏、投屏、蓝牙键盘或皮套断开后可能残留上报。一旦误判为有实体键盘就进入紧凑模式，而**没有候选时紧凑模式什么都不画**，同样表现为"键盘完全不出现"。

**改动**

- 新增 `service/KeyboardShowGuard.kt`：`hasPhysicalKeyboard()` 在配置位之外追加 `KeyCharacterMap.deviceHasKey(KEYCODE_A)`（真实设备能力），三处判定（`onStartInputView`、`onConfigurationChanged`、实体键盘检测开关监听）统一走它，误报时不再进紧凑模式
- 同一对象提供内容高度下限：`MIN_SANE_CONTENT_DP = 60`，异常时退回设置里的键盘高度，再兜底 260dp
- `onCreateInputView` 的 `SideEffect` 写高度前先过一遍下限判定，容器不会再被压成 0（紧凑/浮动模式不受影响）
- 新增 `onWindowShown()` 里的 `ensureVisibleContentHeight()`：每次显示校验容器高度与窗口高度，发现异常立即按设置高度重建并记一条 `w` 日志，下次再出现可从日志定位

**验证**：`testDebugUnitTest` 1010 个用例全绿（新增 `KeyboardShowGuardTest` 6 例，覆盖下限判定与各级回退）；`assembleRelease` 通过，`apksigner verify` 为 V2 签名、arm64-v8a。

**补丁修复**：上一轮补丁缺 `service/KeyboardContainer.kt`（第五轮新建时为未跟踪文件，`git diff HEAD` 抓不到），干净克隆应用补丁后会报 `Unresolved reference 'KeyboardContainer'`。本轮已把该文件（连同新增文件）以 `git add -N` 纳入补丁，并用全新克隆实测 `git apply` + `compileReleaseKotlin` 均通过。

### 补充修复：MIUI/HyperOS「短语」崩溃打掉输入法进程

拿到现场日志后定位到另一条独立成因，日志尾巴长这样：

```
[E] CrashHandler: Uncaught exception on thread: main
android.content.ActivityNotFoundException: Unable to find explicit activity class
  {com.miui.phrase/com.miui.phrase.AddPhraseActivity}
    at miuix.textaction.Phrases.triggerToAddPhrases(Phrases.java:221)
    at com.miui.phrase.query.QueryPhraseTask.onPostExecute
```

- 栈里**没有一帧是曦码的代码**：是 HyperOS 把「短语（miuix.textaction）」注进 EditText 的文本选择浮窗，点它去拉起 `com.miui.phrase.AddPhraseActivity`，而该机型上这个 Activity 根本不存在 → 主线程 `ActivityNotFoundException` → 整个进程被杀
- 键盘里的快捷发送表单有两处原生 EditText，是我们进程内唯一能触发这个入口的地方。**输入法进程这样被杀掉后，系统仍认为输入法处于绑定状态**，再点任何输入框都不会有反应，切一次应用让系统重新绑定时才恢复——正是"键盘完全不出现"的表现
- 处理：新增 `service/ImeTextGuards.kt`，两处输入框设置 `customSelectionActionModeCallback` 且 `onCreateActionMode` 返回 `false`，系统文本操作浮窗不再创建（长按选中、拖光标照常，只是不再弹那个带「短语」的菜单），从源头去掉崩掉输入法的入口
- 崩溃日志补充进程名（`(process=com.kingzcheung.xime:ime)` 之类），下次能直接判断崩的是输入法进程还是设置进程

> 说明：如果是**别的应用**里点「短语」导致它自己崩溃，那属于系统缺陷，第三方输入法无法拦截；本次修的是我们进程内的触发点。

### 补充修复：候选只出 5 个 / 简体拼音没有编码注释

这两个现象同源，都是**方案包按 PC 版发布**带进来的默认值：

- `pinyin_simp.schema.yaml` 里写着 `menu: page_size: 5` —— 引擎一页只返回 5 个候选，候选词短的时候一行填不满，右侧留一大片空白；关掉编码注释后看起来更明显
- `pinyin_simp` 的 translator 没有 `spelling_hints` —— librime 只在开启该配置时才把候选读音当 `comment` 返回，于是「编码注释」打开也什么都没有；九键方案自带 `spelling_hints: 100`，所以九键一直有注释，只有简体拼音没有

**改动**：新增 `rime/BuiltinSchemeDefaults.kt`，在方案文件加载前做一次幂等修正（按内容判断，不靠"只跑一次"的记账，rime 目录被清理/换机恢复后也能重新生效）：

- `menu/page_size: 5` → `20`（与设置里「每页候选词数」默认值 20 对齐，用户调过的不动）
- 简体拼音补 `translator: spelling_hints: 9`
- 九键方案原本没有 `menu` 段（一直继承 PC 默认 5），补一段 `menu: page_size: 20`

改的是用户目录里已复制的方案文件，覆盖安装也生效，不需要先卸载清数据。设置页的「每页候选词数」仍在运行时覆盖之上生效。

**验证**：`testDebugUnitTest` 1017 例全绿（新增 `BuiltinSchemeDefaultsTest` 7 例，覆盖页大小替换、注释补写、已有自定义值不动、九键无 menu 时补段）；`assembleRelease` 通过。

## 第十二轮：编码注释不显示 + 面板唤起兜底 + 改名换包名

### 修复：简体拼音开启「编码注释」，e / a / o / n / m 出的候选旁没有注释

现象很特别：**只有这一组单字母**没有注释，zh / ch / sh 这类多字母以及九键都正常。三层原因叠在一起：

1. **方案层**：`pinyin_simp.schema.yaml` 的 translator 没有 `spelling_hints`，librime 不会返回候选读音 —— 上一轮已补上（九键方案自带 `spelling_hints: 100`，所以九键一直有注释）。
2. **引擎层（本轮根因）**：补了 `spelling_hints` 后仍差一步。librime `src/rime/gear/script_translator.cc` 判断要不要把读音写成候选注释：
   `if (!spelling.empty() && (always_show_comments || spelling != preedit)) set_comment(...)`
   单字母音节 `e`/`a`/`o`/`n`/`m` 的读音和预编辑串**完全一样**，条件不成立，注释被丢掉；`zh` 之类双字母的音节注释是 `zh`、预编辑是逐键串，两者不同，所以能显示。
3. **配置层**：只有 `translator/always_show_comments: true` 才会强制显示这类"和输入一模一样"的注释。九键方案文件里本来就写着这个开关，这也解释了为什么只有简体拼音坏。

**改动**：`BuiltinSchemeDefaults`（v1 → v2）在改写方案时给简体拼音补上 `always_show_comments: true`；九键不加（它已经有了，且 T9 用 comment 反推预编辑串，不能改语义）。同时把调用点从"仅异步初始化"扩到**两条初始化路径**（`initializeRimeDataAsync` 与 `initializeRimeData`），避免走同步路径的设备漏掉修正。

### 修复：输入法面板后台被唤起时的兜底

`XimeInputMethodService.onCreateInputView()` 原来直接 new 容器并建 Compose 视图，中途任何异常都会打穿到系统回调，**把整个输入法进程带走**；进程死掉后系统仍认为输入法处于绑定状态，再点输入框没有任何反应。

- 现在整段包进 try/catch，失败只记 `FileLogger.e` 并返回 `null`：`null` 不会被系统缓存，下次弹出会重新回调，单次失败可自愈
- `onConfigurationChanged` 里重建视图的调用同步改成 `onCreateInputView()?.let { setInputView(it) }`
- 原有的 `onTrimMemory` / `onLowMemory` 保留（释放 MNN 会话 + 立刻刷盘日志），但这只能降低被系统回收的概率，**不能阻止厂商 ROM 杀后台**

> 关于"避免系统杀关键进程"：本包**不引入常驻前台服务**。输入法本身是系统绑定服务，再挂一个前台服务会多出一条常驻通知，MIUI/HyperOS、ColorOS 等会直接拦截或降级，反而更容易被判为异常。实际有效的是系统侧设置，见文末「使用与注意事项」第 8 条。

### 改名 / 换包名 / 换版本

- 应用名与输入法列表名：`曦码输入法` → **输入法**（`app_name`、`ime_service_label`、`settings_title`，含 zh-rHK / zh-rMO）
- 包名：`com.kingzcheung.xime` → **`com.shurufa.ximelite`**（`applicationId`；代码命名空间仍是 `com.kingzcheung.xime`，只改安装身份，不动源码目录）
- 版本：`3.6.0-alpha.6` / `20261202` → **`3.6.1-lite` / `20261205`**
- 「关于」页源码入口：`github.com/ximeiorg/Xime` → **`https://github.com/lhj1618GitHub/Xime-lite`**（仓库、releases、许可证条目、隐私政策文案里的旧地址一并替换）

### 构建

JNI 源码本轮没有任何改动，所以构建时用 `-PusePrebuiltNative` 跳过 CMake，直接复用上一版编译出的 `librime_jni.so` / `libmnn_jni.so` 打包（两个 so 的 SHA-256 与上一版一致：`019a6ae4…c32d68`、`d6469774…66ce5`）。该开关只影响构建耗时，不改变包内容；不加这个参数仍会正常走 CMake 全量编译。

**验证**：`testDebugUnitTest` 1020 例全绿（`BuiltinSchemeDefaultsTest` 扩到 10 例，新增"单字母注释开关被写入 / 已存在不重复写 / 关闭时不写"3 例）；`assembleRelease` 9 分 20 秒通过；`apksigner verify` V2 签名、证书未变；`aapt2 dump badging` 确认 `package=com.shurufa.ximelite`、`versionName=3.6.1-lite`、`application-label=输入法`；包内 `lib/` 仍是四个 so。

## 保留的本地功能

Rime 引擎（简体拼音 / 拼音九键）、26 键与九键键盘、主题与自定义、本地剪贴板历史与快捷短语、本地方案与词库导入、本地完整备份与恢复、离线联想（MNN）。笔画键盘已随本轮移除，只剩 26 键全键盘与拼音九键两种主键盘。

## 使用与注意事项

1. 本包包名已换成 `com.shurufa.ximelite`，与原版（`com.kingzcheung.xime`）**是两个独立应用**，装不上是正常的覆盖关系：先卸载旧版（含前几轮的曦码测试包）再装本包；两版并存会多出一个输入法条目，请到「设置 → 系统 → 语言和输入法」里只保留一个。
2. 离线联想**保留但默认无模型**：把模型放到应用私有目录 `files/models/<模型ID>/` 即可启用（`adb push` 或 root 文件管理器）。设置页已无对应入口，这部分以默认配置运行。
3. 语音输入已整体移除，键盘上不再有麦克风键与长按语音，也不再申请麦克风权限；旧版本遗留的 `files/asr_models/` 目录不会被读取（可在「存储空间」页清理）。笔画键盘同样整键移除，键盘只剩 26 键与九键。
4. 本包**不支持任何插件**：`.xipk` 无法安装，`files/plugins/` 下的旧插件目录不会被加载（可从「存储空间」页看到并清理残留）。
5. 手写、五笔、笔画键盘都已从代码层面移除：无法通过导入方案恢复手写或笔画；五笔只能作为普通 Rime 方案从「方案管理」导入（不再有原生五笔专用纠错，也没有笔画/手写键盘可切）。
6. 备份包导出到系统「下载」目录：`Xime完整备份-<机型>-<日期>.zip`，只含本地数据，云端上传通道已不存在。
7. 换包名后应用私有目录也换了（新目录 `Android/data/com.shurufa.ximelite/`），旧包的方案、词库、剪贴板历史**不会自动继承**。需要保留的话：旧版里导出「完整备份」，新版里导入即可。
8. 想减少后台被杀：在系统设置里给「输入法」关闭省电策略（MIUI/HyperOS：省电策略→无限制）、允许自启动、在最近任务里下拉锁定；并把「电池优化」里本应用设为不优化。输入法进程被系统回收后，下一次点输入框会自动重新绑定，但正在编辑的应用偶发需要重新点一次。

## 复现构建

```bash
git clone --depth 1 --branch v3.6.0-alpha.6 https://github.com/ximeiorg/Xime.git
cd Xime
git config -f .gitmodules submodule.librime.url https://github.com/ximeiorg/librime.git
# 子模块清单里含已删除的 third_party/libximep2p，整条 update 会中断，需要逐个拉
git submodule update --init --force --depth 1 app/src/main/jni/librime
git submodule update --init --recursive --force --depth 1 app/src/main/jni/librime
git submodule update --init --force --depth 1 app/src/main/jni/MNN app/src/main/jni/snappy \
    app/src/main/jni/librime-lua app/src/main/jni/librime-lua-deps \
    app/src/main/jni/librime-octagram app/src/main/jni/librime-predict
rm -rf app/src/main/jni/librime/plugins/lua/thirdparty   # 空目录会让 CMake 跳过 Lua 拷贝导致找不到 lua.h
git apply xime-offline-changes.patch
rm -f gradle/gradle-daemon-jvm.properties                # 该文件声明 JDK21，用 17 编译需移走
cp xime-test.jks app/ && printf 'storeFile=xime-test.jks\nstorePassword=xime123456\nkeyAlias=xime\nkeyPassword=xime123456\n' > app/keystore.properties
./gradlew :app:assembleRelease
```

> 内存 4 GB 的机器建议把 `gradle.properties` 的 `org.gradle.jvmargs` 降到 `-Xmx1536m -XX:MaxMetaspaceSize=512m`，并关闭并行。原生未缓存时完整编译约 25 分钟，仅 Kotlin 改动约 6 分钟。

产物：`app/build/outputs/apk/release/Xime-3.6.1-lite-arm64-v8a.apk`。

JNI 没改动时可以加 `-PusePrebuiltNative` 跳过 CMake，把上一次编好的 `prebuilt-libs/lib/arm64-v8a/*.so`（`librime_jni.so`、`libmnn_jni.so`）直接打进包，纯 Kotlin 改动的出包时间从约 25 分钟降到 9 分钟左右。

## 源码目录（`xime/`）

`xime/` 是上述十二轮改动**已合入后的完整源码**，不是原始仓库 + 补丁，克隆后不需要再 `git apply`。

- 应用名「输入法」，`applicationId com.shurufa.ximelite`，versionName `3.6.1-lite`，versionCode `20261205`（代码命名空间仍为 `com.kingzcheung.xime`）
- 子模块（librime 用的是 ximeiorg 的 fork、MNN、snappy、librime-lua、librime-lua-deps、librime-octagram、librime-predict）只保留引用，克隆后需要拉取。因为源码放在 `xime/` 子目录，`.gitmodules` 必须放在**仓库根**并带 `xime/` 前缀（git 只认仓库根的 .gitmodules），所以子模块命令请在仓库根执行
- 已从 `.gitmodules` 摘掉上游那个已不存在的 `third_party/libximep2p`，`git submodule update` 不会因此中断
- 签名用的 `.jks` 与 `keystore.properties` **不在仓库里**，放在仓库根目录单独下载，或自行用 `app/keystore.properties.example` 生成

构建（JDK 17）：

```bash
git clone https://github.com/lhj1618GitHub/Xime-lite.git
cd Xime-lite
git submodule update --init --recursive --depth 1   # 7 个子模块，路径都带 xime/ 前缀
cd xime
rm -rf app/src/main/jni/librime/plugins/lua/thirdparty   # 空目录会让 CMake 跳过 Lua 拷贝
rm -f gradle/gradle-daemon-jvm.properties                # 该文件声明 JDK21
cp ../xime-test.jks app/ && printf 'storeFile=xime-test.jks\nstorePassword=xime123456\nkeyAlias=xime\nkeyPassword=xime123456\n' > app/keystore.properties
./gradlew :app:assembleRelease
```

产物在 `app/build/outputs/apk/release/`。`librime` 子模块若拉不动，先执行 `git config -f .gitmodules submodule.librime.url https://github.com/ximeiorg/librime.git`。

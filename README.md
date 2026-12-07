# Xime-lite（曦码精简离线版）

基于 [Xime](https://github.com/ximeiorg/Xime) `v3.6.0-alpha.6`（commit `eb692a78`）改出的**纯离线精简版安卓输入法**。源码即本仓库根目录，`app/` 是主模块。

- 应用名：**输入法**
- 包名：`com.shurufa.ximelite`
- 版本：**3.6.2-lite**（versionCode `20261206`）
- 仅提供 **arm64-v8a**，APK 已签名可直接覆盖安装
- Android 9.0（API 28）及以上

---

## 与原版的差异

**词库**

- 默认词库文件导出格式为 txt，简单易维护
- 额外支持其它主流输入法的词库文件导入
- 导入时选择要挂载的方案
- 导入后自动生成派生词库，不改动原方案的词典文件

[词库文件](./dict/)支持以下类型

- 搜狗输入法
    - .scel
    - .bin
- 百度输入法
    - .bdict
    - .txt
- QQ拼音输入法
    - .qcel
    - .qpyd
- 微软输入法
    - .dctx
- Fcitx5
    - .dict
    - .txt
- 按内容识别
    - .txt


**离线化**

- 移除全部联网能力：网络权限、在线词库/方案市场、模型下载、更新检查、无线导入、剪贴板云同步、远程模型索引
- 移除插件运行时与插件市场，不再加载任何 JS/Lua 插件

**功能精简**

- 输入方案只保留「简体拼音」与「拼音九键」
- 删除手写、五笔、笔画输入及相关模型、UI、设置
- 删除离线语音识别（STT）与 `RECORD_AUDIO` 权限
- 删除五个设置页：插件管理、智能联想、智能纠错、模型管理、语音转文本
- 配色精简，仅保留少量内置主题

**体验修复**

- 键盘偶发不显示：新增 `service/KeyboardShowGuard.kt`（实体键盘判定 + 内容高度下限兜底），`onCreateInputView()` 失败返回 null 不缓存，可自愈
- MIUI 短语崩溃：`service/ImeTextGuards.kt` 屏蔽键盘内输入框的系统文本操作菜单，避免拉起不存在的 `com.miui.phrase.AddPhraseActivity` 导致进程被杀
- 编码注释不显示：`rime/BuiltinSchemeDefaults.kt` 按内容幂等改写方案文件，为 `pinyin_simp` 补 `spelling_hints` / `always_show_comments`，单字母音节也能显示编码；`page_size` 提到 20
- 九键可挂载自建词库：`ImportedDictManager` 改为按「主翻译器是否为 `script_translator`」判断，`t9_pinyin` 也能导入词库
- 快捷发送面板编辑后无法保存：修复 Compose `AndroidView.update` 每次重组把输入框重置回初值的问题，并让键盘回车键在表单态优先提交表单而不是发给宿主应用

---

## 目录说明

```
app/                  主模块（Kotlin + Compose + Rime/JNI）
lexicon-core/         词库解析
web/                  内置静态页面
docs/                 截图与文档资源
```

---

## 构建

```bash
git submodule update --init --recursive

# 完整构建（需 NDK/CMake 编译 librime、MNN 等）
./gradlew :app:assembleRelease

# 已有预编译 so 时可跳过 CMake，出包更快
./gradlew :app:assembleRelease -PusePrebuiltNative
```

环境：JDK 17、Android SDK（compileSdk 37 / targetSdk 35 / minSdk 28）、NDK `29.0.14206865`、CMake `3.22.1`。

签名使用 `app/keystore.properties`（可参考仓库内 `app/keystore.properties.example`），**不要把真实 keystore 与密码提交到仓库**。

## 子模块

`app/src/main/jni/` 下的 `MNN`、`librime`、`librime-lua`、`librime-lua-deps`、`librime-octagram`、`librime-predict`、`snappy` 均为 git submodule，见 `.gitmodules`。

---

## 许可

沿用上游 GPLv3。原项目版权归 Kingz Cheung 及 Xime 贡献者所有；「Xime」名称与标识不在 GPLv3 授权范围内，详见 `TRADEMARKS.md`。
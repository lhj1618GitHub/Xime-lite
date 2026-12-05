# 输入法 离线测试包（arm64-v8a）

- 基于 `https://github.com/ximeiorg/Xime.git` 的 `v3.6.0-alpha.6` 标签克隆后改造，共十二轮精简和几项基础功能修复与优化
- 仅保留中文 简体拼音+拼音九键+字母+数字+符号+表情等基础键盘，不含语音、笔画、五笔、手写

## [查看精简详情](./xime/README.md)

可直接导入的词库文件

拼音九键
- [日常聊天常用语词库](日常聊天常用语-九键词库.txt) 只含有2-4字短句

简体拼音
- [日常聊天常用语词库](日常聊天常用语-简体拼音词库.txt) 内含完整的长、短句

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

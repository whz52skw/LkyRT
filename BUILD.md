# 构建说明

## 环境

| 依赖 | 版本 | 备注 |
|---|---|---|
| JDK | 21（Temurin 21） | 编译用，运行时不需要 |
| Android SDK | Platform 35 + Build-Tools 35.0.0 | `ANDROID_HOME` 指向 SDK 根目录 |
| Gradle | 8.13 | 仓库自带 wrapper 配置 |
| AGP | 见 `gradle/libs.versions.toml` | |

## 一条命令

```bash
export JAVA_HOME=/path/to/jdk21
export ANDROID_HOME=/path/to/Android/Sdk

./gradlew assembleDebug
# 产物：app/build/outputs/apk/debug/app-debug.apk
```

Windows PowerShell：

```powershell
$env:JAVA_HOME='C:\dev\jdk21'
$env:ANDROID_HOME="$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat assembleDebug
```

## 装到手机

```bash
adb install -r -g --no-streaming app/build/outputs/apk/debug/app-debug.apk
```

## 资源说明

`app/src/main/assets/` 下需要四个文件才能完整打包：

| 文件 | 用途 | 来源 |
|---|---|---|
| `engine` | 漏洞引擎（95,416 字节） | **本仓库已包含** |
| `nova.apk` | 一键安装管理器 | SukiSU Nova 官方发布（`com.sukisu.nova` v3.0.0-r1） |
| `shizuku.apk` | 一键安装 Shizuku | Shizuku 官方发布（Apache-2.0） |
| `stellar.apk` | 一键安装 Stellar | Stellar 官方发布 |

后三个是第三方安装包，仓库里带的是作者公开发布的版本；如果你只要核心功能，删掉它们也能编译（只是「一键装齐环境」那两个按钮会不可用）。

## 内存不够的机器（≤ 8 GB）

Gradle 默认堆会打爆：

```
os::commit_memory(0x…, 721420288, 0) failed
error='页面文件太小，无法完成操作' (DOS error/errno=1455)
```

在 `gradle.properties` 里压小：

```properties
org.gradle.jvmargs=-Xmx1280m -XX:+UseSerialGC -XX:MaxMetaspaceSize=384m -Dfile.encoding=UTF-8
```

并且**不要和别的 Java 任务同时跑**（这台开发机就是 10 GB 无分页文件，同时开会直接把 JIT 拉崩）。

## 改机型

只改 `app/src/main/java/com/fj/x3proot/core/Device.kt`：

```kotlin
const val EXPECT_KERNEL = "6.12.58-android16-6-g7dd0640b94c9-abogki583693127-4k"
const val ENGINE_NAME   = "shark_g7dd0640b94c9"
const val KMI           = "android16-6.12"
```

并把 `assets/engine` 换成**对应内核编译**的那份。引擎不能跨内核通用（里面写死了 `cred`/`task_struct` 等偏移）。
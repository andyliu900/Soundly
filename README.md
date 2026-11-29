# Soundly

Soundly 是一个面向 Android 的本地录音与音频增强工具，也提供可独立接入的 Kotlin SDK。它面向会议、访谈、课堂和日常语音记录中常见的需求：录下或导入一段音频，剪掉不需要的部分，改善可听性，再导出要分享的版本。录音、剪辑和增强都在设备上完成。

[下载 Soundly 1.0 APK](https://github.com/andyliu900/Soundly/releases/download/v1.0/Soundly-1.0.apk) · [发布说明与校验文件](https://github.com/andyliu900/Soundly/releases/tag/v1.0) · [SDK 接入](#接入-soundly-sdk) · [App 源码入口](#soundly-app-接入-sdk-的关键入口)

## Soundly App

<table>
  <tr>
    <td width="25%"><img src="snapshot/soundly-app/home.png" alt="Soundly 录音首页，从这里开始录音或导入音频" /></td>
    <td width="25%"><img src="snapshot/soundly-app/import.png" alt="Soundly 导入预览，显示音频元数据以及播放、裁剪和增强入口" /></td>
    <td width="25%"><img src="snapshot/soundly-app/enhance.png" alt="Soundly 增强结果，可切换试听原始与增强版本" /></td>
    <td width="25%"><img src="snapshot/soundly-app/export.png" alt="Soundly 导出完成，显示保存位置和 WAV 文件信息" /></td>
  </tr>
  <tr>
    <td align="center">录音首页</td>
    <td align="center">导入与预览</td>
    <td align="center">增强与对比试听</td>
    <td align="center">保存到设备</td>
  </tr>
</table>

截图来自 `soundly-app` 的 1.0 发布 APK。公开安装包支持 Android 8.0（API 26）及以上的 ARM64 和 x86-64 设备。在手机上打开下载的 APK，按系统提示安装。

| 能力 | 在 App 中的用法 |
| --- | --- |
| 录音 | 在首页开始录音。录音中可暂停、继续或添加标记。录音中断后，可在启动时处理可恢复的录音。 |
| 导入 | 通过系统文件选择器导入 WAV、M4A、AAC 或 MP3，在预览页查看时长、格式并试听。 |
| 裁剪与增强 | 对选中的版本进行裁剪，或选择自动增强、清晰人声、降低噪声、自然平衡。处理结果作为新版本保存在同一项目中，保留原始音频。 |
| 录音库 | 搜索和重命名录音或导入的项目，打开详情查看原始、裁剪及增强版本。 |
| 导出与分享 | 保存选中版本到设备的下载目录，或通过 Android 分享面板发送。可用导出格式取决于所选版本。 |

## 项目结构与源码运行

| 模块 | 用途 |
| --- | --- |
| [`soundly-app`](soundly-app/) | 面向用户的完整 Android App，包含录音首页、录音库、编辑、导出和设置。 |
| [`soundly-sdk`](soundly-sdk/) | 可从宿主 App 独立调用的音频能力库。 |
| [`sample-app`](sample-app/) | 演示 SDK 音频处理、播放和历史记录的示例模块。 |

使用 JDK 17 或更高版本，以及 Android SDK Platform 36。用 Android Studio 打开仓库根目录，选择 `soundly-app` 运行配置及设备。也可以在 macOS 或 Linux 上通过 Gradle Wrapper 安装调试版。

```bash
git clone https://github.com/andyliu900/Soundly.git
cd Soundly
bash ./gradlew :soundly-app:installDebug
```

公开 APK 和调试版使用同一包名。若设备已安装不同签名的 Soundly，先导出需要保留的音频，再卸载已有版本。

## 接入 Soundly SDK

### 添加依赖

SDK 要求宿主的 `minSdk` 至少为 26，并在 `gradle.properties` 中启用 `android.useAndroidX=true`。

在同一 Gradle 工程中，将 `soundly-sdk` 加入 `settings.gradle.kts`，再在宿主 App 的 `build.gradle.kts` 添加依赖。可以参考仓库的 [Gradle 配置](settings.gradle.kts) 和 [版本目录](gradle/libs.versions.toml)。

```kotlin
dependencies {
    implementation(project(":soundly-sdk"))
}
```

独立工程可以先在 Soundly 仓库根目录生成本地 Maven 制品。

```bash
bash ./gradlew :soundly-sdk:publishReleasePublicationToMyRepoRepository
```

生成目录是仓库根目录下的 `repo/`。在宿主工程 `settings.gradle.kts` 的 `dependencyResolutionManagement.repositories` 中加入该目录，并保留 Google Maven、Maven Central 和 JitPack，以解析 SDK 的传递依赖。

```kotlin
dependencyResolutionManagement {
    repositories {
        maven { url = uri("/path/to/Soundly/repo") }
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

在宿主 App 的 `build.gradle.kts` 声明本地制品坐标。

```kotlin
dependencies {
    implementation("com.ideacode:soundly-sdk:2.0.0")
}
```

### 初始化与能力入口

在宿主 `Application.onCreate()` 中初始化，并处理初始化结果。初始化成功后可通过 `Soundly.sdk()` 取用能力。若调用处可能早于初始化，使用 `Soundly.sdkResult()` 获取可处理的失败结果。界面可以根据 `SoundlyResult.Failure.error.code` 显示对应提示。

```kotlin
import android.app.Application
import android.util.Log
import com.ideacode.soundly_sdk.api.Soundly
import com.ideacode.soundly_sdk.api.result.SoundlyResult

class HostApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        when (val result = Soundly.initialize(this)) {
            is SoundlyResult.Success -> Unit
            is SoundlyResult.Failure ->
                Log.e("HostApplication", "Soundly: ${result.error.code}")
        }
    }
}
```

在宿主的 Manifest 中将 `HostApplication` 配置为 `android:name`，或把初始化放进现有的 `Application`。

| 入口 | 常用调用 |
| --- | --- |
| `sdk.metadata`、`sdk.importer` | `read(uri)` 读取音频信息，`importAudio(request)` 将音频加入项目库。 |
| `sdk.recorder` | `prepareUsingDefaults()`、`start()`、`pause()`、`resume()`、`addMarker()`、`stopAndSave()` 控制录音。 |
| `sdk.projects` | `observeProjects()`、`observeProject(id)`、`searchProjects(query)` 提供可观察的项目数据，`getVariants(id)` 列出音频版本。 |
| `sdk.playback` | `prepare(source)`、`play()`、`seekTo(ms)` 控制试听，`switchSourceKeepingPosition(source)` 切换版本并保留播放位置。 |
| `sdk.trimmer`、`sdk.enhancer` | `previewTrim()` 和 `applyTrim()` 预览、应用裁剪，`enhance()`、`observe()`、`await()` 启动并跟踪增强任务。 |
| `sdk.exporter` | `export()` 保存文件，`prepareShare()` 准备系统分享，`createDocumentIntent()` 打开系统「另存为」。 |
| `sdk.settings`、`sdk.storage` | `settings.observe()`、`settings.update()` 管理默认设置，`storage.snapshot()`、`storage.clearCache()` 管理占用空间。 |
| `sdk.processor` | `process(ProcessingRequest(...), onProgress)` 直接处理一个音频源并返回输出路径，适合采用自身文件管理方式的宿主。 |

### 导入、增强并导出

系统文件选择器返回的 URI 可直接传给 `AudioImportRequest`。录音场景也可使用同一条处理路径，将 `stopAndSave()` 返回的 `projectId` 和 `originalVariantId` 交给增强接口。

```kotlin
import android.net.Uri
import com.ideacode.soundly_sdk.api.Soundly
import com.ideacode.soundly_sdk.api.model.audio.dsp.PresetOption
import com.ideacode.soundly_sdk.api.model.domain.AudioFormat
import com.ideacode.soundly_sdk.api.model.enhancement.EnhancementRequest
import com.ideacode.soundly_sdk.api.model.export.ExportDestination
import com.ideacode.soundly_sdk.api.model.export.ExportRequest
import com.ideacode.soundly_sdk.api.model.export.ExportResult
import com.ideacode.soundly_sdk.api.model.importer.AudioImportRequest
import com.ideacode.soundly_sdk.api.result.SoundlyResult

suspend fun enhanceAndExport(uri: Uri): SoundlyResult<ExportResult> {
    val sdk = when (val result = Soundly.sdkResult()) {
        is SoundlyResult.Success -> result.value
        is SoundlyResult.Failure -> return result
    }
    val project = when (val result = sdk.importer.importAudio(AudioImportRequest(source = uri))) {
        is SoundlyResult.Success -> result.value.project
        is SoundlyResult.Failure -> return result
    }
    val task = when (val result = sdk.enhancer.enhance(
        EnhancementRequest(project.id, project.original.id, PresetOption.SPEECH_FOCUS)
    )) {
        is SoundlyResult.Success -> result.value
        is SoundlyResult.Failure -> return result
    }
    val enhanced = when (val result = sdk.enhancer.await(task.taskId)) {
        is SoundlyResult.Success -> result.value
        is SoundlyResult.Failure -> return result
    }

    return sdk.exporter.export(
        ExportRequest(
            projectId = enhanced.projectId,
            variantId = enhanced.variantId,
            displayName = "${project.title}-enhanced",
            format = AudioFormat.WAV,
            destination = ExportDestination.Downloads
        )
    )
}
```

需要进度界面时，可在等待完成的同时收集 `sdk.enhancer.observe(task.taskId)`。运行状态提供处理阶段和百分比，界面也可通过任务 ID 调用 `cancel()` 或对可重试的任务调用 `retry()`。

### 开始录音并保存为项目

在宿主的录音页面请求 `RECORD_AUDIO`，获得授权后由用户操作触发录音。Android 13 及以上可请求 `POST_NOTIFICATIONS`，以显示录音控制通知。

```kotlin
import com.ideacode.soundly_sdk.api.Soundly
import com.ideacode.soundly_sdk.api.model.recording.RecordingResult
import com.ideacode.soundly_sdk.api.model.recording.RecordingSession
import com.ideacode.soundly_sdk.api.result.SoundlyResult

// 在 SDK 已成功初始化、麦克风已授权后调用。
suspend fun startRecording(title: String): SoundlyResult<RecordingSession> {
    val recorder = Soundly.sdk().recorder
    return when (val prepared = recorder.prepareUsingDefaults(title)) {
        is SoundlyResult.Success -> recorder.start()
        is SoundlyResult.Failure -> prepared
    }
}

// 在用户点击完成时调用。
suspend fun finishRecording(): SoundlyResult<RecordingResult> =
    Soundly.sdk().recorder.stopAndSave()
```

录音期间可以观察 `recorder.state`、`waveform` 和 `markers`，并响应暂停、继续和添加标记的操作。启动时可用 `getRecoverableRecordings()` 查询中断会话，再按用户选择调用 `recover(sessionId)`。

### 试听、编辑和分享

- **试听。** 从项目版本读取 `filePath`，用 `playback.prepare(AudioSourceRef.LocalFile(File(variant.filePath)))` 加载。成功后调用 `play()`，收集 `playback.state` 更新进度。结束试听时由播放控制器的所有者调用 `release()`。
- **裁剪。** 用 `previewTrim(projectId, variantId, TrimRange(startMs, endMs))` 校验毫秒范围，用户确认后调用 `applyTrim()`，用返回的 `variantId` 打开裁剪版。当前支持 PCM WAV 和 M4A。
- **导出与分享。** 导出支持保留原格式，M4A、AAC、MP3 也可导出为 PCM16 WAV。Android 8～9 保存到公共下载或音乐目录时，宿主需申请旧版外部存储写权限。若使用系统「另存为」，将返回的 URI 交给 `ExportDestination.DocumentUri`。分享时，把 `prepareShare()` 返回的 `sendIntent` 交给 `Intent.createChooser()`。

[公开接口 `SoundlySdk`](soundly-sdk/src/main/java/com/ideacode/soundly_sdk/api/SoundlySdk.kt) · [能力接口与数据类型](soundly-sdk/src/main/java/com/ideacode/soundly_sdk/api/)

## soundly-app 接入 SDK 的关键入口

`soundly-app` 可以作为完整宿主的接入参考。App 负责权限请求、文件选择、导航和界面状态，SDK 提供音频操作及项目数据。修改 App 时，可从对应功能的入口沿 ViewModel 或用例找到调用 SDK 的位置。

| 从哪里入手 | 对应的接入点 |
| --- | --- |
| 启动与依赖 | [`SoundlyApplication`](soundly-app/src/main/java/com/ideacode/soundly/app/SoundlyApplication.kt) 在启动时建立 [`AppContainer`](soundly-app/src/main/java/com/ideacode/soundly/app/AppContainer.kt)，通过 [`SoundlySdkProvider`](soundly-app/src/main/java/com/ideacode/soundly/data/sdk/SoundlySdkProvider.kt) 初始化并提供 SDK。[`StartupCoordinator`](soundly-app/src/main/java/com/ideacode/soundly/feature/startup/StartupCoordinator.kt) 根据录音状态和引导进度决定启动后的页面。 |
| 录音与权限 | [`HomeFragment`](soundly-app/src/main/java/com/ideacode/soundly/feature/home/HomeFragment.kt) 提供录音入口，[`MicrophonePermissionController`](soundly-app/src/main/java/com/ideacode/soundly/feature/recording/permission/MicrophonePermissionController.kt) 管理麦克风授权。[`StartRecordingUseCase`](soundly-app/src/main/java/com/ideacode/soundly/feature/recording/StartRecordingUseCase.kt) 通过 [`RecordingGateway`](soundly-app/src/main/java/com/ideacode/soundly/data/sdk/RecordingGateway.kt) 准备并启动录音。 |
| 文件选择与录音库 | [`ImportFragment`](soundly-app/src/main/java/com/ideacode/soundly/feature/importing/ImportFragment.kt) 调用系统文件选择器，把 URI 交给 [`ImportViewModel`](soundly-app/src/main/java/com/ideacode/soundly/feature/importing/ImportViewModel.kt)。录音库、项目与试听相关操作通过 [`ProjectGateway`](soundly-app/src/main/java/com/ideacode/soundly/data/sdk/ProjectGateway.kt) 访问 SDK。 |
| 裁剪、增强与导出 | [`EditingGateway`](soundly-app/src/main/java/com/ideacode/soundly/data/sdk/EditingGateway.kt) 汇集相关调用。看一条具体流程，可从 [`StartEnhancementUseCase`](soundly-app/src/main/java/com/ideacode/soundly/feature/enhancement/StartEnhancementUseCase.kt) 或 [`ExportViewModel`](soundly-app/src/main/java/com/ideacode/soundly/feature/export/ExportViewModel.kt) 入手。 |
| 设置与页面跳转 | [`SettingsStorageGateway`](soundly-app/src/main/java/com/ideacode/soundly/data/sdk/SettingsStorageGateway.kt) 连接录音默认值、输出设置及存储管理。页面和路由参数定义在 [`app_navigation.xml`](soundly-app/src/main/res/navigation/app_navigation.xml)。 |

## 许可证与反馈

项目采用 [Apache License 2.0](LICENSE)。欢迎通过 [GitHub Issues](https://github.com/andyliu900/Soundly/issues) 提交使用反馈或功能建议，也欢迎提交 Pull Request。

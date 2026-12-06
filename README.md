# 声屿 Soundscape

把手机正在播放的音乐变成一幅会呼吸的声景。声屿捕捉符合 Android 播放捕获规则的系统音频，只在设备本地提取低频、主体频段、高频和瞬态强度，再驱动画布上的月光、潮汐和星尘。

## 当前版本

- Android 10（API 29）及以上。
- 使用 Android `MediaProjection` 系统授权和 `AudioPlaybackCapture` 捕捉其他应用播放的音频。
- 用轻量 FFT 提取频段能量；原始 PCM 只在内存中实时处理，不写入文件、不上传。
- 使用按频段设置的 dB 动态范围，避免音量或 FFT 窗长把所有读数推到饱和；低频、主体频段、高频分别映射到潮汐起伏、山脊形变和星尘闪烁。
- 提供四种可切换的声景：声种森林、引力花园、深海群落和夜海。不同频段分别驱动树木生长、星体轨道、水母与声呐、潮汐和星尘，并以柔和过渡切换场景。
- GitHub Actions 在推送到 `main` 或手动触发时构建 debug APK，并作为 Actions artifact 保留 30 天。
- GitHub Actions 使用仓库内固定的 debug 签名密钥，后续构建可以直接覆盖安装。由于旧 APK 使用临时签名，第一次安装本版本前需要卸载旧版一次；卸载会清除应用本地数据。

## 使用限制

Android 需要用户分别允许音频权限和系统屏幕/音频捕获。播放来源必须属于媒体或游戏音频，并且来源应用允许被捕获；受保护内容、通话、铃声和系统提示音不保证可用。即使系统权限已经授予，某个播放器仍可能不给出可捕获的数据。

此项目不使用麦克风录制环境声。Android 的权限对话框仍会使用“音频/麦克风”一类系统措辞，因为播放捕获 API 复用 `RECORD_AUDIO` 权限；应用内会先向用户解释用途。

## 本地构建

需要 JDK 17、Android SDK Platform 35 和 Gradle 8.9：

```bash
gradle --no-daemon assembleDebug
```

APK 输出位置：`app/build/outputs/apk/debug/app-debug.apk`。

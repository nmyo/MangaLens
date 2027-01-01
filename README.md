# MangaLens · 漫画镜

Android 10+ 离线漫画翻译应用，使用 Kotlin、Jetpack Compose 和 Material 3。

**0.2 开发版**：支持 NanoSakura 0.3B INT8 本地日译中、单张图片预览和模型校验。图片 OCR 和嵌字尚未接入。应用不请求网络和全盘存储权限。

## 获取测试 APK

在 [GitHub Actions](https://github.com/nmyo/MangaLens/actions/workflows/android.yml) 选择成功的运行，下载 `MangaLens-offline-debug`，解压得到 APK 和 `SHA256SUMS`。产物保留 7 天。仅用于内部开发测试；不同运行生成的调试签名可能不同，不能保证覆盖安装。

手机不需要另行下载模型。开启飞行模式，冷启动应用，点击「填入示例」→「离线翻译」。输入上限为 512 个 UTF-16 单元、255 个词元，输出上限为 128 个词元。可中止生成。

[GitHub Actions 测试](https://github.com/nmyo/MangaLens/actions/runs/53138825593)在 Linux JVM 对照了 5 组分词样例，并用真实 ONNX 模型连续翻译两次：「今日はいい天気ですね。」→「今天天气真好呢。」。此测试不覆盖 Android 真机运行。

## 构建流程

推送 Android 工程或构建脚本到 `main` 会触发构建，也可手动运行工作流。Gradle 在 `preBuild` 调用 [tools/models.py](tools/models.py)，从 Hugging Face 的固定提交获取以下文件：

| 模型 | 内容 | 文件合计 | 上游标注 |
| --- | --- | ---: | --- |
| [NanoSakura 0.3B INT8](https://huggingface.co/telecomadm1145/NanoSakura-0.3B-Onnx/tree/a46f2ed2dd1b8a601f0d8f5cb381804e745fae72) | 编码器、交叉注意力、单步解码器、配置和分词器 | 296.21 MB | MIT |
| [PP-OCRv6-Manga FP32](https://huggingface.co/neavo/PP-OCRv6-Manga/tree/851eb0e498007ca66420b410e102f5107416b8f6) | 检测、识别和字典 | 23.23 MB | Apache-2.0 |

模型总计 319,442,200 字节，不含应用和许可文件。权重不提交到 Git。缓存命中仍检查文件大小和 SHA-256。构建后重新打开 APK，逐项验证 `assets/models/` 文件，确保 ONNX 未压缩；失败则不上传。正式分发前需核查权重、分词器和上游许可及声明。

本地复现：JDK 17、Gradle 8.13、Android SDK 36、Python 3.11+ 和 curl。首次构建需要网络。

```sh
gradle :app:assembleDebug
python3 tools/models.py app/build/outputs/apk/debug/app-debug.apk
```

## 后续验收

1. 在 Android 真机验证 ONNX Runtime CPU 后端，按[作者参考实现](https://github.com/telecomadm1145/NanoSakura)核对译文。飞行模式冷启动，记录耗时、峰值内存及连续翻译稳定性。
2. 验证漫画检测、竖排识别、坐标还原和人工校对，再用 OpenCV 与 Android Canvas 实现背景修复、中文嵌字和导出。
3. 独立转换并评测 NanoSakura 2.2，不能沿用 0.3B 的解码器层数和缓存配置。
4. 扩展 TXT、EPUB 小说及 SRT、ASS 字幕文件翻译，保留段落、时间轴和样式。后续独立验证中译日模型。

# MangaLens · 漫画镜

面向 Android 的离线日中翻译应用，重点是漫画对白识别、翻译和中文嵌字。计划同时支持纯文本、轻小说和字幕文件。

**当前状态：项目初始化。** 尚无可安装 APK，以下是开发计划，不是已支持的功能。

## 离线约定

- 标准版计划内置 PP-OCRv6-Manga FP32（约 23.23 MB），首次启用翻译时下载并校验 NanoSakura 0.3B INT8（约 296.21 MB）。此后 OCR 和翻译均在本地运行。
- 原图、文本和翻译历史保留在设备上，不依赖云端翻译 API，不要求注册。
- 字幕仅处理文件，不做视频播放、实时识别或字幕烧录。

## 开发顺序

1. **离线文本翻译**：使用 Kotlin、Jetpack Compose 和 Material 3 建立 Android 工程，分离模型管理与推理接口。先验证日语 → 简体中文，保存本地翻译历史。
2. **漫画 OCR**：导入图片，用 [PP-OCRv6-Manga](https://huggingface.co/neavo/PP-OCRv6-Manga) 和 ONNX Runtime Android 验证检测、识别、坐标还原和竖排效果，允许校对原文。
3. **漫画嵌字**：翻译对白，使用 OpenCV 处理背景、Android Canvas 排版，按原图分辨率导出。
4. **轻小说**：按章节和段落处理 TXT、EPUB，结合人物词典及术语表导出译文。
5. **字幕**：处理 SRT、ASS，保留时间轴和样式，导出单语或双语字幕。
6. **扩展**：独立验证中译日模型、替代 OCR 和硬件加速。分发前逐项核查权重、分词器与上游许可。

## 首个验收目标

先在 ARM64 真机使用 ONNX Runtime Android 的 CPU 后端验证 [NanoSakura 0.3B INT8](https://huggingface.co/telecomadm1145/NanoSakura-0.3B-Onnx/tree/main/i8)，以[作者的参考实现](https://github.com/telecomadm1145/NanoSakura)核对输出。

- [ ] 建立参考推理结果，核对分词、EOS、解码状态和交叉注意力。
- [ ] 在 Android 真机上完成模型下载、校验、加载及释放。
- [ ] 开启飞行模式并冷启动，翻译日文样例，对照参考结果检查漏译、语气和术语。
- [ ] 记录设备、模型版本、加载耗时、翻译耗时、峰值内存与连续运行稳定性。

漫画翻译流程跑通后，再独立转换并评测 [NanoSakura 2.2](https://huggingface.co/telecomadm1145/NanoSakura-2.2-0.2B)。它与 0.3B 的解码器层数不同，不能直接沿用缓存配置。两款模型均未通过本项目真机验收。

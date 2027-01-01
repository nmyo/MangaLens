package io.github.nmyo.mangalens

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.FileInputStream
import java.nio.channels.FileChannel

private val worker = Dispatchers.IO.limitedParallelism(1)

private fun translate(context: Context, source: String, job: Job): String {
    val assets = context.assets
    val bpe = SakuraBpe(assets.open("models/sakura/tokens.bin"))
    val engine = SakuraEngine(bpe) { name ->
        assets.openFd("models/sakura/i8/$name.onnx").use { fd ->
            FileInputStream(fd.fileDescriptor).channel.use { channel ->
                channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length)
            }
        }
    }
    return engine.translate(source) { job.ensureActive() }
}

@Composable
internal fun TranslationPanel(context: Context) {
    var source by rememberSaveable { mutableStateOf("") }
    var result by rememberSaveable { mutableStateOf("") }
    var task by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("日语 → 简体中文", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(value = source, onValueChange = {
                if (it.length <= 512) { source = it; result = "" }
            }, modifier = Modifier.fillMaxWidth(), enabled = task == null, minLines = 2,
                label = { Text("输入日文 · ${source.length}/512") })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = source.isNotBlank() && task == null, onClick = {
                    val input = source.trim()
                    task = scope.launch {
                        val start = SystemClock.elapsedRealtime()
                        result = ""
                        try {
                            val output = withContext(worker) {
                                translate(context, input, currentCoroutineContext().job)
                            }
                            result = "$output\n\n耗时 ${SystemClock.elapsedRealtime() - start} ms"
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            result = "翻译失败：${e.message ?: e.javaClass.simpleName}"
                        } catch (_: LinkageError) {
                            result = "当前设备无法加载本地推理库"
                        } finally {
                            task = null
                        }
                    }
                }) { Text("离线翻译") }
                if (task != null) {
                    TextButton(onClick = { task?.cancel() }) { Text("停止") }
                } else {
                    TextButton(onClick = { source = "今日はいい天気ですね。"; result = "" }) { Text("填入示例") }
                }
            }
            if (task != null) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (result.isNotEmpty()) SelectionContainer { Text(result) }
        }
    }
}

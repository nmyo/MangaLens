package io.github.nmyo.mangalens

import android.content.Context
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject
import java.security.MessageDigest

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Home(applicationContext)
            }
        }
    }
}

private fun verifyModels(context: Context): String {
    val assets = context.assets
    val index = assets.open("models/index.json").bufferedReader().use { JSONObject(it.readText()) }
    val buffer = ByteArray(128 * 1024)
    check(index.length() == 9) { "模型清单不完整" }
    for (name in index.keys()) {
        val digest = MessageDigest.getInstance("SHA-256")
        assets.open("models/$name").use { stream ->
            while (true) {
                val count = stream.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        check(hash == index.getString(name)) { "文件校验失败：$name" }
    }
    return "8 个模型资源及 1 份许可文件校验通过"
}

@Composable
private fun Home(context: Context) {
    var page by remember { mutableStateOf<Uri?>(null) }
    var status by remember { mutableStateOf("尚未校验") }
    var checking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) page = uri
    }
    Scaffold { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("漫画镜", style = MaterialTheme.typography.headlineLarge)
            Text("MangaLens  /  0.2 开发版", color = MaterialTheme.colorScheme.primary)
            TranslationPanel(context)
            Button(onClick = { picker.launch(arrayOf("image/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (page == null) "打开本地漫画图片" else "选择另一页")
            }
            page?.let { uri -> key(uri) { PagePreview(context, uri) } }
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("离线模型", style = MaterialTheme.typography.titleLarge)
                    Text("日译中  ·  NanoSakura 0.3B INT8\n漫画识别  ·  PP-OCRv6-Manga FP32")
                    Text("图片目前仅支持预览，尚未接入 OCR。")
                    Text(status, color = MaterialTheme.colorScheme.primary)
                    OutlinedButton(enabled = !checking, onClick = {
                        checking = true
                        status = "正在校验约 319 MB 的本地文件…"
                        scope.launch {
                            try {
                                status = withContext(Dispatchers.IO) { verifyModels(context) }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                status = e.message ?: "无法读取内置模型"
                            } finally {
                                checking = false
                            }
                        }
                    }) { Text("校验内置文件") }
                }
            }
        }
    }
}

@Composable
private fun PagePreview(context: Context, uri: Uri) {
    var error by remember { mutableStateOf(false) }
    val bitmap by produceState<android.graphics.Bitmap?>(null, uri) {
        try {
            value = withContext(Dispatchers.IO) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                    val edge = maxOf(info.size.width, info.size.height)
                    decoder.setTargetSampleSize((edge - 1) / 2048 + 1)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = true
        }
    }
    bitmap?.let {
        Image(it.asImageBitmap(), "漫画页预览", Modifier.fillMaxWidth().heightIn(max = 560.dp))
    } ?: Text(if (error) "无法打开图片，请重新选择" else "正在读取图片…")
}

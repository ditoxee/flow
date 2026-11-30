package dev.yclient.app.ui.library

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import dev.yclient.app.R
import dev.yclient.app.app.LocalAppGraph
import java.io.IOException
import kotlinx.coroutines.launch

/** Открывает выбор аудиофайлов и показывает число импортированных документов. */
@Composable
fun rememberAudioImport(): () -> Unit {
    val graph = LocalAppGraph.current
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val chosen = uris.distinct()
        graph.appScope.launch(kotlinx.coroutines.Dispatchers.Main) {
            val imported = try {
                graph.importedAudio.importDocuments(chosen)
            } catch (failure: IOException) {
                android.util.Log.w("AudioImport", "Хранилище недоступно: ${failure.javaClass.simpleName}")
                0
            }
            val message = context.getString(R.string.library_import_result, imported, chosen.size - imported)
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
    return { launcher.launch(arrayOf("audio/*")) }
}

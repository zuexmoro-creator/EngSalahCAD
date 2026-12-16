package com.engsalah.cad

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.engsalah.cad.model.Drawing
import com.engsalah.cad.parser.DwgParser
import com.engsalah.cad.ui.ViewerScreen

class MainActivity : ComponentActivity() {

    private lateinit var parser: DwgParser

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        parser = DwgParser(applicationContext)

        setContent {
            var drawing by remember { mutableStateOf<Drawing?>(null) }
            var fileName by remember { mutableStateOf<String?>(null) }
            var errorMessage by remember { mutableStateOf<String?>(null) }

            val openFileLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) {
                    try {
                        val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        if (bytes != null) {
                            val name = queryDisplayName(uri) ?: "drawing"
                            val result = parser.parse(bytes, name)
                            drawing = result
                            fileName = name
                            errorMessage = null
                        }
                    } catch (t: Throwable) {
                        errorMessage = t.message ?: "تعذر فتح الملف"
                    }
                }
            }

            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ViewerScreen(
                        drawing = drawing,
                        fileName = fileName,
                        errorMessage = errorMessage,
                        onOpenFile = {
                            openFileLauncher.launch(arrayOf("*/*"))
                        }
                    )
                }
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (cursor.moveToFirst() && nameIndex >= 0) cursor.getString(nameIndex) else null
            }
        } catch (t: Throwable) {
            null
        }
    }
}

package com.hazlosano

import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.hazlosano.data.db.DatabaseProvider
import com.hazlosano.data.db.createSqlDriver
import org.jetbrains.skia.Image

/** El icono de la ventana y de la barra de tareas; los instaladores usan los de `icons/`. */
private val appIcon: BitmapPainter? =
    Thread.currentThread().contextClassLoader.getResourceAsStream("hazlo-sano.png")
        ?.use { BitmapPainter(Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap()) }

fun main() = application {
    if (!DatabaseProvider.isInitialized) {
        DatabaseProvider.initialize(createSqlDriver())
    }
    Window(
        onCloseRequest = ::exitApplication,
        title = "Hazlo Sano",
        icon = appIcon,
    ) {
        App()
    }
}

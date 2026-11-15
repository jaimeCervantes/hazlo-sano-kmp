package com.hazlosano

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.lifecycleScope
import com.hazlosano.core.startup.FirstFrameSignal
import com.hazlosano.core.startup.ReportFirstFrame
import com.hazlosano.data.db.DatabaseProvider
import com.hazlosano.data.db.createSqlDriver
import com.hazlosano.data.movement.MovementServiceLocator
import com.hazlosano.data.sleep.SleepMonitor
import com.hazlosano.data.sleep.SleepServiceLocator
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        SleepServiceLocator.initialize(this)
        MovementServiceLocator.initialize(this)
        DatabaseProvider.initialize(createSqlDriver(this))

        val firstFrame = FirstFrameSignal()
        setContent {
            App()
            ReportFirstFrame(firstFrame)
        }

        // Nada de esto hace falta para ver Inicio: se deja para cuando ya está pintado. El permiso no
        // se pide aquí: lo pide el pilar de Sueño, que es donde se entiende para qué es.
        lifecycleScope.launch {
            firstFrame.awaitDrawn()
            SleepMonitor.startIfPermitted(this@MainActivity)
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}

package com.wordpick.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.core.view.WindowCompat
import com.wordpick.app.ui.AppRoot
import com.wordpick.app.vm.FeedViewModel

class MainActivity : ComponentActivity() {
    private lateinit var feedViewModel: FeedViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        feedViewModel = FeedViewModel(applicationContext)
        setContent {
            val scope = rememberCoroutineScope()
            LaunchedEffect(Unit) { feedViewModel.attach(scope) }
            AppRoot(feedViewModel)
        }
    }
}

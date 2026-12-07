package com.articlespost.ragnative

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.articlespost.ragnative.core.ui.theme.RagTheme
import com.articlespost.ragnative.features.assistant.presentation.screens.AssistantRoute
import com.articlespost.ragnative.features.assistant.presentation.viewmodel.AssistantViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: AssistantViewModel by viewModels {
        viewModelFactory {
            initializer {
                val container = (application as RagApplication).container
                AssistantViewModel(container.indexingService, container.assistantService)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            RagTheme {
                AssistantRoute(viewModel)
            }
        }
    }
}

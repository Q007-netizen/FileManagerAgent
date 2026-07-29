package com.example.filemanageragent.ui.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.filemanageragent.data.security.SecureApiKeyStore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiKeyScreen(
    keyStore: SecureApiKeyStore,
    onBack: () -> Unit,
    viewModel: ApiKeyViewModel = viewModel(factory = ApiKeyViewModel.factory(keyStore)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = { Text("DeepSeek API Key") },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回") } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                if (state.hasSavedKey) "本机已保存一个加密 API Key。输入新 Key 可替换。" else "访客使用 Agent 前，需要提供自己的 DeepSeek API Key。",
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = state.input,
                onValueChange = viewModel::updateInput,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("API Key") },
                placeholder = { Text("sk-…") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
            )
            Text("Key 使用 Android Keystore 加密，界面不会回显已保存内容。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 12.dp)) }
            Button(onClick = viewModel::save, enabled = state.input.isNotBlank(), modifier = Modifier.fillMaxWidth().padding(top = 20.dp)) { Text("保存") }
            if (state.hasSavedKey) {
                OutlinedButton(onClick = viewModel::clear, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) { Text("删除已保存 Key") }
            }
        }
    }
}

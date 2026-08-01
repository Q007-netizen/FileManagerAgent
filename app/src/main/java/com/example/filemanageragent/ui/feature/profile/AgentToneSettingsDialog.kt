package com.example.filemanageragent.ui.feature.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanageragent.domain.model.AgentTone
import com.example.filemanageragent.ui.theme.FileManagerColors

@Composable
internal fun AgentToneSettingsDialog(
    selected: AgentTone,
    customInstruction: String,
    onSave: (AgentTone, String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draftTone by remember(selected) { mutableStateOf(selected) }
    var draftInstruction by remember(customInstruction) {
        mutableStateOf(customInstruction.take(AgentTone.MAX_CUSTOM_INSTRUCTION_LENGTH))
    }
    val customInstructionMissing =
        draftTone == AgentTone.CUSTOM && draftInstruction.isBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agent 回复语气") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = "新语气会从下一条消息开始生效，不会改变文件操作和安全确认规则。",
                    color = FileManagerColors.TextMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                AgentTone.entries.forEach { tone ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClickLabel = tone.label) { draftTone = tone }
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = draftTone == tone,
                            onClick = { draftTone = tone },
                        )
                        Column(modifier = Modifier.padding(start = 7.dp)) {
                            Text(
                                text = tone.label,
                                color = FileManagerColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = tone.description,
                                modifier = Modifier.padding(top = 2.dp),
                                color = FileManagerColors.TextMuted,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                            )
                        }
                    }
                }
                if (draftTone == AgentTone.CUSTOM) {
                    OutlinedTextField(
                        value = draftInstruction,
                        onValueChange = {
                            draftInstruction =
                                it.take(AgentTone.MAX_CUSTOM_INSTRUCTION_LENGTH)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        label = { Text("自定义表达方式") },
                        placeholder = {
                            Text("例如：像耐心的老师，先讲结论，再用简单例子解释")
                        },
                        supportingText = {
                            Text(
                                text = if (customInstructionMissing) {
                                    "请填写希望 Agent 使用的表达方式"
                                } else {
                                    "${draftInstruction.length}/${AgentTone.MAX_CUSTOM_INSTRUCTION_LENGTH}"
                                },
                            )
                        },
                        isError = customInstructionMissing,
                        minLines = 3,
                        maxLines = 5,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(draftTone, draftInstruction.trim()) },
                enabled = !customInstructionMissing,
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

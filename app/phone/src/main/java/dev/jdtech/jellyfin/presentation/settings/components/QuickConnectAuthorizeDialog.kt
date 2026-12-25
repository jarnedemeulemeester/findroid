package dev.jdtech.jellyfin.presentation.settings.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.presentation.theme.spacings
import kotlinx.coroutines.delay

@Composable
fun QuickConnectAuthorizeDialog(
    isLoading: Boolean,
    resultMessage: String?,
    isError: Boolean,
    onAuthorize: (String) -> Unit,
    onDismissRequest: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    val isSuccess = resultMessage != null && !isError && !isLoading

    LaunchedEffect(isSuccess) {
        if (isSuccess) {
            delay(1500L)
            onDismissRequest()
        }
    }

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = { Text(stringResource(CoreR.string.quick_connect_authorize_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(CoreR.string.quick_connect_authorize_description),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(modifier = Modifier.height(MaterialTheme.spacings.medium))
                OutlinedTextField(
                    value = code,
                    onValueChange = { input -> code = input.filter { it.isDigit() }.take(6) },
                    label = { Text(stringResource(CoreR.string.quick_connect_code)) },
                    singleLine = true,
                    enabled = !isLoading && !isSuccess,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (isLoading) {
                    Spacer(modifier = Modifier.height(MaterialTheme.spacings.medium))
                    CircularProgressIndicator()
                }
                resultMessage?.let { message ->
                    Spacer(modifier = Modifier.height(MaterialTheme.spacings.small))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color =
                            if (isError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAuthorize(code) },
                enabled = code.length == 6 && !isLoading && !isSuccess,
            ) {
                Text(stringResource(CoreR.string.authorize))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(CoreR.string.cancel))
            }
        },
    )
}

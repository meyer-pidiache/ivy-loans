package com.ivy.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ivy.base.numberformat.NumberFormatMode
import com.ivy.design.l0_system.UI
import com.ivy.design.l0_system.style
import com.ivy.ui.R
import com.ivy.wallet.ui.theme.Gray
import com.ivy.wallet.ui.theme.modal.IvyModal
import com.ivy.wallet.ui.theme.modal.ModalSave
import com.ivy.wallet.ui.theme.modal.ModalTitle

@Composable
fun BoxWithConstraintsScope.NumberFormatModal(
    visible: Boolean,
    selected: NumberFormatMode,
    dismiss: () -> Unit,
    onSelect: (NumberFormatMode) -> Unit,
) {
    IvyModal(
        id = null,
        visible = visible,
        dismiss = dismiss,
        PrimaryAction = {
            ModalSave {
                dismiss()
            }
        },
        scrollState = null,
    ) {
        Spacer(Modifier.height(24.dp))

        ModalTitle(text = stringResource(R.string.number_format))

        Spacer(Modifier.height(16.dp))

        NumberFormatMode.values().forEach { mode ->
            NumberFormatOption(
                mode = mode,
                selected = mode == selected,
                onSelect = { onSelect(mode) }
            )
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun NumberFormatOption(
    mode: NumberFormatMode,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(
            selected = selected,
            onClick = onSelect
        )

        Spacer(Modifier.width(8.dp))

        Column {
            Text(
                text = mode.label(),
                style = UI.typo.b2.style(
                    color = UI.colors.pureInverse,
                    fontWeight = FontWeight.Bold
                )
            )
            Text(
                text = mode.description(),
                style = UI.typo.nB2.style(
                    color = Gray,
                    fontWeight = FontWeight.Normal
                ).copy(fontSize = 14.sp)
            )
        }
    }
}

@Composable
private fun NumberFormatMode.label(): String = when (this) {
    NumberFormatMode.SYSTEM -> stringResource(R.string.number_format_system)
    NumberFormatMode.COMMA_DECIMAL -> example()
    NumberFormatMode.DOT_DECIMAL -> example()
}

@Composable
private fun NumberFormatMode.description(): String = when (this) {
    NumberFormatMode.SYSTEM -> stringResource(R.string.number_format_system_description)
    NumberFormatMode.COMMA_DECIMAL -> stringResource(R.string.number_format_comma_description)
    NumberFormatMode.DOT_DECIMAL -> stringResource(R.string.number_format_dot_description)
}

package com.corejbh.hashes.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.corejbh.hashes.R
import com.corejbh.hashes.session.BlockHitRecord
import com.corejbh.hashes.ui.BlockHitTerminal
import com.corejbh.hashes.ui.theme.Crt

/**
 * The `BLOCK HIT` panel: a block the pool accepted, drawn as one more terminal
 * window over the running one.
 *
 * It is the terminal's own vocabulary and nothing else - the app's field, a
 * one-pixel phosphor frame, the monospace face, the blinking cursor - because a
 * found block is a fact to read, not a fireworks display. The panel holds the
 * screen until `[ ACKNOWLEDGE ]` is pressed; acknowledging closes the panel and
 * touches nothing else, so the miner keeps hashing and the block count stays.
 */
@Composable
fun BlockHitOverlay(
    record: BlockHitRecord,
    onAcknowledge: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxSize()
            /* The field dimmed, and every tap stopped here: a panel over a running
             * terminal must not let a finger reach the buttons underneath. */
            .background(Crt.Background.copy(alpha = 0.94f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .padding(horizontal = 18.dp, vertical = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .border(width = 1.dp, color = Crt.Phosphor)
                .background(Crt.Background)
                .padding(horizontal = 14.dp, vertical = 16.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start,
            ) {
                Text(
                    text = BlockHitTerminal.HEADER,
                    style = TerminalTextStyle.copy(
                        color = Crt.Phosphor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                    ),
                )
                BlinkingCursor()
            }
            TerminalDivider(Modifier.padding(vertical = 10.dp))
            for (field in BlockHitTerminal.fields(record)) {
                TerminalRow(
                    label = field.label,
                    value = field.value,
                    labelWidth = BlockHitTerminal.LABEL_WIDTH,
                    valueColor = if (field.continuation) Crt.Phosphor else Crt.PhosphorBright,
                )
            }
            TerminalDivider(Modifier.padding(vertical = 12.dp))
            TerminalButton(
                text = stringResource(R.string.button_acknowledge),
                onClick = onAcknowledge,
                inverted = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

package com.nathancameron.habit.ui.game

import com.nathancameron.habit.ui.theme.Accent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.nathancameron.habit.ui.theme.AppTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nathancameron.habit.domain.game.Freezes
import com.nathancameron.habit.domain.game.Reward
import androidx.compose.material3.CardDefaults
import com.nathancameron.habit.ui.theme.Coral
import com.nathancameron.habit.ui.theme.Sun

@Composable
fun ShopScreen(gameVm: GameViewModel) {
    val state by gameVm.state.collectAsStateWithLifecycle()
    val g = state
    if (g == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    var editing by remember { mutableStateOf<Reward?>(null) }
    var adding by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf<Reward?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text("Reward shop", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)
                Text("Spend coins on real-life treats you set yourself. You earned them.", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Text("🪙 ${g.wallet.coins}", fontSize = 34.sp, fontWeight = FontWeight.Black, color = Accent.sun)
            }
        }
        item { FreezeCard(g.freezeTokens, g.wallet.coins, gameVm::buyFreeze) }
        items(g.rewards, key = { it.id }) { reward ->
            RewardCard(reward, g.wallet.coins, onRedeem = { confirm = reward }, onEdit = { editing = reward })
        }
        item { TextButton(onClick = { adding = true }) { Text("+ Add reward") } }
        item {
            Text(
                "How you earn: habits 4–20 🪙 by tier · main session ≈25 · keeper ≈7 · walk 2 · word 10 · chest 30 · achievements 25",
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }

    confirm?.let { r ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("${r.emoji} ${r.name}") },
            text = { Text("Spend ${r.cost} 🪙 on this?") },
            confirmButton = { Button(onClick = { gameVm.redeem(r); confirm = null }) { Text("Redeem") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Not yet") } },
        )
    }
    editing?.let { r ->
        RewardDialog(r, onSave = { n, e, c -> gameVm.saveReward(r.id, n, e, c); editing = null },
            onDelete = { gameVm.deleteReward(r.id); editing = null }, onDismiss = { editing = null })
    }
    if (adding) {
        RewardDialog(null, onSave = { n, e, c -> gameVm.saveReward(null, n, e, c); adding = false },
            onDelete = null, onDismiss = { adding = false })
    }
}

@Composable
private fun RewardCard(reward: Reward, coins: Int, onRedeem: () -> Unit, onEdit: () -> Unit) {
    val affordable = coins >= reward.cost
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(reward.emoji, fontSize = 28.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(reward.name, fontWeight = FontWeight.Bold)
                    Text("${reward.cost} 🪙", color = Accent.sun, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onEdit) { Text("Edit") }
            }
            if (affordable) {
                Button(
                    onClick = onRedeem,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Coral),
                ) { Text("Redeem", fontWeight = FontWeight.Bold) }
            } else {
                LinearProgressIndicator(
                    progress = { (coins.coerceAtLeast(0).toFloat() / reward.cost).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = Accent.sun,
                )
                Text("${reward.cost - coins.coerceAtLeast(0)} 🪙 to go", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun RewardDialog(
    reward: Reward?,
    onSave: (String, String, Int) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(reward?.name ?: "") }
    var emoji by remember { mutableStateOf(reward?.emoji ?: "") }
    var cost by remember { mutableStateOf(reward?.cost?.toString() ?: "") }
    val costValue = cost.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (reward == null) "New reward" else "Edit reward") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AppTextField(value = name, onValueChange = { name = it }, label = { Text("Reward") }, singleLine = true)
                AppTextField(value = emoji, onValueChange = { emoji = it.take(4) }, label = { Text("Emoji") }, singleLine = true)
                AppTextField(
                    value = cost,
                    onValueChange = { cost = it.filter(Char::isDigit).take(6) },
                    label = { Text("Cost in coins") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Text("Tip: a main session pays about 25 coins, so 400 ≈ two weeks of steady work.", style = MaterialTheme.typography.labelSmall)
                if (onDelete != null) TextButton(onClick = onDelete) { Text("Delete reward", color = Accent.coral) }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name, emoji, costValue ?: 1) }, enabled = name.isNotBlank() && (costValue ?: 0) > 0) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun FreezeCard(held: Int, coins: Int, onBuy: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = androidx.compose.ui.graphics.Color(0xFFDDF1FF)),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🧊", fontSize = 28.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Streak freeze", fontWeight = FontWeight.Bold, color = androidx.compose.ui.graphics.Color(0xFF0B3B5C))
                    Text(
                        "Used automatically on a day you miss. Holding $held/${Freezes.MAX_HELD}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = androidx.compose.ui.graphics.Color(0xFF0B3B5C),
                    )
                }
            }
            Button(
                onClick = onBuy,
                enabled = held < Freezes.MAX_HELD && coins >= Freezes.PRICE,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (held >= Freezes.MAX_HELD) "Fully stocked" else "Buy for ${Freezes.PRICE} 🪙", fontWeight = FontWeight.Bold)
            }
        }
    }
}

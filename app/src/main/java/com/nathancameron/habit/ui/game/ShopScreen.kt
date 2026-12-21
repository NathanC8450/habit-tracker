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
import com.nathancameron.habit.ui.theme.Block
import com.nathancameron.habit.domain.game.Economy
import com.nathancameron.habit.domain.game.Tier
import com.nathancameron.habit.ui.theme.Blocks
import com.nathancameron.habit.ui.theme.mutedText
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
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
            Text("Reward shop", style = MaterialTheme.typography.headlineMedium)
            Text("Spend coins on real-life treats you set yourself.", style = MaterialTheme.typography.bodyMedium, color = mutedText)
        }
        item {
            Block(Blocks.sun) {
                Text("Your coins", style = MaterialTheme.typography.labelLarge, color = mutedText)
                Text("${g.wallet.coins}", style = MaterialTheme.typography.displayLarge)
                Text(
                    earnLine(),
                    style = MaterialTheme.typography.bodySmall, color = mutedText,
                )
            }
        }
        item { FreezeCard(g.freezeTokens, g.wallet.coins, gameVm::buyFreeze) }
        items(g.rewards, key = { it.id }) { reward ->
            RewardCard(reward, g.wallet.coins, onRedeem = { confirm = reward }, onEdit = { editing = reward })
        }
        item { TextButton(onClick = { adding = true }) { Text("+ Add reward", style = MaterialTheme.typography.labelLarge) } }
    }

    confirm?.let { r ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("${r.emoji} ${r.name}") },
            text = { Text("Spend ${r.cost} coins on this? Enjoy it, you earned it.") },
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
    Block(Blocks.neutral) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(reward.emoji, fontSize = 28.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(reward.name, style = MaterialTheme.typography.titleSmall)
                Text("${reward.cost} coins", style = MaterialTheme.typography.labelLarge, color = Accent.sun)
            }
            TextButton(onClick = onEdit) { Text("Edit") }
        }
        if (affordable) {
            Button(
                onClick = onRedeem,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Blocks.sun.container, contentColor = Blocks.sun.content),
            ) { Text("Redeem", style = MaterialTheme.typography.titleSmall) }
        } else {
            LinearProgressIndicator(
                progress = { (coins.coerceAtLeast(0).toFloat() / reward.cost).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = Blocks.sun.container,
                trackColor = MaterialTheme.colorScheme.surface,
                drawStopIndicator = {},
            )
            Text("${reward.cost - coins.coerceAtLeast(0)} coins to go", style = MaterialTheme.typography.labelSmall, color = mutedText)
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
                AppTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Reward") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                )
                AppTextField(value = emoji, onValueChange = { emoji = it.take(4) }, label = { Text("Emoji") }, singleLine = true)
                AppTextField(
                    value = cost,
                    onValueChange = { cost = it.filter(Char::isDigit).take(6) },
                    label = { Text("Cost in coins") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    onImeAction = { if (name.isNotBlank() && (costValue ?: 0) > 0) onSave(name, emoji, costValue ?: 1) },
                )
                Text("For scale: a typical day of habits, quests and a workout pays about 60 to 100 coins, so 400 is about a week of steady effort.", style = MaterialTheme.typography.labelSmall)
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
    // Freezes protect the streak, so they live in the streak's colour.
    Block(Blocks.coral) {
        Text("Streak freeze", style = MaterialTheme.typography.titleMedium)
        Text(
            "Covers a day you miss, automatically. You hold $held of ${Freezes.MAX_HELD}.",
            style = MaterialTheme.typography.bodyMedium, color = mutedText,
        )
        val ink = LocalContentColor.current
        when {
            held >= Freezes.MAX_HELD -> Text("Fully stocked", style = MaterialTheme.typography.labelLarge)
            coins < Freezes.PRICE -> Text(
                "Costs ${Freezes.PRICE} coins. ${Freezes.PRICE - coins} more to go.",
                style = MaterialTheme.typography.labelLarge,
            )
            else -> Button(
                onClick = onBuy,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = Blocks.coral.container),
            ) { Text("Buy freeze for ${Freezes.PRICE} coins", style = MaterialTheme.typography.titleSmall) }
        }
    }
}

/** How coins are earned, worked out from the real rules so the copy can't drift from them. */
private fun earnLine(): String {
    val main = com.nathancameron.habit.domain.game.Economy.workoutCoins(com.nathancameron.habit.domain.game.ActivityType.MAIN_SESSION.baseXp)
    val keeper = com.nathancameron.habit.domain.game.Economy.workoutCoins(com.nathancameron.habit.domain.game.ActivityType.KEEPER.baseXp)
    val word = com.nathancameron.habit.domain.game.WordGame.SOLVE_COINS
    return "Habits pay ${Tier.LIGHT.coins} to ${Tier.HEAVY.coins} by difficulty. A main session pays $main or more with a streak, " +
        "a keeper $keeper or more, a dog walk ${Economy.WALK_COINS}, the daily check-in ${Economy.CHECKIN_COINS}, " +
        "the daily word up to $word, the daily chest ${Economy.CHEST_COINS} and each achievement ${Economy.ACHIEVEMENT_COINS}."
}

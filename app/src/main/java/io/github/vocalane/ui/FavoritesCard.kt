package io.github.vocalane.ui

import io.github.vocalane.R
import androidx.compose.ui.res.stringResource
import android.app.Activity
import android.content.Intent
import android.content.Context
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import io.github.vocalane.whatsapp.CarChatList
import io.github.vocalane.whatsapp.ConversationStore
import io.github.vocalane.whatsapp.FavoriteContact
import io.github.vocalane.whatsapp.FavoritesStore
import io.github.vocalane.whatsapp.WhatsAppIds

/** A national number completed with the country of the SIM, or of the phone's settings; unchanged when that fails. */
private fun international(context: Context, number: String): String {
    val phone = context.getSystemService(TelephonyManager::class.java)
    val country = sequenceOf(phone?.simCountryIso, phone?.networkCountryIso, Locale.getDefault().country)
        .firstOrNull { !it.isNullOrBlank() } ?: return number
    return PhoneNumberUtils.formatNumberToE164(number, country.uppercase(Locale.ROOT)) ?: number
}

/** Chats always shown on the car display. */
@Composable
fun FavoritesCard() {
    val context = LocalContext.current
    val resources = LocalResources.current
    val favorites by FavoritesStore.favorites.collectAsStateWithLifecycle()
    val recents by ConversationStore.conversations.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    var number by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    fun add(favorite: FavoriteContact) {
        message = if (FavoritesStore.add(favorite)) resources.getString(R.string.fav_added, favorite.name)
        else resources.getString(R.string.fav_full, FavoritesStore.MAX)
    }

    // The system contact picker grants read access to the chosen entry only: no contacts permission needed.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        if (result.resultCode != Activity.RESULT_OK || uri == null) return@rememberLauncherForActivityResult
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    name = cursor.getString(0).orEmpty()
                    number = cursor.getString(1).orEmpty()
                }
            }
        } catch (_: RuntimeException) {
            message = resources.getString(R.string.contact_read_failed)
        }
    }

    var adding by remember { mutableStateOf(false) }

    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.fav_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.fav_subtitle),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                StatusPill("${favorites.size}", favorites.isNotEmpty())
            }

            if (favorites.isEmpty() && !adding) {
                Text(
                    stringResource(R.string.fav_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            favorites.forEach { favorite ->
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ContactAvatar(favorite.name, favorite = true)
                    Column(Modifier.weight(1f)) {
                        Text(favorite.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            favorite.jid?.substringBefore('@')?.let { "+$it" } ?: stringResource(R.string.fav_by_name),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { FavoritesStore.remove(favorite) }) { Text(stringResource(R.string.remove)) }
                }
            }

            if (adding) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.fav_name_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = { Text(stringResource(R.string.fav_number_label)) },
                    supportingText = { Text(stringResource(R.string.fav_number_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        try {
                            picker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
                        } catch (_: RuntimeException) {
                            message = resources.getString(R.string.contacts_unavailable)
                        }
                    }) { Text(stringResource(R.string.contacts)) }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { adding = false; name = ""; number = "" }) { Text(stringResource(R.string.cancel)) }
                    Button(
                        enabled = name.isNotBlank(),
                        onClick = {
                            val jid = number.takeIf { it.isNotBlank() }?.let { WhatsAppIds.jidForPhone(international(context, it)) }
                            if (number.isNotBlank() && jid == null) {
                                message = resources.getString(R.string.invalid_number)
                            } else {
                                add(FavoriteContact(name.trim(), jid))
                                name = ""
                                number = ""
                                adding = false
                            }
                        }
                    ) { Text(stringResource(R.string.save)) }
                }
            } else {
                FilledTonalButton(onClick = { adding = true; message = null }, Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.fav_add))
                }
            }

            val suggestions = recents.filter { recent -> favorites.none { CarChatList.matches(it, recent) } }.take(6)
            if (suggestions.isNotEmpty()) {
                Text(stringResource(R.string.fav_from_recent), style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(suggestions, key = { it.key }) { recent ->
                        SuggestionChip(
                            onClick = { add(FavoriteContact(recent.chatName, recent.jid)) },
                            label = { Text("☆ " + recent.chatName, maxLines = 1) }
                        )
                    }
                }
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
        }
    }
}

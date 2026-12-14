package com.graphium.dialer.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.graphium.dialer.ui.components.DialerAvatar
import com.graphium.dialer.ui.components.DialerSectionHeader
import com.graphium.dialer.ui.components.segmentedCardShape
import com.graphium.dialer.ui.theme.DialerPrefs

data class DialerContactItem(
    val id: String,
    val name: String,
    val number: String,
    val photoUri: String? = null,
    val starred: Boolean = false,
) {
    val firstName: String
        get() {
            val parts = name.trim().split(" ")
            return if (parts.size > 1) parts.dropLast(1).joinToString(" ") else name
        }

    val lastName: String
        get() {
            val parts = name.trim().split(" ")
            return if (parts.size > 1) parts.last() else ""
        }

    fun formattedName(lastFirst: Boolean): String = if (lastFirst && lastName.isNotBlank()) {
        "$lastName, $firstName"
    } else {
        name
    }
}

private sealed class DialerContactRow {
    data class LetterHeader(val letter: String, val count: Int) : DialerContactRow()
    data class ItemRow(val contact: DialerContactItem, val indexInGroup: Int, val groupSize: Int) : DialerContactRow()
}

@Composable
fun DialerContactsTab(
    contacts: List<DialerContactItem>,
    isLoading: Boolean,
    searchQuery: String,
    sortBy: Int,
    nameDisplay: Int,
    onContactClick: (DialerContactItem) -> Unit,
    onCallClick: (DialerContactItem) -> Unit,
) {
    val lastFirst = nameDisplay == DialerPrefs.DISPLAY_LAST_FIRST
    val q = searchQuery.trim()

    val favorites = remember(contacts, q) {
        if (q.isNotEmpty()) emptyList() else contacts.filter { it.starred }.distinctBy { it.id }
    }

    val rows = remember(contacts, q, sortBy) {
        val filtered = if (q.isEmpty()) contacts else {
            contacts.filter {
                it.name.contains(q, ignoreCase = true) || it.number.contains(q, ignoreCase = true)
            }
        }
        val sorted = if (sortBy == DialerPrefs.SORT_LAST_NAME) {
            filtered.sortedBy { it.lastName.lowercase().ifEmpty { it.firstName.lowercase() } }
        } else {
            filtered.sortedBy { it.firstName.lowercase() }
        }
        val grouped = sorted.groupBy { c ->
            val ch = if (sortBy == DialerPrefs.SORT_LAST_NAME) {
                c.lastName.firstOrNull() ?: c.firstName.firstOrNull()
            } else {
                c.firstName.firstOrNull()
            }
            val u = ch?.uppercaseChar()
            if (u != null && u.isLetter()) u.toString() else "#"
        }.toSortedMap(compareBy<String> { it == "#" }.thenBy { it })

        val out = mutableListOf<DialerContactRow>()
        for ((letter, members) in grouped) {
            out += DialerContactRow.LetterHeader(letter, members.size)
            members.forEachIndexed { idx, c ->
                out += DialerContactRow.ItemRow(c, idx, members.size)
            }
        }
        out
    }

    if (isLoading && contacts.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    } else if (rows.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp, vertical = 40.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Contacts,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = if (q.isNotEmpty()) "No matching contacts" else "No contacts found",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 176.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (favorites.isNotEmpty()) {
                item(key = "dialer_favorites") {
                    Column(modifier = Modifier.padding(bottom = 10.dp)) {
                        DialerSectionHeader("Favorites")
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                        ) {
                            items(favorites, key = { "fav_${it.id}_${it.number}" }) { fav ->
                                val label = fav.formattedName(lastFirst)
                                Surface(
                                    onClick = { onCallClick(fav) },
                                    shape = RoundedCornerShape(22.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                                    modifier = Modifier.width(92.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Box {
                                            DialerAvatar(label = label, photoUri = fav.photoUri, size = 48.dp, fontSize = 18.sp)
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Star,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(11.dp),
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(7.dp))
                                        Text(
                                            text = fav.firstName.ifBlank { label },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            itemsIndexed(
                items = rows,
                key = { idx, row ->
                    when (row) {
                        is DialerContactRow.LetterHeader -> "letter_${row.letter}"
                        is DialerContactRow.ItemRow -> "dc_${row.contact.id}_${row.contact.number}_$idx"
                    }
                },
            ) { idx, row ->
                when (row) {
                    is DialerContactRow.LetterHeader -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    top = if (idx == 0) 4.dp else 12.dp,
                                    bottom = 4.dp,
                                    start = 4.dp,
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                                modifier = Modifier.size(28.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = row.letter,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${row.count}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    is DialerContactRow.ItemRow -> {
                        val c = row.contact
                        val label = c.formattedName(lastFirst)
                        Surface(
                            onClick = { onContactClick(c) },
                            shape = segmentedCardShape(row.indexInGroup, row.groupSize),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                DialerAvatar(label = label, photoUri = c.photoUri, size = 44.dp, fontSize = 17.sp)
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (c.number.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = c.number,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                if (c.number.isNotBlank()) {
                                    IconButton(onClick = { onCallClick(c) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Call,
                                            contentDescription = "Call $label",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

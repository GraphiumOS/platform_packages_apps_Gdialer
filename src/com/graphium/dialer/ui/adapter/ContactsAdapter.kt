package com.graphium.dialer.ui.adapter

import android.content.Intent
import android.net.Uri
import android.graphics.Typeface
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.annotation.AttrRes
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.shape.CornerFamily
import com.google.android.material.shape.ShapeAppearanceModel
import com.graphium.dialer.R
import com.graphium.dialer.util.makeCall

data class Contact(
    val id: String,
    val name: String,
    val number: String,
    val photoUri: String? = null,
    val firstName: String? = null,
    val lastName: String? = null,
    val primaryName: String = "",
    val altName: String = "",
    val sortKey: String = ""
)

sealed class ContactListItem {
    data class Header(val title: String) : ContactListItem()
    data class ContactEntry(val contact: Contact, val searchQuery: String = "") : ContactListItem()
    data class HistoryEntry(val entry: CallLogEntry, val searchQuery: String = "") : ContactListItem()
}

class ContactsAdapter(private val items: List<ContactListItem>) :
    RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_CONTACT = 1
        private const val TYPE_HISTORY = 2
    }

    class HeaderViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.header_title)
    }

    class ContactViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cardView: MaterialCardView = view as MaterialCardView
        val name: TextView = view.findViewById(R.id.contact_name)
        val number: TextView = view.findViewById(R.id.contact_number)
        val contactPhoto: ShapeableImageView = view.findViewById(R.id.contact_photo)
        val contactInitial: TextView = view.findViewById(R.id.contact_initial)
        val btnCall: MaterialButton = view.findViewById(R.id.btn_call)
    }

    class HistoryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cardView: MaterialCardView = view as MaterialCardView
        val name: TextView = view.findViewById(R.id.caller_name)
        val time: TextView = view.findViewById(R.id.call_time)
        val typeIcon: android.widget.ImageView = view.findViewById(R.id.call_type_icon)
        val contactInitial: TextView = view.findViewById(R.id.contact_initial)
        val contactPhoto: ShapeableImageView = view.findViewById(R.id.contact_photo)
        val btnCall: MaterialButton = view.findViewById(R.id.btn_call)
    }

    override fun getItemViewType(position: Int): Int {
        return when (items[position]) {
            is ContactListItem.Header -> TYPE_HEADER
            is ContactListItem.ContactEntry -> TYPE_CONTACT
            is ContactListItem.HistoryEntry -> TYPE_HISTORY
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            TYPE_HEADER -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_call_log_header, parent, false)
                HeaderViewHolder(view)
            }
            TYPE_HISTORY -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_call_log, parent, false)
                HistoryViewHolder(view)
            }
            else -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_contact, parent, false)
                ContactViewHolder(view)
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = items[position]
        when (holder) {
            is HeaderViewHolder -> {
                if (item is ContactListItem.Header) {
                    holder.title.text = item.title
                }
            }
            is ContactViewHolder -> {
                if (item is ContactListItem.ContactEntry) {
                    val contact = item.contact
                    setupCornerRadius(holder.cardView, position, holder.itemView.context)
                    
                    holder.name.text = highlightText(contact.name, item.searchQuery, holder.itemView.context)
                    holder.number.text = highlightText(contact.number, item.searchQuery, holder.itemView.context)
                    
                    val initial = if (contact.name.isNotEmpty()) contact.name[0].uppercaseChar().toString() else "?"
                    holder.contactInitial.text = initial
                    
                    if (contact.photoUri != null) {
                        holder.contactPhoto.setImageURI(Uri.parse(contact.photoUri))
                        holder.contactPhoto.visibility = View.VISIBLE
                        holder.contactInitial.visibility = View.GONE
                    } else {
                        holder.contactPhoto.visibility = View.GONE
                        holder.contactInitial.visibility = View.VISIBLE
                        val colorPair = getMaterialColorForName(contact.name)
                        holder.contactInitial.background.setTint(colorPair.first)
                        holder.contactInitial.setTextColor(colorPair.second)
                    }

                    holder.btnCall.setOnClickListener {
                        it.context.makeCall(contact.number)
                    }

                    holder.cardView.setOnClickListener {
                        val intent = com.graphium.dialer.ui.activity.ContactDetailsActivity.getStartIntent(it.context, contact.name, contact.number, showHistory = false)
                        it.context.startActivity(intent)
                    }
                }
            }
            is HistoryViewHolder -> {
                if (item is ContactListItem.HistoryEntry) {
                    val entry = item.entry
                    setupCornerRadius(holder.cardView, position, holder.itemView.context)

                    val displayName = if (!entry.name.isNullOrEmpty()) entry.name else entry.number
                    holder.name.text = highlightText(displayName, item.searchQuery, holder.itemView.context)
                    
                    if (entry.photoUri != null) {
                        holder.contactPhoto.setImageURI(Uri.parse(entry.photoUri))
                        holder.contactPhoto.visibility = View.VISIBLE
                        holder.contactInitial.visibility = View.GONE
                    } else {
                        holder.contactPhoto.visibility = View.GONE
                        holder.contactInitial.visibility = View.VISIBLE
                        if (entry.name != null && entry.name.isNotEmpty()) {
                            val initial = entry.name[0].uppercaseChar().toString()
                            holder.contactInitial.text = initial
                            val colorPair = getMaterialColorForName(entry.name)
                            holder.contactInitial.background.setTint(colorPair.first)
                            holder.contactInitial.setTextColor(colorPair.second)
                        } else {
                            holder.contactInitial.text = "#"
                            val colorPair = getMaterialColorForName(entry.number)
                            holder.contactInitial.background.setTint(colorPair.first)
                            holder.contactInitial.setTextColor(colorPair.second)
                        }
                    }

                    holder.time.text = getRelativeTime(entry.date)
                    val iconRes = when (entry.type) {
                        android.provider.CallLog.Calls.INCOMING_TYPE -> android.R.drawable.sym_call_incoming
                        android.provider.CallLog.Calls.OUTGOING_TYPE -> android.R.drawable.sym_call_outgoing
                        android.provider.CallLog.Calls.MISSED_TYPE -> android.R.drawable.sym_contact_card
                        else -> android.R.drawable.ic_menu_call
                    }
                    holder.typeIcon.setImageResource(iconRes)

                    holder.btnCall.setOnClickListener {
                        it.context.makeCall(entry.number)
                    }
                }
            }
        }
    }

    private fun setupCornerRadius(cardView: MaterialCardView, position: Int, context: android.content.Context) {
        val isFirst = position == 0 || items[position - 1] is ContactListItem.Header
        val isLast = position == items.size - 1 || items[position + 1] is ContactListItem.Header
        
        val radius = 16f * context.resources.displayMetrics.density
        val minimalRadius = 6f * context.resources.displayMetrics.density
        val shapeBuilder = ShapeAppearanceModel.builder()
        
        if (isFirst && isLast) {
            shapeBuilder.setAllCorners(CornerFamily.ROUNDED, radius)
        } else if (isFirst) {
            shapeBuilder.setTopLeftCorner(CornerFamily.ROUNDED, radius)
            shapeBuilder.setTopRightCorner(CornerFamily.ROUNDED, radius)
            shapeBuilder.setBottomLeftCorner(CornerFamily.ROUNDED, minimalRadius)
            shapeBuilder.setBottomRightCorner(CornerFamily.ROUNDED, minimalRadius)
        } else if (isLast) {
            shapeBuilder.setTopLeftCorner(CornerFamily.ROUNDED, minimalRadius)
            shapeBuilder.setTopRightCorner(CornerFamily.ROUNDED, minimalRadius)
            shapeBuilder.setBottomLeftCorner(CornerFamily.ROUNDED, radius)
            shapeBuilder.setBottomRightCorner(CornerFamily.ROUNDED, radius)
        } else {
            shapeBuilder.setAllCorners(CornerFamily.ROUNDED, minimalRadius)
        }
        cardView.shapeAppearanceModel = shapeBuilder.build()
    }

    private fun getRelativeTime(timeMillis: Long): String {
        val now = System.currentTimeMillis()
        val diff = now - timeMillis
        return when {
            diff < android.text.format.DateUtils.MINUTE_IN_MILLIS -> "Just now"
            diff < android.text.format.DateUtils.HOUR_IN_MILLIS -> "${diff / android.text.format.DateUtils.MINUTE_IN_MILLIS} min ago"
            diff < android.text.format.DateUtils.DAY_IN_MILLIS -> "${diff / android.text.format.DateUtils.HOUR_IN_MILLIS} hr ago"
            else -> android.text.format.DateUtils.getRelativeTimeSpanString(timeMillis, now, android.text.format.DateUtils.DAY_IN_MILLIS).toString()
        }
    }


    private fun highlightText(text: String, query: String, context: android.content.Context): CharSequence {
        if (query.isEmpty() || !text.replace(Regex("[^0-9+]"), "").contains(query) && !text.lowercase().contains(query.lowercase())) {
            return text
        }

        val spannable = SpannableString(text)
        // Using a distinct color from Material 3 palette: Tertiary or Error can be used for contrast
        val highlightColor = getColorFromAttr(context, com.google.android.material.R.attr.colorTertiary)
        
        // Highlight in name (case insensitive)
        val lowerText = text.lowercase()
        val lowerQuery = query.lowercase()
        var start = lowerText.indexOf(lowerQuery)
        while (start >= 0) {
            spannable.setSpan(
                ForegroundColorSpan(highlightColor),
                start,
                start + query.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            spannable.setSpan(
                StyleSpan(Typeface.BOLD),
                start,
                start + query.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            start = lowerText.indexOf(lowerQuery, start + query.length)
        }

        // Highlight in number (matched digits)
        val cleanText = text.replace(Regex("[^0-9+]"), "")
        if (cleanText.contains(query)) {
            var matchStart = cleanText.indexOf(query)
            while (matchStart >= 0) {
                // Find actual indices in original text
                var digitCount = 0
                var actualStart = -1
                var actualEnd = -1
                for (i in text.indices) {
                    if (text[i].isDigit() || text[i] == '+') {
                        if (digitCount == matchStart) actualStart = i
                        digitCount++
                        if (digitCount == matchStart + query.length) {
                            actualEnd = i + 1
                            break
                        }
                    }
                }
                if (actualStart != -1 && actualEnd != -1) {
                    spannable.setSpan(
                        ForegroundColorSpan(highlightColor),
                        actualStart,
                        actualEnd,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                    spannable.setSpan(
                        StyleSpan(Typeface.BOLD),
                        actualStart,
                        actualEnd,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                    )
                }
                matchStart = cleanText.indexOf(query, matchStart + 1)
            }
        }

        return spannable
    }

    private fun getColorFromAttr(context: android.content.Context, @AttrRes attr: Int): Int {
        val typedValue = TypedValue()
        context.theme.resolveAttribute(attr, typedValue, true)
        return typedValue.data
    }

    private fun getMaterialColorForName(identifier: String): Pair<Int, Int> {
        val colors = listOf(
            0xFFD0E4FF.toInt() to 0xFF001D35.toInt(),
            0xFFE7E0FF.toInt() to 0xFF1D192B.toInt(),
            0xFFC2EAD0.toInt() to 0xFF00210E.toInt(),
            0xFFFFDBCF.toInt() to 0xFF341000.toInt(),
            0xFFF9DEDC.toInt() to 0xFF410E0B.toInt(),
            0xFFFFD8E4.toInt() to 0xFF31111D.toInt(),
            0xFFFAE2A1.toInt() to 0xFF241A00.toInt(),
            0xFFE0E2EC.toInt() to 0xFF191C20.toInt(),
            0xFFB2F2BB.toInt() to 0xFF092100.toInt(),
            0xFFFFE3E3.toInt() to 0xFF410002.toInt(),
            0xFFD3E5EF.toInt() to 0xFF001E2E.toInt(),
            0xFFF2E0FF.toInt() to 0xFF260058.toInt(),
            0xFFFFDCC0.toInt() to 0xFF2F1500.toInt(),
            0xFFE2F3F9.toInt() to 0xFF001F26.toInt(),
            0xFFFFD9E2.toInt() to 0xFF3E001D.toInt(),
            0xFFDCE5DE.toInt() to 0xFF101C19.toInt()
        )
        val clean = identifier.replace("[^A-Za-z0-9]".toRegex(), "")
        var hash = 0L
        for (char in clean) hash = char.code + (hash shl 5) - hash
        return colors[(Math.abs(hash) % colors.size).toInt()]
    }

    override fun getItemCount() = items.size
}

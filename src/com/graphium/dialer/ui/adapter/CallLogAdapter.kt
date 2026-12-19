package com.graphium.dialer.ui.adapter

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri

import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import android.provider.ContactsContract
import com.graphium.dialer.ui.activity.ContactDetailsActivity
import android.widget.Toast
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.graphium.dialer.R
import com.graphium.dialer.ui.activity.DialerActivity
import com.google.android.material.card.MaterialCardView
import com.google.android.material.imageview.ShapeableImageView
import com.google.android.material.shape.CornerFamily
import com.google.android.material.shape.ShapeAppearanceModel
import com.graphium.dialer.util.makeCall
import androidx.core.view.isVisible
import java.text.SimpleDateFormat
import java.util.*

data class CallLogEntry(
    val id: Long,
    val name: String?,
    val number: String,
    val type: Int,
    val date: Long,
    val photoUri: String? = null,
    val duration: Long = 0L,
    val count: Int = 1,
    val isBlocked: Boolean = false
)

sealed class CallLogItem {
    data class Header(val title: String) : CallLogItem()
    data class Entry(val entry: CallLogEntry) : CallLogItem()
}

class CallLogAdapter :
    ListAdapter<CallLogItem, RecyclerView.ViewHolder>(CallLogDiffCallback()) {

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_ENTRY = 1
    }

    class CallLogDiffCallback : DiffUtil.ItemCallback<CallLogItem>() {
        override fun areItemsTheSame(oldItem: CallLogItem, newItem: CallLogItem): Boolean {
            return when {
                oldItem is CallLogItem.Header && newItem is CallLogItem.Header -> oldItem.title == newItem.title
                oldItem is CallLogItem.Entry && newItem is CallLogItem.Entry -> oldItem.entry.id == newItem.entry.id
                else -> false
            }
        }

        override fun areContentsTheSame(oldItem: CallLogItem, newItem: CallLogItem): Boolean {
            return oldItem == newItem
        }
    }

    class HeaderViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.header_title)
    }

    class EntryViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cardView: MaterialCardView = view as MaterialCardView
        val name: TextView = view.findViewById(R.id.caller_name)
        val time: TextView = view.findViewById(R.id.call_time)
        val typeIcon: ImageView = view.findViewById(R.id.call_type_icon)
        val contactPhoto: ShapeableImageView = view.findViewById(R.id.contact_photo)
        val contactInitial: TextView = view.findViewById(R.id.contact_initial)
        val btnCall: MaterialButton = view.findViewById(R.id.btn_call)
        val recordingIcon: ImageView = view.findViewById(R.id.recording_icon)
    }

    override fun getItemViewType(position: Int): Int {
        return when (getItem(position)) {
            is CallLogItem.Header -> TYPE_HEADER
            is CallLogItem.Entry -> TYPE_ENTRY
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == TYPE_HEADER) {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_call_log_header, parent, false)
            HeaderViewHolder(view)
        } else {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_call_log, parent, false)
            EntryViewHolder(view)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = getItem(position)
        if (holder is HeaderViewHolder && item is CallLogItem.Header) {
            holder.title.text = item.title
        } else if (holder is EntryViewHolder && item is CallLogItem.Entry) {
            val entry = item.entry
            
            // In ContactDetailsActivity, we might want to disable the click to avoid recursive dialogs
            val isInsideDetails = holder.itemView.context is com.graphium.dialer.ui.activity.ContactDetailsActivity
            
            // Dynamic Corner Radius Logic
            val isFirst = position == 0 || getItem(position - 1) is CallLogItem.Header
            val isLast = position == itemCount - 1 || getItem(position + 1) is CallLogItem.Header
            
            val radius = 16f * holder.itemView.context.resources.displayMetrics.density
            val minimalRadius = 6f * holder.itemView.context.resources.displayMetrics.density
            val shapeBuilder = ShapeAppearanceModel.builder()
            
            if (isFirst && isLast) {
                // Only item in category - all corners rounded
                shapeBuilder.setAllCorners(CornerFamily.ROUNDED, radius)
            } else if (isFirst) {
                // First item - top corners rounded
                shapeBuilder.setTopLeftCorner(CornerFamily.ROUNDED, radius)
                shapeBuilder.setTopRightCorner(CornerFamily.ROUNDED, radius)
                shapeBuilder.setBottomLeftCorner(CornerFamily.ROUNDED, minimalRadius)
                shapeBuilder.setBottomRightCorner(CornerFamily.ROUNDED, minimalRadius)
            } else if (isLast) {
                // Last item - bottom corners rounded
                shapeBuilder.setTopLeftCorner(CornerFamily.ROUNDED, minimalRadius)
                shapeBuilder.setTopRightCorner(CornerFamily.ROUNDED, minimalRadius)
                shapeBuilder.setBottomLeftCorner(CornerFamily.ROUNDED, radius)
                shapeBuilder.setBottomRightCorner(CornerFamily.ROUNDED, radius)
            } else {
                // Middle item - minimal rounded corners
                shapeBuilder.setAllCorners(CornerFamily.ROUNDED, minimalRadius)
            }
            holder.cardView.shapeAppearanceModel = shapeBuilder.build()

            // Show Name if available, otherwise show number as primary
            val displayName = if (!entry.name.isNullOrEmpty()) entry.name else entry.number
            val baseName = if (entry.count > 1) "$displayName (${entry.count})" else displayName
            
            if (entry.isBlocked) {
                holder.name.text = "$baseName . blocked"
                holder.name.setTextColor(android.graphics.Color.RED)
            } else {
                holder.name.text = baseName
                // Get default text color from theme
                val typedValue = android.util.TypedValue()
                holder.itemView.context.theme.resolveAttribute(com.google.android.material.R.attr.colorOnSurface, typedValue, true)
                holder.name.setTextColor(typedValue.data)
            }
            
            // Handle Avatar/Initial with Colors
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

            // Format Time
            // When, and the time of day of the call (12/24-hour as the user's setting).
            holder.time.text = holder.itemView.context.getString(R.string.call_log_when,
                getRelativeTime(entry.date),
                android.text.format.DateFormat.getTimeFormat(holder.itemView.context).format(Date(entry.date)))

            // Call Type Icon
            val iconRes = when (entry.type) {
                android.provider.CallLog.Calls.INCOMING_TYPE -> R.drawable.ic_call_incoming
                android.provider.CallLog.Calls.OUTGOING_TYPE -> R.drawable.ic_call_outgoing
                android.provider.CallLog.Calls.MISSED_TYPE -> R.drawable.ic_call_missed
                else -> R.drawable.ic_history
            }
            holder.typeIcon.setImageResource(iconRes)

            // The call was recorded.
            // Tapping the mic plays it. (A failed lookup or launch must never take the call log
            // down.)
            val recorded = try {
                com.graphium.dialer.recording.RecordingStore
                    .forCall(holder.itemView.context, entry.date, entry.number)
            } catch (e: Exception) {
                android.util.Log.w("CallLogAdapter", "Can't look up the call's recording", e)
                null
            }
            holder.recordingIcon.isVisible = recorded != null
            holder.recordingIcon.setOnClickListener { v ->
                try {
                    v.context.startActivity(com.graphium.dialer.ui.activity.RecordingsActivity.intent(
                        v.context, entry.number, recorded?.callTime ?: -1L))
                } catch (e: Exception) {
                    android.util.Log.w("CallLogAdapter", "Can't open the recording", e)
                }
            }

            // Call Action
            holder.btnCall.setOnClickListener {
                it.context.makeCall(entry.number)
            }

            holder.cardView.setOnClickListener {
                if (!isInsideDetails) {
                    showOptionsDialog(it.context, entry)
                }
            }
            
            holder.cardView.isClickable = !isInsideDetails
            holder.cardView.isFocusable = !isInsideDetails
            holder.cardView.foreground = if (isInsideDetails) null else holder.cardView.foreground

            holder.cardView.setOnLongClickListener {
                if (isInsideDetails) return@setOnLongClickListener false
                val clipboard = it.context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newPlainText("phone_number", entry.number)
                clipboard.setPrimaryClip(clip)
                Toast.makeText(it.context, "Number copied to clipboard", Toast.LENGTH_SHORT).show()
                true
            }
        }
    }

    private fun showOptionsDialog(context: Context, entry: CallLogEntry) {
        val dialog = BottomSheetDialog(context)
        val view = View.inflate(context, R.layout.dialog_call_log_options, null)
        
        val titleView = view.findViewById<TextView>(R.id.dialog_title)
        val subtitleView = view.findViewById<TextView>(R.id.dialog_subtitle)
        val initialView = view.findViewById<TextView>(R.id.contact_initial)
        val photoView = view.findViewById<com.google.android.material.imageview.ShapeableImageView>(R.id.contact_photo)

        val displayName = entry.name ?: entry.number
        titleView.text = displayName
        // Number, date and time of the call, and how long it lasted.
        val callDate = Date(entry.date)
        val whenText = android.text.format.DateFormat.getMediumDateFormat(context).format(callDate) +
            " " + android.text.format.DateFormat.getTimeFormat(context).format(callDate)
        subtitleView.text = buildString {
            append(entry.number)
            append(" · ")
            append(whenText)
            if (entry.duration > 0) {
                append(" · ")
                append(DateUtils.formatElapsedTime(entry.duration))
            }
        }
        
        if (entry.photoUri != null) {
            photoView.setImageURI(Uri.parse(entry.photoUri))
            photoView.visibility = View.VISIBLE
            initialView.visibility = View.GONE
        } else {
            photoView.visibility = View.GONE
            initialView.visibility = View.VISIBLE
            val initial = if (!entry.name.isNullOrEmpty()) entry.name[0].uppercaseChar().toString() else "#"
            initialView.text = initial
            val colorPair = getMaterialColorForName(displayName)
            initialView.background.setTint(colorPair.first)
            initialView.setTextColor(colorPair.second)
        }

        view.findViewById<View>(R.id.btn_call).setOnClickListener {
            context.makeCall(entry.number)
            dialog.dismiss()
        }
        
        view.findViewById<View>(R.id.btn_message).setOnClickListener {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("smsto:${entry.number}")
            }
            context.startActivity(intent)
            dialog.dismiss()
        }
        
        view.findViewById<View>(R.id.btn_copy_number).setOnClickListener {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("phone_number", entry.number)
            clipboard.setPrimaryClip(clip)
            dialog.dismiss()
        }

        view.findViewById<View>(R.id.btn_share_contact).setOnClickListener {
            val vCardContent = StringBuilder()
            vCardContent.append("BEGIN:VCARD\n")
            vCardContent.append("VERSION:3.0\n")

            val displayName = entry.name
            if (!displayName.isNullOrBlank()) {
                vCardContent.append("FN:").append(displayName).append("\n")
            }
            if (entry.number.isNotBlank()) {
                vCardContent.append("TEL;TYPE=CELL:").append(entry.number).append("\n")
            }
            vCardContent.append("END:VCARD")

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/x-vcard"
                putExtra(Intent.EXTRA_TEXT, vCardContent.toString())
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share contact via"))
            dialog.dismiss()
        }
        
        // Notes added during the call, with how far into the call each one was.
        val notes = try {
            com.graphium.dialer.notes.CallNotesStore.forCall(context, entry.date, entry.number)
        } catch (e: Exception) {
            emptyList()
        }
        if (notes.isNotEmpty()) {
            val total = com.graphium.dialer.notes.CallNotesStore.formatOffset(entry.duration)
            view.findViewById<TextView>(R.id.call_notes_text).text = notes.joinToString("\n") {
                context.getString(R.string.call_note_line,
                    com.graphium.dialer.notes.CallNotesStore.formatOffset(it.offsetSec.toLong()),
                    total, it.text)
            }
            view.findViewById<View>(R.id.call_notes_container).isVisible = true
        }

        view.findViewById<View>(R.id.btn_edit_before_call).setOnClickListener {
            val intent = Intent(context, DialerActivity::class.java).apply {
                action = Intent.ACTION_DIAL
                data = Uri.parse("tel:${entry.number}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            context.startActivity(intent)
            dialog.dismiss()
        }

        // The number's call recordings; plays the one of this call if it was recorded.
        val recordings = com.graphium.dialer.recording.RecordingStore.forNumber(context, entry.number)
        view.findViewById<View>(R.id.btn_recordings).apply {
            isVisible = recordings.isNotEmpty()
            setOnClickListener {
                try {
                    val thisCall = com.graphium.dialer.recording.RecordingStore
                        .forCall(context, entry.date, entry.number)
                    context.startActivity(com.graphium.dialer.ui.activity.RecordingsActivity.intent(
                        context, entry.number, thisCall?.callTime ?: -1L))
                } catch (e: Exception) {
                    android.util.Log.w("CallLogAdapter", "Can't open the recordings", e)
                }
                dialog.dismiss()
            }
        }

        view.findViewById<View>(R.id.btn_details).setOnClickListener {
            val intent = ContactDetailsActivity.getStartIntent(context, entry.name, entry.number, showHistory = true)
            context.startActivity(intent)
            dialog.dismiss()
        }

        val btnBlock = view.findViewById<MaterialButton>(R.id.btn_block)
        val isBlocked = com.graphium.dialer.util.CallLogHelper.isNumberBlocked(context, entry.number)
        
        if (isBlocked) {
            btnBlock.text = "Unblock number"
            btnBlock.setIconResource(R.drawable.call_answer) // Or a suitable unblock icon
        } else {
            btnBlock.text = "Block number"
            btnBlock.setIconResource(R.drawable.ic_backspace)
        }

        btnBlock.setOnClickListener {
            val newBlockedStatus = !isBlocked
            if (isBlocked) {
                com.graphium.dialer.util.CallLogHelper.unblockNumber(context, entry.number)
                Toast.makeText(context, "Number unblocked", Toast.LENGTH_SHORT).show()
            } else {
                com.graphium.dialer.util.CallLogHelper.blockNumber(context, entry.number)
                Toast.makeText(context, "Number blocked", Toast.LENGTH_SHORT).show()
            }
            updateBlockedStatusInAdapter(entry.number, newBlockedStatus)
            dialog.dismiss()
        }

        view.findViewById<View>(R.id.btn_delete_call).setOnClickListener {
            com.graphium.dialer.util.CallLogHelper.deleteCallLog(context, entry.id)
            Toast.makeText(context, "Call deleted", Toast.LENGTH_SHORT).show()
            removeItemFromAdapter(entry.id)
            dialog.dismiss()
        }

        view.findViewById<View>(R.id.btn_clear_history).setOnClickListener {
            com.graphium.dialer.util.CallLogHelper.clearHistoryForNumber(context, entry.number)
            Toast.makeText(context, "History cleared", Toast.LENGTH_SHORT).show()
            removeNumberFromAdapter(entry.number)
            dialog.dismiss()
        }

        // Apply corner radius to buttons
        applyButtonCornerRadii(view)
        
        dialog.setContentView(view)
        dialog.show()
    }

    private fun applyButtonCornerRadii(rootView: View) {
        val container = rootView.findViewById<ViewGroup>(R.id.options_container) ?: return
        val buttons = mutableListOf<MaterialButton>()
        for (i in 0 until container.childCount) {
            val child = container.getChildAt(i)
            if (child is MaterialButton && child.isVisible) {
                buttons.add(child)
            }
        }

        if (buttons.isEmpty()) return

        val radius = 16f * rootView.context.resources.displayMetrics.density
        val minimalRadius = 4f * rootView.context.resources.displayMetrics.density
        
        // Get a subtle background color from the theme
        val typedValue = android.util.TypedValue()
        val theme = rootView.context.theme
        val attrId = try {
            com.google.android.material.R.attr.colorSurfaceVariant
        } catch (e: Exception) {
            android.R.attr.colorBackground
        }
        theme.resolveAttribute(attrId, typedValue, true)
        val backgroundColor = typedValue.data

        buttons.forEachIndexed { index, button ->
            val isFirst = index == 0
            val isLast = index == buttons.size - 1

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
            
            button.shapeAppearanceModel = shapeBuilder.build()
            button.backgroundTintList = android.content.res.ColorStateList.valueOf(backgroundColor)
            button.insetTop = 0
            button.insetBottom = 0
            
            // Adjust margins to make them look grouped
            val params = button.layoutParams as android.view.ViewGroup.MarginLayoutParams
            params.setMargins(0, if (isFirst) 0 else (1 * rootView.context.resources.displayMetrics.density).toInt(), 0, 0)
            button.layoutParams = params
        }
    }

    private fun updateBlockedStatusInAdapter(number: String, isBlocked: Boolean) {
        val currentList = currentList.toMutableList()
        currentList.forEachIndexed { index, item ->
            if (item is CallLogItem.Entry && item.entry.number == number) {
                currentList[index] = CallLogItem.Entry(item.entry.copy(isBlocked = isBlocked))
            }
        }
        submitList(currentList)
    }

    private fun removeItemFromAdapter(id: Long) {
        val currentList = currentList.toMutableList()
        val index = currentList.indexOfFirst { it is CallLogItem.Entry && it.entry.id == id }
        if (index != -1) {
            currentList.removeAt(index)
            cleanupHeaders(currentList)
            submitList(currentList)
        }
    }

    private fun removeNumberFromAdapter(number: String) {
        val currentList = currentList.toMutableList()
        val iterator = currentList.iterator()
        while (iterator.hasNext()) {
            val item = iterator.next()
            if (item is CallLogItem.Entry && item.entry.number == number) {
                iterator.remove()
            }
        }
        cleanupHeaders(currentList)
        submitList(currentList)
    }

    private fun cleanupHeaders(list: MutableList<CallLogItem>) {
        var i = 0
        while (i < list.size) {
            if (list[i] is CallLogItem.Header) {
                if (i == list.size - 1 || list[i + 1] is CallLogItem.Header) {
                    list.removeAt(i)
                    continue
                }
            }
            i++
        }
    }

    private fun refreshData(context: Context) {
        if (context is androidx.fragment.app.FragmentActivity) {
            context.supportFragmentManager.fragments.forEach { fragment ->
                if (fragment is com.graphium.dialer.ui.fragment.HistoryFragment) {
                    fragment.refresh()
                }
                fragment.childFragmentManager.fragments.forEach { child ->
                    if (child is com.graphium.dialer.ui.fragment.HistoryFragment) {
                        child.refresh()
                    }
                }
            }
        }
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
        for (char in clean) {
            hash = char.code + (hash shl 5) - hash
        }
        
        val index = (Math.abs(hash) % colors.size).toInt()
        return colors[index]
    }

    private fun getRelativeTime(timeMillis: Long): String {
        val now = System.currentTimeMillis()
        val diff = now - timeMillis

        return when {
            diff < DateUtils.MINUTE_IN_MILLIS -> "Just now"
            diff < DateUtils.HOUR_IN_MILLIS -> "${diff / DateUtils.MINUTE_IN_MILLIS} min ago"
            diff < DateUtils.DAY_IN_MILLIS -> "${diff / DateUtils.HOUR_IN_MILLIS} hr ago"
            DateUtils.isToday(timeMillis) -> "Today"
            isYesterday(timeMillis) -> "Yesterday"
            else -> {
                val sdf = SimpleDateFormat("dd MMM EEE", Locale.getDefault())
                sdf.format(Date(timeMillis))
            }
        }
    }

    private fun isYesterday(whenMillis: Long): Boolean {
        return DateUtils.isToday(whenMillis + DateUtils.DAY_IN_MILLIS)
    }

    override fun getItemCount() = currentList.size
}

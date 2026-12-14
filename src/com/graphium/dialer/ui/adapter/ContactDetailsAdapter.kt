package com.graphium.dialer.ui.adapter

import android.content.Intent
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.graphium.dialer.R
import com.graphium.dialer.model.ContactDetail
import com.graphium.dialer.model.DetailType
import com.graphium.dialer.util.makeCall

sealed class DetailListItem {
    data class Header(val title: String) : DetailListItem()
    data class Detail(val detail: ContactDetail) : DetailListItem()
}

class ContactDetailsAdapter(private val items: List<DetailListItem>) :
    RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_DETAIL = 1
    }

    class HeaderViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.header_title)
    }

    class DetailViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val icon: ImageView = view.findViewById(R.id.detail_icon)
        val value: TextView = view.findViewById(R.id.detail_value)
        val label: TextView = view.findViewById(R.id.detail_label)
        val btnAction: MaterialButton = view.findViewById(R.id.btn_action)
    }

    override fun getItemViewType(position: Int): Int {
        return when (items[position]) {
            is DetailListItem.Header -> TYPE_HEADER
            is DetailListItem.Detail -> TYPE_DETAIL
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return if (viewType == TYPE_HEADER) {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_contact_header, parent, false)
            HeaderViewHolder(view)
        } else {
            val view = LayoutInflater.from(parent.context)
                .inflate(R.layout.item_contact_detail, parent, false)
            DetailViewHolder(view)
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = items[position]
        if (holder is HeaderViewHolder && item is DetailListItem.Header) {
            holder.title.text = item.title
        } else if (holder is DetailViewHolder && item is DetailListItem.Detail) {
            val detail = item.detail
            holder.icon.setImageResource(detail.icon)
            holder.value.text = detail.value
            holder.label.text = detail.label

            when (detail.type) {
                DetailType.PHONE -> {
                    holder.btnAction.setIconResource(android.R.drawable.ic_menu_call)
                    holder.btnAction.setOnClickListener { it.context.makeCall(detail.value) }
                    holder.itemView.setOnClickListener { it.context.makeCall(detail.value) }
                }
                DetailType.EMAIL -> {
                    holder.btnAction.setIconResource(android.R.drawable.ic_dialog_email)
                    holder.btnAction.setOnClickListener {
                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:${detail.value}")
                        }
                        it.context.startActivity(intent)
                    }
                    holder.itemView.setOnClickListener {
                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("mailto:${detail.value}")
                        }
                        it.context.startActivity(intent)
                    }
                }
                DetailType.ADDRESS -> {
                    holder.btnAction.setIconResource(android.R.drawable.ic_dialog_map)
                    holder.btnAction.setOnClickListener {
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            data = Uri.parse("geo:0,0?q=${Uri.encode(detail.value)}")
                        }
                        it.context.startActivity(intent)
                    }
                    holder.itemView.setOnClickListener {
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            data = Uri.parse("geo:0,0?q=${Uri.encode(detail.value)}")
                        }
                        it.context.startActivity(intent)
                    }
                }
            }
        }
    }

    override fun getItemCount() = items.size
}

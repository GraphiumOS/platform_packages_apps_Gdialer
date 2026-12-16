package com.graphium.dialer.ui.adapter

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton
import com.graphium.dialer.R

class BlockedNumbersAdapter(
    private var numbers: List<String>,
    private val onUnblockClick: (String) -> Unit
) : RecyclerView.Adapter<BlockedNumbersAdapter.ViewHolder>() {

    class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvName: TextView = view.findViewById(R.id.tv_name)
        val tvNumber: TextView = view.findViewById(R.id.tv_number)
        val btnUnblock: MaterialButton = view.findViewById(R.id.btn_unblock)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_blocked_number, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val number = numbers[position]
        // The contact's name when the number is saved, else the number alone.
        val name = names[number]
        holder.tvName.text = name ?: number
        holder.tvNumber.text = number
        holder.tvNumber.visibility = if (name == null) View.GONE else View.VISIBLE
        holder.btnUnblock.setOnClickListener { onUnblockClick(number) }
    }

    override fun getItemCount() = numbers.size

    private var names: Map<String, String> = emptyMap()

    fun updateData(newNumbers: List<String>, newNames: Map<String, String> = emptyMap()) {
        numbers = newNumbers
        names = newNames
        notifyDataSetChanged()
    }
}
package com.rizz.musehub

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AccountAdapter(
    private val items: List<Account>,
    private val activeId: String?,
    private val onPick: (Account) -> Unit,
    private val onDelete: (Account) -> Unit
) : RecyclerView.Adapter<AccountAdapter.VH>() {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val avatar: TextView = view.findViewById(R.id.avatar)
        val name: TextView = view.findViewById(R.id.name)
        val badge: TextView = view.findViewById(R.id.badge)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_account, parent, false)
        return VH(v)
    }

    override fun getItemCount() = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val acc = items[position]
        holder.avatar.text = acc.name.take(1).uppercase()
        holder.name.text = acc.name
        holder.badge.visibility = if (acc.id == activeId) View.VISIBLE else View.GONE
        holder.itemView.setOnClickListener { onPick(acc) }
        holder.itemView.setOnLongClickListener { onDelete(acc); true }
    }
}

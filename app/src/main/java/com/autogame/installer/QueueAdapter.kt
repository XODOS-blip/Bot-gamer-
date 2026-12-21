package com.autogame.installer

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButton

class QueueAdapter(
    private val onRemove: (String) -> Unit,
    private val onRetry: (String) -> Unit
) : ListAdapter<InstallItem, QueueAdapter.ViewHolder>(DiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_install, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvPackageName: TextView = itemView.findViewById(R.id.tvPackageName)
        private val tvUrl: TextView = itemView.findViewById(R.id.tvUrl)
        private val tvStatus: TextView = itemView.findViewById(R.id.tvStatus)
        private val btnRetry: MaterialButton = itemView.findViewById(R.id.btnRetry)
        private val btnRemove: MaterialButton = itemView.findViewById(R.id.btnRemove)

        fun bind(item: InstallItem) {
            tvPackageName.text = item.packageName
            tvUrl.text = item.url

            val (statusText, colorRes) = when (item.status) {
                InstallStatus.WAITING -> "En espera" to R.color.status_waiting
                InstallStatus.PREPARING -> "Preparando" to R.color.status_preparing
                InstallStatus.OPENING_PLAY -> "Abriendo Play" to R.color.status_opening
                InstallStatus.INSTALLING -> "Instalando…" to R.color.status_installing
                InstallStatus.INSTALLED -> "Instalado" to R.color.status_installed
                InstallStatus.NEEDS_CONFIRMATION -> "Requiere confirmación" to R.color.status_needs_confirmation
                InstallStatus.ERROR -> "Error" to R.color.status_error
                InstallStatus.CANCELLED -> "Cancelado" to R.color.status_cancelled
            }

            tvStatus.text = statusText
            val bg = tvStatus.background
            if (bg is GradientDrawable) {
                bg.setColor(ContextCompat.getColor(itemView.context, colorRes))
            } else {
                val drawable = GradientDrawable().apply {
                    cornerRadius = 6f * itemView.resources.displayMetrics.density
                    setColor(ContextCompat.getColor(itemView.context, colorRes))
                }
                tvStatus.background = drawable
            }

            val showRetry = item.status == InstallStatus.ERROR ||
                item.status == InstallStatus.CANCELLED ||
                item.status == InstallStatus.NEEDS_CONFIRMATION
            btnRetry.visibility = if (showRetry) View.VISIBLE else View.GONE

            btnRetry.setOnClickListener { onRetry(item.id) }
            btnRemove.setOnClickListener { onRemove(item.id) }
        }
    }

    private class DiffCallback : DiffUtil.ItemCallback<InstallItem>() {
        override fun areItemsTheSame(old: InstallItem, new: InstallItem) = old.id == new.id
        override fun areContentsTheSame(old: InstallItem, new: InstallItem) = old == new
    }
}

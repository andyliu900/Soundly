package com.ideacode.soundly.feature.home

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.ideacode.soundly.R
import com.ideacode.soundly.common.ui.DisplayFormat
import com.ideacode.soundly.databinding.ItemHomeRecentBinding
import com.ideacode.soundly_sdk.api.model.domain.AudioProject
import com.ideacode.soundly_sdk.api.model.domain.AudioSourceType
import com.ideacode.soundly_sdk.api.model.domain.VariantType

internal class HomeRecentAdapter(private val onClick: (String) -> Unit) :
    ListAdapter<AudioProject, HomeRecentAdapter.Holder>(DIFF) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemHomeRecentBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )
    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(getItem(position))

    inner class Holder(private val binding: ItemHomeRecentBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(project: AudioProject) = with(binding) {
            val context = root.context
            val enhanced = project.variants.any { it.variantType == VariantType.ENHANCED }
            val label = when {
                enhanced -> R.string.recent_enhanced
                project.sourceType == AudioSourceType.IMPORTED -> R.string.recent_imported
                else -> R.string.recent_original
            }
            val timestamp = DisplayFormat.dateTime(context, project.createdAt)
            val versionCount = project.variants.size + 1
            recentTitle.text = project.title
            recentMetadata.text = context.getString(R.string.recent_metadata, context.getString(label), timestamp,
                context.resources.getQuantityString(R.plurals.version_count, versionCount, versionCount))
            recentDuration.text = DisplayFormat.durationMillis(project.original.durationMs)
            root.setOnClickListener { onClick(project.id) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<AudioProject>() {
            override fun areItemsTheSame(oldItem: AudioProject, newItem: AudioProject) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: AudioProject, newItem: AudioProject) = oldItem == newItem
        }
    }
}

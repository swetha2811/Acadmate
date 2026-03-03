package com.example.acadmate

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView
import com.example.acadmate.databinding.ItemOnboardingBinding

class OnboardingAdapter(
    private val items: List<OnboardingItem>,
    private val onSkipClicked: () -> Unit,
    private val onNextClicked: (Int) -> Unit
) : RecyclerView.Adapter<OnboardingAdapter.OnboardingViewHolder>() {

    inner class OnboardingViewHolder(private val binding: ItemOnboardingBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(item: OnboardingItem, position: Int) {
            // Set icon drawable
            binding.ivIcon.setImageResource(item.icon)

            // Set icon container background
            binding.iconContainer.setBackgroundResource(item.iconBackgroundRes)

            // Set text content
            binding.tvTitle.text = item.title
            binding.tvDescription.text = item.description

            // Skip button listener
            binding.tvSkip.setOnClickListener {
                onSkipClicked()
            }

            // Next button listener
            binding.btnNext.setOnClickListener {
                onNextClicked(position)
            }

            // Last page shows "Get Started" instead of "Next"
            binding.btnNext.text = if (position == items.size - 1)
                binding.root.context.getString(R.string.get_started)
            else
                binding.root.context.getString(R.string.next)

            // Update dot indicators
            setupIndicators(position)
        }

        private fun setupIndicators(currentPosition: Int) {
            binding.layoutIndicators.removeAllViews()
            val context = binding.root.context
            val displayMetrics = context.resources.displayMetrics
            val dpSize = (10 * displayMetrics.density).toInt()
            val dpMargin = (6 * displayMetrics.density).toInt()

            for (i in items.indices) {
                val dot = ImageView(context)
                dot.setImageResource(
                    if (i == currentPosition) R.drawable.indicator_active
                    else R.drawable.indicator_inactive
                )
                val params = LinearLayout.LayoutParams(dpSize, dpSize)
                params.setMargins(dpMargin, 0, dpMargin, 0)
                dot.layoutParams = params
                binding.layoutIndicators.addView(dot)
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OnboardingViewHolder {
        val binding = ItemOnboardingBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return OnboardingViewHolder(binding)
    }

    override fun onBindViewHolder(holder: OnboardingViewHolder, position: Int) {
        holder.bind(items[position], position)
    }

    override fun getItemCount(): Int = items.size
}

package com.graphium.dialer.ui.adapter

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.viewpager2.adapter.FragmentStateAdapter
import com.graphium.dialer.ui.fragment.ContactsFragment
import com.graphium.dialer.ui.fragment.HistoryFragment

class MainPagerAdapter(fragmentActivity: FragmentActivity) : FragmentStateAdapter(fragmentActivity) {
    override fun getItemCount(): Int = 3

    override fun createFragment(position: Int): Fragment {
        return when (position) {
            0 -> HistoryFragment()
            1 -> ContactsFragment()
            else -> com.graphium.dialer.ui.fragment.ConfigurationsFragment()
        }
    }
}

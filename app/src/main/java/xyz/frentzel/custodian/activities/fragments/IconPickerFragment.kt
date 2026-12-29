package xyz.frentzel.custodian.activities.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.activityViewModels
import androidx.fragment.app.commit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.material.tabs.TabLayout
import xyz.frentzel.custodian.R
import xyz.frentzel.custodian.database.ContextualDatabase
import xyz.frentzel.custodian.viewmodels.IconPickerViewModel
import kotlinx.coroutines.launch

class IconPickerFragment : DatabaseFragment() {

    private lateinit var tabLayout: TabLayout
    private var selectedTab = IconTab.STANDARD.ordinal

    private val iconPickerViewModel: IconPickerViewModel by activityViewModels()

    override fun onCreateView(
            inflater: LayoutInflater,
            container: ViewGroup?,
            savedInstanceState: Bundle?
    ): View? {
        return inflater.inflate(R.layout.fragment_tabs_pagination, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        tabLayout = view.findViewById(R.id.tabs_layout)
        resetAppTimeoutWhenViewFocusedOrChanged(view)
        selectedTab = (savedInstanceState ?: arguments)?.getInt(ICON_TAB_ARG) ?: selectedTab

        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                selectedTab = tab.position
                childFragmentManager.commit(allowStateLoss = true) {
                    replace(
                        R.id.tabs_container,
                        if (tab.position == IconTab.CUSTOM.ordinal)
                            IconCustomFragment() else IconStandardFragment()
                    )
                }
            }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })

        lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                iconPickerViewModel.customIconAdded.collect {
                    selectTab(IconTab.CUSTOM.ordinal)
                }
            }
        }
    }

    override fun onDatabaseRetrieved(database: ContextualDatabase) {
        val tabCount = if (database.allowCustomIcons) 2 else 1
        if (tabLayout.tabCount == tabCount) return
        tabLayout.removeAllTabs()
        tabLayout.addTab(tabLayout.newTab().setText(R.string.icon_section_standard), false)
        if (database.allowCustomIcons)
            tabLayout.addTab(tabLayout.newTab().setText(R.string.icon_section_custom), false)
        selectTab(selectedTab)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(ICON_TAB_ARG, selectedTab)
    }

    private fun selectTab(position: Int) {
        (tabLayout.getTabAt(position) ?: tabLayout.getTabAt(0))?.select()
    }

    enum class IconTab {
        STANDARD, CUSTOM
    }

    companion object {

        private const val ICON_TAB_ARG = "ICON_TAB_ARG"

        fun getInstance(iconTab: IconTab): IconPickerFragment {
            val fragment = IconPickerFragment()
            fragment.arguments = Bundle().apply {
                putInt(ICON_TAB_ARG, iconTab.ordinal)
            }
            return fragment
        }
    }
}
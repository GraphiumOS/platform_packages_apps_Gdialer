package com.graphium.dialer.ui.fragment

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.CallLog
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.graphium.dialer.R
import com.graphium.dialer.ui.adapter.CallLogAdapter
import com.graphium.dialer.ui.adapter.CallLogEntry
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.progressindicator.CircularProgressIndicator
import kotlinx.coroutines.*

class HistoryFragment : Fragment() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var loader: CircularProgressIndicator
    private lateinit var chipGroupFilters: ChipGroup
    private lateinit var emptyStateContainer: View
    private val scope = CoroutineScope(Dispatchers.Main + Job())
    internal var allLogs = mutableListOf<CallLogEntry>()

    // Store the currently selected filter type
    private var currentFilterType: Int = FILTER_TYPE_ALL

    companion object {
        const val FILTER_TYPE_ALL = -1
        const val FILTER_TYPE_UNKNOWN = -2
    }

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted: Boolean ->
        if (isGranted) {
            loadCallLog()
        }
    }

    private val callLogAdapter = CallLogAdapter()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_history, container, false)
        recyclerView = view.findViewById(R.id.recycler_view_history)
        recyclerView.layoutManager = LinearLayoutManager(context)
        recyclerView.adapter = callLogAdapter
        loader = view.findViewById(R.id.progress_loader)
        chipGroupFilters = view.findViewById(R.id.chip_group_filters)
        emptyStateContainer = view.findViewById(R.id.empty_state_container)
        return view
    }

    fun filter(query: String) {
        val filtered = if (query.isEmpty()) {
            allLogs
        } else {
            allLogs.filter {
                it.number.contains(query) || (it.name?.contains(query, ignoreCase = true) == true)
            }
        }
        val groupedItems = com.graphium.dialer.util.CallLogHelper.groupCallLogs(filtered)
        callLogAdapter.submitList(groupedItems)
    }

    fun refresh() {
        loadCallLog()
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        chipGroupFilters.setOnCheckedStateChangeListener { group, checkedIds ->
            val filterType = when (checkedIds.firstOrNull()) {
                R.id.chip_missed -> CallLog.Calls.MISSED_TYPE
                R.id.chip_incoming -> CallLog.Calls.INCOMING_TYPE
                R.id.chip_outgoing -> CallLog.Calls.OUTGOING_TYPE
                R.id.chip_unknown -> FILTER_TYPE_UNKNOWN
                else -> FILTER_TYPE_ALL
            }
            currentFilterType = filterType
            filterCallLogsByType(filterType)
        }

        // Set initial checked chip
        chipGroupFilters.findViewById<Chip>(R.id.chip_all)?.isChecked = true
    }

    override fun onResume() {
        super.onResume()
        checkPermissionAndLoad()
    }

    private fun filterCallLogsByType(filterType: Int) {
        scope.launch {
            val filteredLogs = withContext(Dispatchers.Default) {
                when (filterType) {
                    FILTER_TYPE_ALL -> allLogs
                    CallLog.Calls.MISSED_TYPE -> allLogs.filter { it.type == CallLog.Calls.MISSED_TYPE }
                    CallLog.Calls.INCOMING_TYPE -> allLogs.filter { it.type == CallLog.Calls.INCOMING_TYPE }
                    CallLog.Calls.OUTGOING_TYPE -> allLogs.filter { it.type == CallLog.Calls.OUTGOING_TYPE }
                    FILTER_TYPE_UNKNOWN -> allLogs.filter { it.number.isNullOrEmpty() || it.name.isNullOrEmpty() }
                    else -> allLogs
                }
            }
            val groupedItems = withContext(Dispatchers.Default) {
                com.graphium.dialer.util.CallLogHelper.groupCallLogs(filteredLogs)
            }
            
            callLogAdapter.submitList(groupedItems)
            emptyStateContainer.visibility = if (groupedItems.isEmpty()) View.VISIBLE else View.GONE
            recyclerView.visibility = if (groupedItems.isEmpty()) View.GONE else View.VISIBLE
        }
    }

    private fun checkPermissionAndLoad() {
        when {
            ContextCompat.checkSelfPermission(
                requireContext(),
                Manifest.permission.READ_CALL_LOG
            ) == PackageManager.PERMISSION_GRANTED -> {
                loadCallLog()
            }
            else -> {
                requestPermissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
            }
        }
    }

    private fun loadCallLog() {
        loader.visibility = View.VISIBLE
        scope.launch {
            val context = context ?: return@launch
            val callLogs = withContext(Dispatchers.IO) {
                com.graphium.dialer.util.CallLogHelper.fetchCallLogs(context)
            }
            allLogs.clear()
            allLogs.addAll(callLogs)
            filterCallLogsByType(currentFilterType)
            loader.visibility = View.GONE
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }
}

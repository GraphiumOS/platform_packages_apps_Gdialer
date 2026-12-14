package com.graphium.dialer.ui.activity.settings

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RadioButton
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.graphium.dialer.R
import com.graphium.dialer.ui.fragment.ConfigurationsFragment

data class SimAccount(
    val id: Int,
    val displayName: CharSequence,
    val number: String? = null,
    val simSlotIndex: Int = -1,
    val isAskEveryTime: Boolean = false
)

class CallingAccountsActivity : AppCompatActivity() {

    private lateinit var recyclerView: RecyclerView
    private lateinit var subscriptionManager: SubscriptionManager

    companion object {
        const val PREF_DEFAULT_SIM = "default_sim_id"
        const val PREF_ASK_EVERY_TIME = "ask_every_time"
        const val ASK_EVERY_TIME_ID = -2
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_calling_accounts)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main_container)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = "Calling Accounts"

        recyclerView = findViewById(R.id.recycler_view_sims)
        recyclerView.layoutManager = LinearLayoutManager(this)

        subscriptionManager = getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager

        loadSims()
    }

    private fun loadSims() {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return
        }

        val activeSubscriptions = subscriptionManager.activeSubscriptionInfoList ?: emptyList()
        val prefs = com.graphium.dialer.util.Prefs.get(this, ConfigurationsFragment.PREFS_NAME)
        var defaultSimId = prefs.getInt(PREF_DEFAULT_SIM, -1)
        var askEveryTimeSelected = prefs.getBoolean(PREF_ASK_EVERY_TIME, false)

        // If only one SIM is available, ensure "Ask every time" is not selected and set the default to the available SIM
        if (activeSubscriptions.size <= 1) {
            if (askEveryTimeSelected) {
                prefs.edit().remove(PREF_ASK_EVERY_TIME).apply()
                askEveryTimeSelected = false
            }
            if (activeSubscriptions.isNotEmpty() && defaultSimId != activeSubscriptions[0].subscriptionId) {
                prefs.edit().putInt(PREF_DEFAULT_SIM, activeSubscriptions[0].subscriptionId).apply()
                defaultSimId = activeSubscriptions[0].subscriptionId
            }
        }

        val simOptions = mutableListOf<SimAccount>()
        if (activeSubscriptions.size > 1) {
            simOptions.add(SimAccount(ASK_EVERY_TIME_ID, "Ask every time", isAskEveryTime = true))
        }
        simOptions.addAll(activeSubscriptions.map { sim ->
            SimAccount(sim.subscriptionId, sim.displayName, sim.number, sim.simSlotIndex)
        })

        recyclerView.adapter = SimAdapter(simOptions, defaultSimId, askEveryTimeSelected) { selectedId, isAskEveryTime ->
            val editor = prefs.edit()
            editor.putBoolean(PREF_ASK_EVERY_TIME, isAskEveryTime)
            if (isAskEveryTime) {
                editor.remove(PREF_DEFAULT_SIM)
            } else {
                editor.putInt(PREF_DEFAULT_SIM, selectedId)
            }
            editor.apply()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    inner class SimAdapter(
        private val sims: List<SimAccount>,
        private var selectedId: Int,
        private var isAskEveryTimeSelected: Boolean,
        private val onSelected: (Int, Boolean) -> Unit
    ) : RecyclerView.Adapter<SimAdapter.ViewHolder>() {

        inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val name: TextView = view.findViewById(R.id.sim_name)
            val number: TextView = view.findViewById(R.id.sim_number)
            val icon: ImageView = view.findViewById(R.id.sim_icon)
            val selector: RadioButton = view.findViewById(R.id.sim_selector)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_calling_account, parent, false)
            return ViewHolder(view)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val sim = sims[position]
            holder.name.text = sim.displayName
            holder.number.text = sim.number ?: if (sim.isAskEveryTime) "" else "Slot ${sim.simSlotIndex + 1}"
            holder.icon.visibility = if (sim.isAskEveryTime) View.GONE else View.VISIBLE

            holder.selector.isChecked = if (sim.isAskEveryTime) isAskEveryTimeSelected else sim.id == selectedId

            holder.itemView.setOnClickListener {
                if (sim.isAskEveryTime) {
                    isAskEveryTimeSelected = true
                    onSelected(sim.id, true)
                } else {
                    selectedId = sim.id
                    isAskEveryTimeSelected = false
                    onSelected(selectedId, false)
                }
                notifyDataSetChanged()
            }
        }

        override fun getItemCount() = sims.size
    }
}

package com.shieldpilot

import android.app.*
import android.content.*
import android.net.VpnService
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var domains: EditText
    private lateinit var target: EditText
    private lateinit var automation: Switch
    private val prefs by lazy { getSharedPreferences("shieldpilot", MODE_PRIVATE) }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (18 * resources.displayMetrics.density).toInt()
        val layout = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(pad,pad,pad,pad) }
        layout.addView(TextView(this).apply { text="ShieldPilot"; textSize=28f; setTextColor(0xff172554.toInt()) })
        layout.addView(TextView(this).apply { text="DNS protection + optional screen helper"; textSize=14f })
        status=TextView(this).apply { text="VPN: stopped"; textSize=16f; setPadding(0,pad,0,pad) }; layout.addView(status)
        val vpnButton=Button(this).apply { text="Start / stop DNS protection"; setOnClickListener {
            if (DnsVpnService.running) stopService(Intent(this@MainActivity,DnsVpnService::class.java))
            else { val i=VpnService.prepare(this@MainActivity); if(i!=null) startActivityForResult(i,41) else startVpn() }
            updateStatus()
        } }; layout.addView(vpnButton)
        layout.addView(TextView(this).apply { text="Blocked domains (one per line)"; textSize=16f })
        domains=EditText(this).apply { minLines=4; gravity=Gravity.TOP; setText(prefs.getString("domains", "doubleclick.net\nadservice.google.com\ntracking.example")) }
        layout.addView(domains)
        layout.addView(Button(this).apply { text="Save blocklist"; setOnClickListener {
            prefs.edit().putString("domains",domains.text.toString()).apply()
            sendBroadcast(Intent(DnsVpnService.ACTION_RELOAD).setPackage(packageName)); toast("Blocklist saved")
        }})
        layout.addView(TextView(this).apply { text="Automation target package (blank = any app)"; textSize=16f; setPadding(0,pad,0,0) })
        target=EditText(this).apply { singleLine=true; hint="e.g. com.example.game"; setText(prefs.getString("target","")) }; layout.addView(target)
        automation=Switch(this).apply { text="Enable visible-button helper"; isChecked=prefs.getBoolean("automation",false)
            setOnCheckedChangeListener { _,v -> prefs.edit().putBoolean("automation",v).putString("target",target.text.toString()).apply()
                toast(if(v) "Open Accessibility settings and enable ShieldPilot" else "Helper disabled") } }
        layout.addView(automation)
        layout.addView(Button(this).apply { text="Open Accessibility settings"; setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } })
        layout.addView(TextView(this).apply {
            text="Helper scope: taps visible buttons labelled “claim gem”, “collect gem”, or “continue”, and closes buttons clearly labelled “close ad” / “skip ad”. It does not click answer choices or interact with payment, login, or system dialogs.\n\nDNS mode uses Android's local VPN slot. It filters domain lookups only; it does not inspect HTTPS traffic. Disable other VPN apps while active."
            textSize=13f; setPadding(0,pad,0,0)
        })
        setContentView(ScrollView(this).apply { addView(layout) })
    }
    private fun startVpn(){ startService(Intent(this,DnsVpnService::class.java)); updateStatus() }
    override fun onActivityResult(r:Int,c:Int,d:Intent?){ super.onActivityResult(r,c,d); if(r==41 && c==RESULT_OK) startVpn() }
    private fun updateStatus(){ status.text=if(DnsVpnService.running) "VPN: running" else "VPN: stopped" }
    private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    override fun onResume(){super.onResume(); if(::status.isInitialized) updateStatus()}
}

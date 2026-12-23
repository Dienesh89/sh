package com.shieldpilot

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class PilotAccessibilityService: AccessibilityService() {
    private var lastAction=0L
    override fun onAccessibilityEvent(event:AccessibilityEvent?) {
        val p=getSharedPreferences("shieldpilot", MODE_PRIVATE)
        if(!p.getBoolean("automation",false)) return
        val target=p.getString("target","").orEmpty()
        if(target.isNotBlank() && rootInActiveWindow?.packageName?.toString()!=target) return
        val now=System.currentTimeMillis(); if(now-lastAction<1200) return
        val root=rootInActiveWindow ?: return
        val labels=listOf("claim gem","collect gem","gem & continue","close ad","skip ad","continue")
        val hit=findAction(root,labels)
        if(hit!=null && hit.isClickable){ hit.performAction(AccessibilityNodeInfo.ACTION_CLICK); lastAction=now }
        else if(hit!=null){ var n=hit.parent; while(n!=null && !n.isClickable)n=n.parent
            if(n!=null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) lastAction=now }
    }
    private fun findAction(n:AccessibilityNodeInfo,labels:List<String>):AccessibilityNodeInfo? {
        val s=(n.text?.toString()+" "+n.contentDescription?.toString()).lowercase()
        if(labels.any{s.contains(it)}) return n
        for(i in 0 until n.childCount){ val child=n.getChild(i) ?: continue; val found=findAction(child,labels); if(found!=null)return found }
        return null
    }
    override fun onInterrupt() {}
}

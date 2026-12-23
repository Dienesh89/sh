package com.shieldpilot

import android.app.*
import android.content.*
import android.net.VpnService
import android.os.*
import java.io.*
import java.net.*
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

class DnsVpnService : VpnService() {
    companion object {
        @Volatile var running=false
        const val ACTION_RELOAD="com.shieldpilot.RELOAD"
    }
    private var thread:Thread?=null
    private val active=AtomicBoolean(false)
    private var tun:ParcelFileDescriptor?=null
    private val prefs by lazy { getSharedPreferences("shieldpilot", MODE_PRIVATE) }
    private val reload=object:BroadcastReceiver(){ override fun onReceive(c:Context?,i:Intent?){ /* next DNS packet reloads list */ } }
    override fun onCreate(){ super.onCreate(); registerReceiver(reload,IntentFilter(ACTION_RELOAD)) }
    override fun onStartCommand(i:Intent?,f:Int,id:Int):Int { startTunnel(); return START_STICKY }
    private fun startTunnel(){
        if(active.get()) return
        val p=Builder().setSession("ShieldPilot DNS filter").addAddress("10.13.0.1",32)
            .addRoute("10.13.0.2",32).addDnsServer("10.13.0.2").setMtu(1500).establish() ?: return
        tun=p; active.set(true); running=true
        startForeground(7, Notification.Builder(this).setContentTitle("ShieldPilot active")
            .setContentText("Filtering DNS requests").setSmallIcon(android.R.drawable.ic_lock_lock)
            .setOngoing(true).build())
        thread=Thread { loop(p) }.also { it.start() }
    }
    private fun loop(fd:ParcelFileDescriptor){
        val input=FileInputStream(fd.fileDescriptor); val output=FileOutputStream(fd.fileDescriptor)
        val buf=ByteArray(32767)
        while(active.get()){
            try {
                val n=input.read(buf); if(n<28) continue
                val packet=buf.copyOf(n)
                if((packet[0].toInt() and 0x0f)!=4) continue
                val ihl=(packet[0].toInt() and 15)*4
                if(ihl<20 || n<ihl+8) continue
                if(packet[9].toInt()!=17) continue
                val udp=ihl; val srcPort=u16(packet,udp); val dstPort=u16(packet,udp+2)
                if(dstPort!=53) continue
                val dnsOff=udp+8; val qname=parseName(packet,dnsOff+12) ?: continue
                val block=prefs.getString("domains","").orEmpty().lines().map{it.trim().lowercase().trimEnd('.')}.filter{it.isNotBlank()}
                    .any{qname==it || qname.endsWith("."+it)}
                if(block){
                    val resp=packet.copyOf(n)
                    resp[12]=packet[16]; resp[13]=packet[17]; resp[14]=packet[18]; resp[15]=packet[19]
                    resp[16]=packet[12]; resp[17]=packet[13]; resp[18]=packet[14]; resp[19]=packet[15]
                    resp[10]=0;resp[11]=0
                    resp[udp]=packet[udp+2];resp[udp+1]=packet[udp+3];resp[udp+2]=packet[udp];resp[udp+3]=packet[udp+1]
                    val len=u16(packet,udp+4); resp[udp+6]=0;resp[udp+7]=0
                    resp[dnsOff+2]=(0x81).toByte(); resp[dnsOff+3]=(0x83).toByte()
                    resp[dnsOff+6]=0;resp[dnsOff+7]=0;resp[dnsOff+8]=0;resp[dnsOff+9]=0;resp[dnsOff+10]=0;resp[dnsOff+11]=0
                    put16(resp,10,ipChecksum(resp,ihl)); put16(resp,udp+6,udpChecksum(resp,ihl,len))
                    output.write(resp)
                } else {
                    val dest=InetAddress.getByName("1.1.1.1")
                    val sock=DatagramSocket(); protect(sock); sock.soTimeout=2500
                    val dns=packet.copyOfRange(dnsOff,n)
                    sock.send(DatagramPacket(dns,dns.size,dest,53))
                    val answer=ByteArray(4096); val dp=DatagramPacket(answer,answer.size); sock.receive(dp); sock.close()
                    val payload=dp.data.copyOf(dp.length)
                    val out=ByteArray(ihl+8+payload.size)
                    System.arraycopy(packet,0,out,0,ihl+8)
                    out[12]=packet[16];out[13]=packet[17];out[14]=packet[18];out[15]=packet[19]
                    out[16]=packet[12];out[17]=packet[13];out[18]=packet[14];out[19]=packet[15]
                    out[2]=((out.size shr 8) and 255).toByte();out[3]=(out.size and 255).toByte()
                    out[10]=0;out[11]=0; put16(out,10,ipChecksum(out,ihl))
                    out[udp]=packet[udp+2];out[udp+1]=packet[udp+3];out[udp+2]=packet[udp];out[udp+3]=packet[udp+1]
                    put16(out,udp+4,8+payload.size);out[udp+6]=0;out[udp+7]=0
                    System.arraycopy(payload,0,out,udp+8,payload.size)
                    put16(out,udp+6,udpChecksum(out,ihl,8+payload.size));output.write(out);output.flush()
                }
            } catch(_:Exception){ /* dropped DNS query will be retried by Android */ }
        }
    }
    private fun parseName(b:ByteArray,start:Int):String? { try { var p=start; val parts=ArrayList<String>(); var steps=0
        while(p<b.size && steps++<128){ val l=b[p++].toInt() and 255; if(l==0) return parts.joinToString(".")
            if((l and 0xc0)!=0 || l>63 || p+l>b.size) return null
            parts.add(String(b,p,l,Charsets.US_ASCII));p+=l
        } } catch(_:Exception){}; return null }
    private fun u16(b:ByteArray,p:Int)=((b[p].toInt() and 255) shl 8) or (b[p+1].toInt() and 255)
    private fun put16(b:ByteArray,p:Int,v:Int){b[p]=(v shr 8).toByte();b[p+1]=v.toByte()}
    private fun ipChecksum(b:ByteArray,len:Int):Int { var s=0;var i=0;while(i<len){s+=u16(b,i);i+=2};while(s ushr 16!=0)s=(s and 65535)+(s ushr 16);return s.inv() and 65535 }
    private fun udpChecksum(b:ByteArray,ip:Int,len:Int):Int { var s=0
        for(i in 12..18 step 2)s+=u16(b,i)
        s+=17+len;var i=ip
        while(i<ip+len){s+=((b[i].toInt() and 255) shl 8) or (if(i+1<ip+len) b[i+1].toInt() and 255 else 0);i+=2}
        while(s ushr 16!=0)s=(s and 65535)+(s ushr 16);return (s.inv() and 65535).let{if(it==0) 0xffff else it}
    }
    override fun onDestroy(){ active.set(false);running=false;try{tun?.close()}catch(_:Exception){};try{unregisterReceiver(reload)}catch(_:Exception){};stopForeground(true);super.onDestroy() }
}

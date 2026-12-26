package com.focusmood.app.control

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import kotlin.concurrent.thread

/**
 * Porn-site block: হালকা VPN যেটা শুধু DNS প্রশ্ন দেখে।
 * Blocklist-এর domain হলে NXDOMAIN (site খুলবে না), বাকি সব 1.1.1.1-এ পাঠায়।
 * সৎ সীমা: browser-এর নিজের DNS-over-HTTPS (DoH) চালু থাকলে এটা ফাঁকি দিতে পারে;
 * তালিকা সম্পূর্ণ নয়, keyword + জানা domain মিলিয়ে আংশিক block।
 */
class DnsVpnService : VpnService() {

    @Volatile private var running = false
    private var tun: ParcelFileDescriptor? = null

    companion object {
        private val BLOCK_KEYWORDS = listOf(
            "porn", "xvideos", "xnxx", "xhamster", "redtube", "youporn", "brazzers",
            "hentai", "rule34", "spankbang", "chaturbate", "stripchat", "livejasmin",
            "eporner", "tube8", "sexvid", "adultfriend", "onlyfans", "fansly",
            "cam4", "myfreecams", "bongacams", "nhentai", "hitomi", "fakku",
            "xxx", "pornhub", "youjizz", "beeg", "tnaflix", "drtuber", "nuvid"
        )
        fun isBlocked(domain: String): Boolean {
            val d = domain.lowercase()
            return BLOCK_KEYWORDS.any { d.contains(it) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { stopVpn(); return START_NOT_STICKY }
        if (running) return START_STICKY
        tun = Builder()
            .setSession("Focus Mood Filter")
            .addAddress("10.8.0.2", 32)
            .addDnsServer("10.8.0.1")
            .addRoute("10.8.0.1", 32)
            .establish() ?: return START_NOT_STICKY
        running = true
        thread { loop() }
        return START_STICKY
    }

    private fun stopVpn() {
        running = false
        try { tun?.close() } catch (e: Exception) { }
        tun = null
        stopSelf()
    }

    override fun onDestroy() { stopVpn(); super.onDestroy() }
    override fun onRevoke() { stopVpn(); super.onRevoke() }

    private fun loop() {
        val input = FileInputStream(tun!!.fileDescriptor)
        val output = FileOutputStream(tun!!.fileDescriptor)
        val buf = ByteArray(32767)
        while (running) {
            val len = try { input.read(buf) } catch (e: Exception) { break }
            if (len <= 0) continue
            val packet = buf.copyOf(len)
            thread { handle(packet, output) }
        }
    }

    /** IPv4/UDP DNS packet হলে উত্তর বানিয়ে ফেরত লেখে। */
    private fun handle(packet: ByteArray, output: FileOutputStream) {
        try {
            if (packet.size < 28) return
            val version = (packet[0].toInt() shr 4) and 0xF
            if (version != 4) return
            val ihl = (packet[0].toInt() and 0xF) * 4
            if (packet[9].toInt() != 17) return // UDP নয়
            val srcPort = u16(packet, ihl)
            val dstPort = u16(packet, ihl + 2)
            if (dstPort != 53) return
            val dns = packet.copyOfRange(ihl + 8, packet.size)
            val domain = parseQName(dns) ?: return

            val answer: ByteArray = if (isBlocked(domain)) {
                nxDomain(dns)
            } else {
                forward(dns) ?: return
            }
            val resp = buildPacket(packet, ihl, dstPort, srcPort, answer)
            synchronized(output) { output.write(resp) }
        } catch (e: Exception) { }
    }

    private fun forward(dns: ByteArray): ByteArray? {
        val socket = DatagramSocket()
        protect(socket) // VPN-এর ভেতর দিয়ে ঘুরবে না
        socket.soTimeout = 5000
        socket.send(DatagramPacket(dns, dns.size, InetAddress.getByName("1.1.1.1"), 53))
        val buf = ByteArray(4096)
        val pkt = DatagramPacket(buf, buf.size)
        socket.receive(pkt)
        socket.close()
        return buf.copyOf(pkt.length)
    }

    private fun parseQName(dns: ByteArray): String? {
        if (dns.size < 13) return null
        var i = 12
        val sb = StringBuilder()
        while (i < dns.size) {
            val n = dns[i].toInt() and 0xFF
            if (n == 0) break
            if (i + 1 + n > dns.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(dns, i + 1, n, Charsets.US_ASCII))
            i += 1 + n
        }
        return sb.toString()
    }

    private fun nxDomain(dns: ByteArray): ByteArray {
        val r = dns.copyOf()
        r[2] = 0x81.toByte(); r[3] = 0x83.toByte() // response + NXDOMAIN
        r[6] = 0; r[7] = 0; r[8] = 0; r[9] = 0; r[10] = 0; r[11] = 0
        return r
    }

    private fun buildPacket(orig: ByteArray, ihl: Int, srcPort: Int, dstPort: Int,
                            payload: ByteArray): ByteArray {
        val total = ihl + 8 + payload.size
        val p = ByteArray(total)
        System.arraycopy(orig, 0, p, 0, ihl)
        // src/dst IP বদল
        System.arraycopy(orig, 16, p, 12, 4)
        System.arraycopy(orig, 12, p, 16, 4)
        p[2] = (total shr 8).toByte(); p[3] = total.toByte()
        p[10] = 0; p[11] = 0
        val csum = checksum(p, 0, ihl)
        p[10] = (csum shr 8).toByte(); p[11] = csum.toByte()
        p[ihl] = (srcPort shr 8).toByte(); p[ihl + 1] = srcPort.toByte()
        p[ihl + 2] = (dstPort shr 8).toByte(); p[ihl + 3] = dstPort.toByte()
        val udpLen = 8 + payload.size
        p[ihl + 4] = (udpLen shr 8).toByte(); p[ihl + 5] = udpLen.toByte()
        p[ihl + 6] = 0; p[ihl + 7] = 0 // UDP checksum 0 = IPv4-এ বৈধ
        System.arraycopy(payload, 0, p, ihl + 8, payload.size)
        return p
    }

    private fun u16(b: ByteArray, off: Int) =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    private fun checksum(b: ByteArray, off: Int, len: Int): Int {
        var sum = 0L
        var i = off
        while (i < off + len - 1) { sum += u16(b, i).toLong(); i += 2 }
        if (len % 2 == 1) sum += (b[off + len - 1].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }
}

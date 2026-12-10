package com.archivpn.app.tunnel

import android.content.Context
import com.archivpn.app.data.Profile
import com.archivpn.app.data.Protocol
import com.jcraft.jsch.ChannelDirectTCPIP
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.PushbackInputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Transport -> [proxy HTTP éventuel] -> [TLS/SNI éventuel] -> [payload] -> SSH -> SOCKS5 local (direct-tcpip).
 *  - SSH_PAYLOAD : TCP direct vers host:port, payload optionnel
 *  - HTTP_PAYLOAD: connexion au proxy distant (proxyHost:proxyPort), payload ([host_port]=host:port SSH)
 *  - SNI_TLS     : TLS avec SNI personnalisé (certificat non vérifié : domaines "fronting"), puis SSH
 *  - DNS_TUNNEL  : lance dnstt-client (libdnstt.so) -> 127.0.0.1:7000, SSH par-dessus
 */
class SshTunnel(private val ctx: Context, private val p: Profile) : Tunnel {
    private var session: Session? = null
    private var server: SocksServer? = null
    private var dnstt: Process? = null
    private var tin: InputStream? = null
    private var tout: OutputStream? = null

    override fun start() {
        if (p.protocol == Protocol.DNS_TUNNEL) startDnstt()
        val sock = openTransport()
        val jsch = JSch()
        val s = jsch.getSession(p.user, p.host.ifBlank { "localhost" }, p.port)
        s.setPassword(p.pass)
        s.setConfig("StrictHostKeyChecking", "no")   // voir README : épingler l'empreinte en production
        s.setConfig("PreferredAuthentications", "password,keyboard-interactive")
        s.setSocketFactory(object : com.jcraft.jsch.SocketFactory {
            override fun createSocket(h: String?, port: Int): Socket = sock
            override fun getInputStream(so: Socket?): InputStream = tin!!
            override fun getOutputStream(so: Socket?): OutputStream = tout!!
        })
        s.setServerAliveInterval(15000)
        s.connect(20000)
        session = s
        server = SocksServer("127.0.0.1", Tunnel.SOCKS_PORT) { h, port ->
            val ch = s.openChannel("direct-tcpip") as ChannelDirectTCPIP
            ch.setHost(h); ch.setPort(port); ch.setOrgIPAddress("127.0.0.1"); ch.setOrgPort(0)
            val i = ch.inputStream; val o = ch.outputStream
            ch.connect(10000)
            Conn(i, o) { ch.disconnect() }
        }.also { it.start() }
    }

    private fun startDnstt() {
        val bin = ctx.applicationInfo.nativeLibraryDir + "/libdnstt.so"
        require(java.io.File(bin).exists()) { "libdnstt.so absent (voir README / workflow)" }
        val r = p.dnsResolver.trim().ifBlank { "8.8.8.8:53" }
        val mode = when {
            r.startsWith("https://") -> listOf("-doh", r)
            r.endsWith(":853") -> listOf("-dot", r)
            else -> listOf("-udp", if (r.contains(":")) r else "$r:53")
        }
        val cmd = listOf(bin) + mode + listOf("-pubkey", p.dnsPubKey.trim(), p.dnsDomain.trim(), "127.0.0.1:$DNSTT_PORT")
        dnstt = ProcessBuilder(cmd).redirectErrorStream(true).start()
        check(Tunnel.waitPort(DNSTT_PORT)) { "dnstt-client n'a pas démarré" }
    }

    private fun openTransport(): Socket {
        val (h, port) = when {
            p.protocol == Protocol.DNS_TUNNEL -> "127.0.0.1" to DNSTT_PORT
            p.proxyHost.isNotBlank() -> p.proxyHost to p.proxyPort
            else -> p.host to p.port
        }
        var s = Socket()
        s.tcpNoDelay = true
        s.connect(InetSocketAddress(h, port), 15000)
        if (p.protocol == Protocol.SNI_TLS) {
            val trustAll = object : X509TrustManager {
                override fun checkClientTrusted(c: Array<X509Certificate>?, a: String?) {}
                override fun checkServerTrusted(c: Array<X509Certificate>?, a: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            val sc = SSLContext.getInstance("TLS"); sc.init(null, arrayOf<TrustManager>(trustAll), null)
            val sni = p.sni.ifBlank { p.host }
            val ssl = sc.socketFactory.createSocket(s, sni, port, true) as SSLSocket   // SNI = sni
            ssl.startHandshake()
            s = ssl
        }
        val pin = PushbackInputStream(s.getInputStream(), 16384)
        val out = s.getOutputStream()
        if (p.payload.isNotBlank()) {
            out.write(Payload.build(p.payload, p.host, p.port).toByteArray(Charsets.ISO_8859_1)); out.flush()
            s.soTimeout = 10000
            val buf = ByteArray(8192)
            val n = pin.read(buf)
            if (n > 0) {
                if (String(buf, 0, minOf(n, 5)) == "HTTP/") {
                    // consomme la réponse HTTP jusqu'à \r\n\r\n ; le reste appartient à SSH
                    val acc = ByteArrayOutputStream(); acc.write(buf, 0, n)
                    var data = acc.toByteArray(); var end = indexOfEnd(data)
                    while (end < 0) {
                        val m = pin.read(buf); if (m < 0) throw java.io.IOException("Réponse proxy incomplète")
                        acc.write(buf, 0, m); data = acc.toByteArray(); end = indexOfEnd(data)
                    }
                    val status = String(data, 0, data.indexOf('\n'.code.toByte()).coerceAtLeast(0)).trim()
                    if (!status.contains(" 200") && !status.contains(" 101"))
                        throw java.io.IOException("Proxy: $status")
                    if (end < data.size) pin.unread(data, end, data.size - end)
                } else pin.unread(buf, 0, n)   // bannière SSH directe
            }
            s.soTimeout = 0
        }
        tin = pin; tout = out
        return s
    }

    private fun indexOfEnd(d: ByteArray): Int {
        for (i in 0..d.size - 4)
            if (d[i] == 13.toByte() && d[i + 1] == 10.toByte() && d[i + 2] == 13.toByte() && d[i + 3] == 10.toByte()) return i + 4
        return -1
    }

    override fun stop() {
        runCatching { server?.stop() }; runCatching { session?.disconnect() }; runCatching { dnstt?.destroy() }
        server = null; session = null; dnstt = null
    }

    companion object { const val DNSTT_PORT = 7000 }
}

package io.github.hanryu27.openiptv.core.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LocalNetworkTest {
    @Test
    fun `private and link-local IPs are local`() {
        listOf(
            "10.0.2.2",
            "172.16.0.1",
            "172.31.255.254",
            "192.168.1.20",
            "169.254.10.1",
            "fd12:3456::1",
            "[fe80::1]",
        ).forEach { assertTrue(LocalNetwork.isLocalHost(it), it) }
    }

    @Test
    fun `public IPs, loopback and localhost are not local`() {
        listOf("8.8.8.8", "172.32.0.1", "172.15.0.1", "192.169.0.1", "127.0.0.1", "::1", "localhost", "2001:db8::1")
            .forEach { assertFalse(LocalNetwork.isLocalHost(it), it) }
    }

    @Test
    fun `names that only exist on a local network are local`() {
        listOf("nas", "tvheadend.local", "router.lan", "box.home.arpa", "NAS.LOCAL.")
            .forEach { assertTrue(LocalNetwork.isLocalHost(it), it) }
        listOf("example.com", "iptv.example.org", "local.example.com")
            .forEach { assertFalse(LocalNetwork.isLocalHost(it), it) }
    }

    @Test
    fun `isLocalIp only accepts IPs written as is`() {
        assertTrue(LocalNetwork.isLocalIp("192.168.1.20"))
        assertTrue(LocalNetwork.isLocalIp("[fd00::1]"))
        assertFalse(LocalNetwork.isLocalIp("nas"))
        assertFalse(LocalNetwork.isLocalIp("tvheadend.local"))
        assertFalse(LocalNetwork.isLocalIp("8.8.8.8"))
    }

    @Test
    fun `urls are local only for network schemes with a local host`() {
        assertTrue(LocalNetwork.isLocalUrl("http://192.168.1.20:9981/playlist"))
        assertTrue(LocalNetwork.isLocalUrl("rtsp://camera.local/stream"))
        assertTrue(LocalNetwork.isLocalUrl(" http://nas:8080/list.m3u "))
        assertFalse(LocalNetwork.isLocalUrl("https://example.com/list.m3u"))
        assertFalse(LocalNetwork.isLocalUrl("content://com.android.providers.downloads/document/1"))
        assertFalse(LocalNetwork.isLocalUrl(""))
        assertFalse(LocalNetwork.isLocalUrl("not a url"))
    }
}

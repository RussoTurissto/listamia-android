package com.listamia.app.sync

import java.nio.ByteBuffer
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Test

class LanPairingTest {
    private val pin = "ab".repeat(32)
    private val token = "_".repeat(43)

    @Test fun acceptsPairingCodesForPrivateAddresses() {
        for (host in listOf("192.168.1.33", "10.0.0.2", "172.31.0.2")) {
            assertNotNull(LanPairing.parse(" listamia-lan-v2|$host|38441|$pin|$token\n"))
        }
    }

    @Test fun rejectsPublicAddressesAndMalformedCredentials() {
        val invalid = listOf(
            "listamia-lan-v2|8.8.8.8|38441|$pin|$token",
            "listamia-lan-v2|127.0.0.1|38441|$pin|$token",
            "listamia-lan-v2|192.168.1.033|38441|$pin|$token",
            "listamia-lan-v2|192.168.1.33|65536|$pin|$token",
            "listamia-lan-v2|192.168.1.33|38441|$pin|$token|extra",
            "listamia-lan-v2|192.168.1.33|38441|$pin|short",
            "listamia-lan-v1|192.168.1.33|38441|$pin|$token",
        )
        for (code in invalid) {
            assertThrows(IllegalArgumentException::class.java) { LanPairing.parse(code) }
        }
    }

    @Test fun qrAndManualCodeDescribeTheSameConnection() {
        val fingerprint = ByteArray(32) { -85 }
        val secret = ByteArray(32) { 17 }
        val bytes = ByteBuffer.allocate(70).put(byteArrayOf(-64, -88, 1, 33)).putShort(38443.toShort())
            .put(fingerprint).put(secret).array()
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val fromQr = LanPairing.parse("L2." + encoder.encodeToString(bytes))
        assertEquals("listamia-lan-v2|192.168.1.33|38443|$pin|${encoder.encodeToString(secret)}", fromQr.encode())
    }
}

package com.delamcode.datatransfer

import android.net.wifi.SoftApConfiguration
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun wifiSecurityTypeUsesSAEForWpa3OnlyNetworks() {
        assertEquals(
            "SAE",
            wifiSecurityTypeToQrType(SoftApConfiguration.SECURITY_TYPE_WPA3_SAE)
        )
    }

    @Test
    fun wifiSecurityTypeUsesWpaForWpa2AndTransitionNetworks() {
        assertEquals(
            "WPA",
            wifiSecurityTypeToQrType(SoftApConfiguration.SECURITY_TYPE_WPA2_PSK)
        )
        assertEquals(
            "WPA",
            wifiSecurityTypeToQrType(SoftApConfiguration.SECURITY_TYPE_WPA3_SAE_TRANSITION)
        )
    }
}
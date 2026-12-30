package com.sixtyfourtv.cloudstream.runtime

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VavooRegionPolicyTest {
    @Test
    fun matchesOnlyTheDoGiorVavooPluginClass() {
        assertTrue(VavooRegionPolicy.isVavooPlugin("it.dogior.hadEnough.VavooPlugin"))
        assertTrue(VavooRegionPolicy.isVavooPlugin(" IT.DOGIOR.HADENOUGH.VAVOOPLUGIN "))
        assertFalse(VavooRegionPolicy.isVavooPlugin("com.example.OtherPlugin"))
        assertFalse(VavooRegionPolicy.isVavooPlugin("it.dogior.hadEnough.OtherPlugin"))
    }
}

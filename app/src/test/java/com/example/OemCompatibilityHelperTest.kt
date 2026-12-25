package com.example

import com.example.util.OemCompatibilityHelper
import org.junit.Assert.assertTrue
import org.junit.Test

class OemCompatibilityHelperTest {

    @Test
    fun `provides tailored battery guidance for all target Android OEMs`() {
        assertTrue(OemCompatibilityHelper.guidanceForManufacturer("Samsung").contains("One UI"))
        assertTrue(OemCompatibilityHelper.guidanceForManufacturer("Xiaomi").contains("MIUI"))
        assertTrue(OemCompatibilityHelper.guidanceForManufacturer("Redmi").contains("HyperOS"))
        assertTrue(OemCompatibilityHelper.guidanceForManufacturer("Realme").contains("Realme UI"))
        assertTrue(OemCompatibilityHelper.guidanceForManufacturer("Oppo").contains("ColorOS"))
        assertTrue(OemCompatibilityHelper.guidanceForManufacturer("OnePlus").contains("OxygenOS"))
        assertTrue(OemCompatibilityHelper.guidanceForManufacturer("Vivo").contains("Funtouch"))
        assertTrue(OemCompatibilityHelper.guidanceForManufacturer("Infinix").contains("XOS"))
        assertTrue(OemCompatibilityHelper.guidanceForManufacturer("Tecno").contains("HiOS"))
        assertTrue(OemCompatibilityHelper.guidanceForManufacturer("Google").contains("Pixel"))
        assertTrue(OemCompatibilityHelper.guidanceForManufacturer("Motorola").contains("Motorola"))
        assertTrue(OemCompatibilityHelper.guidanceForManufacturer("Nokia").contains("Nokia"))
    }
}

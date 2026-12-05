package com.kingzcheung.xime.integration

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class InputMethodIntegrationTest {

    private lateinit var context: android.content.Context

    @Before
    fun setup() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
    }

    @After
    fun tearDown() {
    }

    @Test
    fun testRimeDirectorySetup() {
        val userDataDir = File(context.filesDir, "rime_user")
        val sharedDataDir = File(context.filesDir, "rime_shared")

        assertNotNull(userDataDir)
        assertNotNull(sharedDataDir)
    }
}

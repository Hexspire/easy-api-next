package com.itangcent.easyapi.channel.docs

import com.itangcent.easyapi.channel.spi.ChannelRegistry
import com.itangcent.easyapi.testFramework.EasyApiLightCodeInsightFixtureTestCase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue

class DocsChannelRegistrationTest : EasyApiLightCodeInsightFixtureTestCase() {

    fun testDocsChannelIsRegisteredViaPluginXml() {
        val channel = ChannelRegistry.getInstance(project).getChannel("docs")
        assertNotNull(channel)
        assertEquals("docs", channel?.id)
        assertEquals("Docs", channel?.displayName)
        assertTrue(channel!!.supportsGrpc)
        assertTrue(channel.exposeAsAction)
        assertEquals(DocsSettings::class, channel.settingsType)
        assertTrue(ChannelRegistry.getInstance(project).isEnabled(channel))
    }

    fun testPublishActionIdIsStable() {
        assertEquals(
            "com.itangcent.idea.easy_api.actions.PublishDocsAction",
            PublishDocsAction.ACTION_ID,
        )
    }
}

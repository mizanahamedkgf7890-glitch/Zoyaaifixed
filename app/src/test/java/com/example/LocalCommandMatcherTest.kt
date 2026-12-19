package com.example

import com.example.actions.LocalCommandMatcher
import com.example.actions.LocalIntentMatch
import com.example.model.ContactCandidate
import com.example.model.MediaControlAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalCommandMatcherTest {

    @Test
    fun `wake phrases are recognized`() {
        assertTrue(LocalCommandMatcher.isWakePhrasePresent("Hello Zoya"))
        assertTrue(LocalCommandMatcher.isWakePhrasePresent("Hey Zoya, kaise ho"))
        assertTrue(LocalCommandMatcher.isWakePhrasePresent("Zoya Zoya"))
    }

    @Test
    fun `standalone hello zoya triggers wake greeting`() {
        assertEquals(LocalIntentMatch.WakeGreeting, LocalCommandMatcher.matchDirectCommand("Hello Zoya"))
        assertEquals(LocalIntentMatch.WakeGreeting, LocalCommandMatcher.matchDirectCommand("Hey Zoya!"))
    }

    @Test
    fun `app launch commands in hinglish and english match exact targets`() {
        assertEquals(
            LocalIntentMatch.OpenApp("youtube"),
            LocalCommandMatcher.matchDirectCommand("Zoya, YouTube kholo")
        )
        assertEquals(
            LocalIntentMatch.OpenApp("chrome"),
            LocalCommandMatcher.matchDirectCommand("Zoya, Chrome kholo")
        )
        assertEquals(
            LocalIntentMatch.OpenApp("gmail"),
            LocalCommandMatcher.matchDirectCommand("Zoya, Gmail kholo")
        )
        assertEquals(
            LocalIntentMatch.OpenApp("whatsapp"),
            LocalCommandMatcher.matchDirectCommand("Zoya, WhatsApp kholo")
        )
        assertEquals(
            LocalIntentMatch.OpenApp("settings"),
            LocalCommandMatcher.matchDirectCommand("Open Settings")
        )
    }

    @Test
    fun `music search and media controls match accurately`() {
        val play = LocalCommandMatcher.matchDirectCommand("Zoya, Arijit Singh ka gana chalao")
        assertTrue(play is LocalIntentMatch.PlayMusic)
        assertEquals("Arijit Singh", (play as LocalIntentMatch.PlayMusic).query)

        val ytSearch = LocalCommandMatcher.matchDirectCommand("Search for Arijit Singh songs on YouTube")
        assertEquals(LocalIntentMatch.PlayMusic("Arijit Singh", "youtube"), ytSearch)

        assertEquals(
            LocalIntentMatch.ControlMusic(MediaControlAction.PAUSE),
            LocalCommandMatcher.matchDirectCommand("Gaana pause karo")
        )
        assertEquals(
            LocalIntentMatch.ControlMusic(MediaControlAction.RESUME),
            LocalCommandMatcher.matchDirectCommand("Music resume karo")
        )
    }

    @Test
    fun `call and sms commands extract contact names and messages`() {
        assertEquals(
            LocalIntentMatch.CallContact("Abbu"),
            LocalCommandMatcher.matchDirectCommand("Zoya, Abbu ko call kar do.")
        )
        assertEquals(
            LocalIntentMatch.CallContact("Ammi"),
            LocalCommandMatcher.matchDirectCommand("Call Ammi")
        )

        assertEquals(
            LocalIntentMatch.SendSms("Nehal Bhai", "Hello"),
            LocalCommandMatcher.matchDirectCommand("Zoya, Nehal Bhai ko message kar do: Hello.")
        )
        assertEquals(
            LocalIntentMatch.SendSms("Sara", "Main 10 minute mein aa raha hoon"),
            LocalCommandMatcher.matchDirectCommand("Send message to Sara: Main 10 minute mein aa raha hoon")
        )
    }

    @Test
    fun `confirmation and contact disambiguation helpers match natural responses`() {
        assertEquals(true, LocalCommandMatcher.matchConfirmation("Haan kar do"))
        assertEquals(true, LocalCommandMatcher.matchConfirmation("Yes"))
        assertEquals(false, LocalCommandMatcher.matchConfirmation("Cancel"))
        assertEquals(false, LocalCommandMatcher.matchConfirmation("Nahi mat karo"))
        assertNull(LocalCommandMatcher.matchConfirmation("Maybe later"))

        val candidates = listOf(
            ContactCandidate(name = "Abbu Home", phoneNumber = "+919800000001", typeLabel = "Home"),
            ContactCandidate(name = "Abbu Office", phoneNumber = "+919800000002", typeLabel = "Work")
        )
        assertEquals(1, LocalCommandMatcher.matchContactChoiceIndex("second", candidates))
        assertEquals(0, LocalCommandMatcher.matchContactChoiceIndex("Abbu Home", candidates))
        assertFalse(LocalCommandMatcher.matchContactChoiceIndex("third", candidates) != null)
    }

    @Test
    fun `sweet caring hindi conversational replies and punctuated music queries match`() {
        assertEquals(
            LocalIntentMatch.QuickReply("अच्छा! फिर आज इतना खाली समय कैसे मिल गया?", expectsFollowUpMic = true),
            LocalCommandMatcher.matchDirectCommand("Kuch nahi.")
        )
        assertEquals(
            LocalIntentMatch.QuickReply("मैं तो यहीं हूँ Rehan Boss, आपकी बातें सुनने और मदद करने के लिए तैयार!", expectsFollowUpMic = true),
            LocalCommandMatcher.matchDirectCommand("Zoya tum kya kar rahi ho?")
        )
        assertEquals(
            LocalIntentMatch.QuickReply(
                "अरे Rehan Boss, क्या हुआ? आज कुछ परेशानी हुई है क्या? बताना चाहोगे?",
                expectsFollowUpMic = true,
                isCaringMood = true
            ),
            LocalCommandMatcher.matchDirectCommand("Aaj mera mood achha nahi hai.")
        )
        assertEquals(
            LocalIntentMatch.QuickReply("अरे वाह! आज गाने सुनने का मन है? कौन-सा गाना चलाऊँ?", expectsFollowUpMic = true),
            LocalCommandMatcher.matchDirectCommand("Zoya ek gana sunao.")
        )
        val punctuatedMusic = LocalCommandMatcher.matchDirectCommand("Zoya, Arijit Singh ka gana chalao.")
        assertEquals(LocalIntentMatch.PlayMusic("Arijit Singh", null), punctuatedMusic)
    }
}

package pl.zpi.seniorassistant.core.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.MatrixCursor
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsMessage
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import pl.zpi.seniorassistant.feature.start.TestContext

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MessageNotificationsTest {

    private val ctx = TestContext(ApplicationProvider.getApplicationContext())

    @After
    fun tearDown() {
        unmockkAll()
    }

    private fun notifications(): List<Notification> {
        val manager = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return shadowOf(manager).allNotifications
    }

    private fun Notification.title() = extras.getCharSequence(Notification.EXTRA_TITLE).toString()
    private fun Notification.text() = extras.getCharSequence(Notification.EXTRA_TEXT).toString()

    private fun contactNamed(name: String) {
        ctx.granted += Manifest.permission.READ_CONTACTS
        val cursor = MatrixCursor(arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME)).apply { addRow(arrayOf(name)) }
        every { ctx.resolver.query(any(), any(), any(), any(), any()) } returns cursor
    }

    @Test
    fun getContactName_withoutPermission_returnsNullWithoutQuerying() {
        assertNull(MessageNotifier.getContactName(ctx, "500100200"))
        verify(exactly = 0) { ctx.resolver.query(any(), any(), any(), any(), any()) }
    }

    @Test
    fun getContactName_findsNameInContacts() {
        contactNamed("Anna Nowak")

        assertEquals("Anna Nowak", MessageNotifier.getContactName(ctx, "500100200"))
    }

    @Test
    fun getContactName_unknownNumber_returnsNull() {
        ctx.granted += Manifest.permission.READ_CONTACTS
        every { ctx.resolver.query(any(), any(), any(), any(), any()) } returns
            MatrixCursor(arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME))

        assertNull(MessageNotifier.getContactName(ctx, "500100200"))
    }

    @Test
    fun getContactName_providerError_returnsNull() {
        ctx.granted += Manifest.permission.READ_CONTACTS
        every { ctx.resolver.query(any(), any(), any(), any(), any()) } throws SecurityException()

        assertNull(MessageNotifier.getContactName(ctx, "500100200"))
    }

    @Test
    fun notification_showsContactNameAndMessage() {
        contactNamed("Anna Nowak")

        MessageNotifier.showMessageNotification(ctx, "500100200", "Dzień dobry")

        val notification = notifications().single()
        assertEquals("Nowa wiadomość: Anna Nowak", notification.title())
        assertEquals("Dzień dobry", notification.text())
    }

    @Test
    fun notification_unknownSender_showsNumber() {
        MessageNotifier.showMessageNotification(ctx, "500100200", "Dzień dobry")

        assertEquals("Nowa wiadomość: 500100200", notifications().single().title())
    }

    @Test
    fun notificationClick_opensConversationWithSender() {
        MessageNotifier.showMessageNotification(ctx, "500100200", "Dzień dobry")

        val opened = shadowOf(notifications().single().contentIntent).savedIntent
        assertEquals("500100200", opened.getStringExtra("EXTRA_SMS_NUMBER"))
    }

    @Test
    fun messagesFromTheSameSender_replaceOneNotification() {
        MessageNotifier.showMessageNotification(ctx, "500100200", "Pierwsza")
        MessageNotifier.showMessageNotification(ctx, "500100200", "Druga")
        MessageNotifier.showMessageNotification(ctx, "600700800", "Od kogoś innego")

        assertEquals(2, notifications().size)
    }

    @Test
    fun saveSentSms_storesItAsReadOutgoingMessage() {
        SmsNotificationRouter.saveSentSmsToSystemDb(ctx, "500100200", "Wysłana")

        verify(exactly = 1) {
            ctx.resolver.insert(Telephony.Sms.CONTENT_URI, match<ContentValues> {
                it.getAsString(Telephony.Sms.ADDRESS) == "500100200" &&
                    it.getAsString(Telephony.Sms.BODY) == "Wysłana" &&
                    it.getAsInteger(Telephony.Sms.READ) == 1 &&
                    it.getAsInteger(Telephony.Sms.TYPE) == Telephony.Sms.MESSAGE_TYPE_SENT
            })
        }
    }

    @Test
    fun saveSentSms_providerError_doesNotCrash() {
        every { ctx.resolver.insert(any(), any()) } throws SecurityException()

        SmsNotificationRouter.saveSentSmsToSystemDb(ctx, "500100200", "Wysłana")
    }

    private fun defaultSmsApp(isDefault: Boolean) {
        ctx.roleManager = mockk<RoleManager> { every { isRoleHeld(RoleManager.ROLE_SMS) } returns isDefault }
    }

    private fun incoming(vararg parts: Pair<String, String>) {
        val messages = parts.map { (from, body) ->
            mockk<SmsMessage> {
                every { displayOriginatingAddress } returns from
                every { displayMessageBody } returns body
            }
        }.toTypedArray()
        mockkStatic(Telephony.Sms.Intents::class)
        every { Telephony.Sms.Intents.getMessagesFromIntent(any()) } returns messages
    }

    private fun receive(action: String) {
        IncomingSmsReceiver().onReceive(ctx, Intent(action))
    }

    @Test
    fun incomingSms_asDefaultApp_isSavedAndNotified() {
        defaultSmsApp(true)
        incoming("+48500100200" to "Cześć babciu")

        receive(Telephony.Sms.Intents.SMS_DELIVER_ACTION)

        verify(exactly = 1) {
            ctx.resolver.insert(Telephony.Sms.CONTENT_URI, match<ContentValues> {
                it.getAsString(Telephony.Sms.ADDRESS) == "+48500100200" &&
                    it.getAsString(Telephony.Sms.BODY) == "Cześć babciu" &&
                    it.getAsInteger(Telephony.Sms.READ) == 0 &&
                    it.getAsInteger(Telephony.Sms.TYPE) == Telephony.Sms.MESSAGE_TYPE_INBOX
            })
        }
        assertEquals("Cześć babciu", notifications().single().text())
    }

    @Test
    fun incomingSms_inSeveralParts_isJoinedIntoOneMessage() {
        defaultSmsApp(true)
        incoming("+48500100200" to "Długa wiadomość, ", "+48500100200" to "część druga")

        receive(Telephony.Sms.Intents.SMS_DELIVER_ACTION)

        assertEquals("Długa wiadomość, część druga", notifications().single().text())
    }

    @Test
    fun incomingSms_notDefaultApp_usesReceivedBroadcast() {
        defaultSmsApp(false)
        incoming("+48500100200" to "Cześć")

        receive(Telephony.Sms.Intents.SMS_RECEIVED_ACTION)

        assertEquals(1, notifications().size)
    }

    @Test
    fun incomingSms_asDefaultApp_ignoresDuplicateReceivedBroadcast() {
        defaultSmsApp(true)
        incoming("+48500100200" to "Cześć")

        receive(Telephony.Sms.Intents.SMS_RECEIVED_ACTION)

        assertTrue(notifications().isEmpty())
        verify(exactly = 0) { ctx.resolver.insert(any(), any()) }
    }

    @Test
    fun incomingSms_notDefaultApp_ignoresDeliverBroadcast() {
        defaultSmsApp(false)
        incoming("+48500100200" to "Cześć")

        receive(Telephony.Sms.Intents.SMS_DELIVER_ACTION)

        assertTrue(notifications().isEmpty())
    }

    @Test
    fun otherBroadcast_isIgnored() {
        defaultSmsApp(true)
        incoming("+48500100200" to "Cześć")

        receive(Intent.ACTION_BOOT_COMPLETED)

        assertTrue(notifications().isEmpty())
    }

    @Test
    fun broadcastWithoutMessages_isIgnored() {
        defaultSmsApp(true)
        mockkStatic(Telephony.Sms.Intents::class)
        every { Telephony.Sms.Intents.getMessagesFromIntent(any()) } returns emptyArray()

        receive(Telephony.Sms.Intents.SMS_DELIVER_ACTION)

        assertTrue(notifications().isEmpty())
    }
}

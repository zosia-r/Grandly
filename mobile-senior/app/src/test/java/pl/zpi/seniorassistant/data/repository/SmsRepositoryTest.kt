package pl.zpi.seniorassistant.data.repository

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.database.ContentObserver
import android.database.MatrixCursor
import android.provider.Telephony
import android.telephony.SmsManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SmsRepositoryTest {

    private lateinit var mockContext: Context
    private lateinit var mockResolver: ContentResolver
    private lateinit var repository: SmsRepository

    @Before
    fun setUp() {
        mockContext = mockk(relaxed = true)
        mockResolver = mockk(relaxed = true)
        every { mockContext.contentResolver } returns mockResolver
        repository = SmsRepository(mockContext, mockk(relaxed = true))
    }

    @Test
    fun getRecentSmsSenders_returnsUniqueSendersUpToLimit() = runTest {
        val cursor = MatrixCursor(arrayOf(Telephony.Sms.ADDRESS))
        cursor.addRow(arrayOf<Any?>("500100200"))
        cursor.addRow(arrayOf<Any?>("600700800"))
        cursor.addRow(arrayOf<Any?>("500100200"))
        cursor.addRow(arrayOf<Any?>(""))
        cursor.addRow(arrayOf<Any?>("700800900"))

        every {
            mockResolver.query(
                Telephony.Sms.CONTENT_URI,
                arrayOf(Telephony.Sms.ADDRESS),
                null,
                null,
                "${Telephony.Sms.DATE} DESC LIMIT 50"
            )
        } returns cursor

        val senders = repository.getRecentSmsSenders()

        assertEquals(3, senders.size)
        assertEquals(listOf("500100200", "600700800", "700800900"), senders)
    }

    @Test
    fun getRecentSmsSenders_exceptionOrNullCursor_returnsEmptyList() = runTest {
        every { mockResolver.query(any(), any(), any(), any(), any()) } returns null

        assertTrue(repository.getRecentSmsSenders().isEmpty())

        every { mockResolver.query(any(), any(), any(), any(), any()) } throws RuntimeException("Query failed")

        assertTrue(repository.getRecentSmsSenders().isEmpty())
    }

    @Test
    fun getMessagesForNumber_parsesSmsMessagesAndDeterminesDirection() = runTest {
        val cursor = MatrixCursor(
            arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.TYPE
            )
        )

        cursor.addRow(arrayOf<Any?>(1L, "+48 500 100 200", "Cześć", 1700000000000L, Telephony.Sms.MESSAGE_TYPE_INBOX))
        cursor.addRow(arrayOf<Any?>(2L, "500100200", "Hej!", 1700000005000L, Telephony.Sms.MESSAGE_TYPE_SENT))
        cursor.addRow(arrayOf<Any?>(3L, "999888777", "Inny tekst", 1700000010000L, Telephony.Sms.MESSAGE_TYPE_INBOX))

        every {
            mockResolver.query(
                eq(Telephony.Sms.CONTENT_URI),
                any(),
                any(),
                any(),
                eq("${Telephony.Sms.DATE} ASC")
            )
        } returns cursor

        val messages = repository.getMessagesForNumber("500100200")

        assertEquals(2, messages.size)

        assertEquals(1L, messages[0].id)
        assertEquals("Cześć", messages[0].body)
        assertEquals(1700000000000L, messages[0].timestamp)
        assertFalse(messages[0].isFromMe)

        assertEquals(2L, messages[1].id)
        assertEquals("Hej!", messages[1].body)
        assertEquals(1700000005000L, messages[1].timestamp)
        assertTrue(messages[1].isFromMe)
    }

    @Test
    fun getMessagesForNumber_exceptionOrNullCursor_returnsEmptyList() = runTest {
        every { mockResolver.query(any(), any(), any(), any(), any()) } returns null

        assertTrue(repository.getMessagesForNumber("500100200").isEmpty())
    }

    @Test
    fun sendSms_sendsTextAndSavesItAsSent() {
        val smsManager = mockk<SmsManager>(relaxed = true)
        every { mockContext.getSystemService(SmsManager::class.java) } returns smsManager

        repository.sendSms("500100200", "Dzień dobry")

        verify(exactly = 1) { smsManager.sendTextMessage("500100200", null, "Dzień dobry", null, null) }
        verify(exactly = 1) {
            mockResolver.insert(Telephony.Sms.CONTENT_URI, match<ContentValues> {
                it.getAsString(Telephony.Sms.ADDRESS) == "500100200" &&
                    it.getAsString(Telephony.Sms.BODY) == "Dzień dobry" &&
                    it.getAsInteger(Telephony.Sms.TYPE) == Telephony.Sms.MESSAGE_TYPE_SENT
            })
        }
    }

    @Test
    fun observeMessageChanges_emitsOnChangeAndUnregistersWhenStopped() = runTest {
        val observers = mutableListOf<ContentObserver>()
        every { mockResolver.registerContentObserver(any(), any(), capture(observers)) } just Runs
        val changes = mutableListOf<Unit>()

        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            repository.observeMessageChanges().collect { changes += it }
        }
        assertEquals(2, observers.size)

        observers.first().onChange(false)
        assertEquals(1, changes.size)

        job.cancelAndJoin()
        verify { mockResolver.unregisterContentObserver(observers.first()) }
    }
}

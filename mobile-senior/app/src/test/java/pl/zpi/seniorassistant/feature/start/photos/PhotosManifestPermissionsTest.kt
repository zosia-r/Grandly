package pl.zpi.seniorassistant.feature.start.photos

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotosManifestPermissionsTest {

    private val manifest: String by lazy {
        val file = listOf("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
            .map(::File)
            .first { it.exists() }
        file.readText()
    }

    private fun permissionTag(name: String): String? =
        Regex("<uses-permission[^>]*android:name=\"android.permission.$name\"[^>]*/?>")
            .find(manifest)?.value

    @Test
    fun readMediaImages_isDeclaredWithoutSdkLimit() {
        val tag = permissionTag("READ_MEDIA_IMAGES")

        assertNotNull("READ_MEDIA_IMAGES brakuje w manifeście", tag)
        assertTrue(!tag!!.contains("maxSdkVersion"))
    }

    @Test
    fun readExternalStorage_isDeclaredOnlyForAndroid12AndOlder() {
        val tag = permissionTag("READ_EXTERNAL_STORAGE")

        assertNotNull("READ_EXTERNAL_STORAGE brakuje w manifeście", tag)
        assertTrue(tag!!.contains("android:maxSdkVersion=\"32\""))
    }

    @Test
    fun writeExternalStorage_isDeclaredOnlyForAndroid9AndOlder() {
        val tag = permissionTag("WRITE_EXTERNAL_STORAGE")

        assertNotNull("WRITE_EXTERNAL_STORAGE brakuje w manifeście", tag)
        assertTrue(tag!!.contains("android:maxSdkVersion=\"28\""))
    }

    @Test
    fun manageExternalStorage_isNotRequested() {
        assertEquals(null, permissionTag("MANAGE_EXTERNAL_STORAGE"))
    }
}

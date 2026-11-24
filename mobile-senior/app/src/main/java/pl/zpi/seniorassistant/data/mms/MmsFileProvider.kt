package pl.zpi.seniorassistant.data.mms

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

class MmsFileProvider : FileProvider() {
    companion object {
        private const val DIRECTORY = "mms"

        private fun authority(context: Context) = "${context.packageName}.mmsfiles"

        fun newFile(context: Context, prefix: String): File {
            val directory = File(context.cacheDir, DIRECTORY).apply { mkdirs() }
            return File(directory, "$prefix-${UUID.randomUUID()}.pdu")
        }

        fun uriFor(context: Context, file: File): Uri =
            getUriForFile(context, authority(context), file)
    }
}

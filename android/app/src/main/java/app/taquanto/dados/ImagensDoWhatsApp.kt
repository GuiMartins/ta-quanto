package app.taquanto.dados

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.ExecutionException

/** Lê as imagens recebidas no WhatsApp. O texto é reconhecido no próprio celular. */
class ImagensDoWhatsApp(private val contexto: Context) : Closeable {
    data class Imagem(val uri: Uri, val recebidaEm: Long)

    private val leitor = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    /** Recebidas depois de [desde] e até [ate], em segundos, da mais antiga para a mais nova. */
    @Suppress("DEPRECATION") // DATA ainda serve para filtrar a pasta, e funciona do Android 8 em diante
    suspend fun recebidas(desde: Long, ate: Long): List<Imagem> = runInterruptible(Dispatchers.IO) {
        val colecao = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val caminho = MediaStore.Images.Media.DATA
        val data = MediaStore.Images.Media.DATE_ADDED
        contexto.contentResolver.query(
            colecao,
            arrayOf(MediaStore.Images.Media._ID, data),
            "($caminho LIKE '%/WhatsApp Images/%' OR $caminho LIKE '%/WhatsApp Business Images/%') " +
                "AND $caminho NOT LIKE '%/Sent/%' AND $caminho NOT LIKE '%/Private/%' " +
                "AND $data > ? AND $data <= ?",
            arrayOf(desde.toString(), ate.toString()),
            "$data ASC",
        )?.use { linhas ->
            buildList {
                while (linhas.moveToNext()) {
                    add(Imagem(ContentUris.withAppendedId(colecao, linhas.getLong(0)), linhas.getLong(1)))
                }
            }
        }.orEmpty()
    }

    /** Texto da imagem, ou vazio se ela foi apagada ou não abre. */
    suspend fun texto(imagem: Imagem): String = runInterruptible(Dispatchers.IO) {
        try {
            Tasks.await(leitor.process(InputImage.fromFilePath(contexto, imagem.uri))).text
        } catch (e: IOException) {
            ""
        } catch (e: ExecutionException) {
            ""
        }
    }

    override fun close() = leitor.close()

    companion object {
        val PERMISSAO: String =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_IMAGES
            else Manifest.permission.READ_EXTERNAL_STORAGE

        fun permitido(contexto: Context): Boolean =
            ContextCompat.checkSelfPermission(contexto, PERMISSAO) == PackageManager.PERMISSION_GRANTED
    }
}

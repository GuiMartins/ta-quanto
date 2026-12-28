package app.taquanto.dados

import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import java.io.IOException
import java.util.concurrent.TimeUnit

data class Conexao(val endereco: String, val codigo: String)

/** Falha com mensagem pronta para mostrar na tela. */
class ErroServidor(mensagem: String, causa: Throwable? = null) : IOException(mensagem, causa)

/** Aceita "192.168.0.10", "192.168.0.10:8077" ou um endereço completo. */
fun lerEndereco(texto: String): HttpUrl? {
    val limpo = texto.trim().trimEnd('/')
    if (limpo.isEmpty()) return null
    val completo = if ("://" in limpo) limpo else "http://$limpo"
    val url = completo.toHttpUrlOrNull() ?: return null
    val semPorta = "://" !in limpo && !limpo.substringBefore('/').contains(':')
    return if (semPorta) url.newBuilder().port(PORTA_PADRAO).build() else url
}

private const val PORTA_PADRAO = 8077

class Servidor(private val json: Json) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun retrato(conexao: Conexao): RetratoJson {
        val corpo = executar(conexao, "api/retrato")
        return try {
            json.decodeFromString<RetratoJson>(corpo)
        } catch (e: SerializationException) {
            throw ErroServidor("Esse endereço respondeu, mas não parece ser o servidor do Tá Quanto.", e)
        }
    }

    suspend fun pedirAtualizacao(conexao: Conexao, mercadoId: String?) {
        executar(conexao, "api/atualizar", CorpoVazio) { url ->
            if (mercadoId != null) url.addQueryParameter("mercado", mercadoId)
        }
    }

    suspend fun enviarEncarte(conexao: Conexao, mercadoId: String, arquivos: List<Uri>, resolver: ContentResolver) {
        val corpo = MultipartBody.Builder().setType(MultipartBody.FORM)
        arquivos.forEachIndexed { i, uri ->
            corpo.addFormDataPart("arquivos", "encarte-${i + 1}", CorpoDeArquivo(resolver, uri))
        }
        executar(conexao, "api/mercados/$mercadoId/encarte", corpo.build())
    }

    private suspend fun executar(
        conexao: Conexao,
        caminho: String,
        corpo: RequestBody? = null,
        ajustar: (HttpUrl.Builder) -> Unit = {},
    ): String {
        val base = lerEndereco(conexao.endereco)
            ?: throw ErroServidor("O endereço do servidor não é válido. Confira nos Ajustes.")
        val url = base.newBuilder().addPathSegments(caminho).also(ajustar).build()
        val pedido = Request.Builder().url(url).apply {
            if (conexao.codigo.isNotBlank()) header("Authorization", "Bearer ${conexao.codigo.trim()}")
            if (corpo != null) post(corpo)
        }.build()

        return runInterruptible(Dispatchers.IO) {
            try {
                http.newCall(pedido).execute().use { resposta ->
                    val texto = resposta.body?.string().orEmpty()
                    if (resposta.isSuccessful) return@use texto
                    throw ErroServidor(
                        when (resposta.code) {
                            401 -> "O servidor recusou o código de acesso. Confira nos Ajustes."
                            else -> detalhe(texto) ?: "O servidor respondeu com erro ${resposta.code}."
                        },
                    )
                }
            } catch (e: ErroServidor) {
                throw e
            } catch (e: IOException) {
                throw ErroServidor("Não consegui falar com o servidor. Você está no Wi-Fi de casa?", e)
            } catch (e: IllegalArgumentException) {
                throw ErroServidor("O código de acesso tem um caractere que não é aceito.", e)
            }
        }
    }

    private fun detalhe(corpo: String): String? =
        runCatching { json.decodeFromString<ErroJson>(corpo).detail }.getOrNull()?.takeIf { it.isNotBlank() }
}

private object CorpoVazio : RequestBody() {
    override fun contentType(): MediaType? = null
    override fun contentLength() = 0L
    override fun writeTo(sink: BufferedSink) = Unit
}

private class CorpoDeArquivo(private val resolver: ContentResolver, private val uri: Uri) : RequestBody() {
    override fun contentType(): MediaType? = resolver.getType(uri)?.toMediaTypeOrNull()

    override fun writeTo(sink: BufferedSink) {
        val entrada = try {
            resolver.openInputStream(uri)
        } catch (e: SecurityException) {
            throw ErroServidor("O app perdeu a permissão de abrir o arquivo. Compartilhe de novo.", e)
        } ?: throw ErroServidor("Não consegui abrir o arquivo escolhido.")
        entrada.source().use { sink.writeAll(it) }
    }
}

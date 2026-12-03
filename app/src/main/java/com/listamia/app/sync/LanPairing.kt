package com.listamia.app.sync

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.File
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Base64
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import kotlinx.serialization.json.Json

internal class LanPairing private constructor(
    private val host: String,
    private val port: Int,
    private val fingerprint: ByteArray,
    private val token: String,
) : NoteTransport {
    fun newPhoneCredential(): LanPairing = LanPairing(host, port, fingerprint,
        Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(SecureRandom()::nextBytes)))

    fun encode(): String = "$PROTOCOL|$host|$port|${fingerprint.joinToString("") { "%02x".format(it.toInt() and 255) }}|$token"

    fun enroll(phone: LanPairing) = connect { input, output ->
        output.writeByte(2)
        output.writeUTF(token)
        output.writeUTF(phone.token)
        output.flush()
        when (input.read()) {
            1 -> Unit
            0 -> throw LanUnpairedException("QR-код уже использован или истёк. Создайте новый на ПК.")
            else -> throw IOException("ПК не подтвердил сопряжение.")
        }
    }

    fun exchange(edit: LanTaskEdit? = null): LanTaskResult = connect { input, output ->
        authenticate(input, output)
        output.writeByte(if (edit == null) 1 else 2)
        if (edit != null) {
            output.writeUTF(edit.storeId)
            output.writeUTF(edit.id)
            output.writeLong(edit.base)
            output.writeUTF(edit.title)
        }
        output.flush()
        val result = input.readUnsignedByte()
        if (result !in 0..1) throw IOException("Ответ ПК не распознан.")
        LanTaskResult(LanTaskSnapshot(input.readUTF(), input.readLong(), input.readUTF()), conflict = result == 1)
    }

    fun checkConnection() = connect { input, output -> authenticate(input, output) }

    fun pullDiary(after: Long): DiarySyncResponse = connect { input, output ->
        authenticate(input, output)
        output.writeByte(3)
        output.writeLong(after)
        output.flush()
        readDiaryResponse(input)
    }

    fun lookupDiary(id: String): DiarySyncResponse = connect { input, output ->
        authenticate(input, output)
        output.writeByte(5)
        output.writeUTF(id)
        output.flush()
        readDiaryResponse(input)
    }

    fun pushDiary(epoch: String, edit: DiarySyncEdit): DiarySyncResponse = connect { input, output ->
        val payload = Json.encodeToString(edit).toByteArray()
        if (payload.size > 900_000) throw IOException("Задача слишком большая для обмена.")
        authenticate(input, output)
        output.writeByte(4)
        output.writeUTF(epoch)
        output.writeInt(payload.size)
        output.write(payload)
        output.flush()
        readDiaryResponse(input)
    }

    override fun pullNotes(after: Long): NoteReply = requestNotes(6) { writeLong(after) }

    override fun lookupNote(day: Long): NoteReply = requestNotes(8) { writeLong(day) }

    override fun pushNote(epoch: String, edit: NoteEdit): NoteReply = requestNotes(7) {
        val payload = Json.encodeToString(edit).toByteArray()
        if (payload.size > 900_000) throw IOException("Заметка слишком большая для обмена.")
        writeUTF(epoch)
        writeInt(payload.size)
        write(payload)
    }

    private fun requestNotes(command: Int, request: DataOutputStream.() -> Unit): NoteReply = connect { input, output ->
        authenticate(input, output)
        output.writeByte(command)
        output.request()
        output.flush()
        readSyncResponse(input)
    }

    fun pullCatalog(): CatalogReply = connect { input, output ->
        authenticate(input, output)
        output.writeByte(9)
        output.flush()
        readSyncResponse(input)
    }

    fun pushCatalog(edit: CatalogEdit): CatalogReply = connect { input, output ->
        val payload = Json.encodeToString(edit).encodeToByteArray()
        if (payload.size > 100_000) throw IOException("Каталог слишком большой для обмена.")
        authenticate(input, output)
        output.writeByte(10)
        output.writeInt(payload.size)
        output.write(payload)
        output.flush()
        readSyncResponse(input)
    }

    fun listAttachments(epoch: String, after: String): AttachmentPage = connect { input, output ->
        authenticate(input, output)
        output.writeByte(11)
        output.writeUTF(epoch)
        output.writeUTF(after)
        output.flush()
        readSyncResponse(input)
    }

    fun retrieveAttachment(epoch: String, id: String, destination: File): AttachmentPacket? = connect { input, output ->
        authenticate(input, output)
        output.writeByte(12)
        output.writeUTF(epoch)
        output.writeUTF(id)
        output.flush()
        val size = input.readInt()
        if (size == 0) return@connect null
        if (size !in 1..8192) throw IOException("Некорректное описание вложения.")
        val bytes = ByteArray(size).also(input::readFully)
        val packet = try { Json.decodeFromString<AttachmentPacket>(bytes.decodeToString()) }
        catch (_: IllegalArgumentException) { throw IOException("Некорректное описание вложения.") }
        if (packet.metadata.id != id || !validSharedAttachment(packet.metadata)) throw IOException("Недопустимое вложение.")
        val digest = MessageDigest.getInstance("SHA-256")
        java.io.FileOutputStream(destination).use { file ->
            val buffer = ByteArray(64 * 1024)
            var remaining = packet.metadata.bytes
            while (remaining > 0) {
                val count = minOf(remaining, buffer.size.toLong()).toInt()
                input.readFully(buffer, 0, count)
                digest.update(buffer, 0, count)
                file.write(buffer, 0, count)
                remaining -= count
            }
            file.fd.sync()
        }
        if (digest.digest().shaHex() != packet.sha256) throw IOException("Контрольная сумма вложения не совпадает.")
        packet
    }

    fun offerAttachment(epoch: String, packet: AttachmentPacket, file: File): AttachmentReceipt = connect { input, output ->
        val header = Json.encodeToString(packet).encodeToByteArray()
        if (header.size > 8192 || file.length() != packet.metadata.bytes) throw IOException("Вложение изменилось при передаче.")
        authenticate(input, output)
        output.writeByte(13)
        output.writeUTF(epoch)
        output.writeInt(header.size)
        output.write(header)
        file.inputStream().use { it.copyTo(output) }
        output.flush()
        readSyncResponse(input)
    }

    fun renameAttachment(epoch: String, edit: AttachmentRename): AttachmentReceipt = attachmentCommand(14, epoch, edit)

    fun attachmentDeletions(epoch: String, ids: List<String>): AttachmentDeletions = attachmentCommand(15, epoch, ids)

    fun deleteReviewedAttachment(epoch: String, reviewed: SharedAttachment): AttachmentReceipt =
        attachmentCommand(16, epoch, reviewed)

    private inline fun <reified Request, reified Reply> attachmentCommand(command: Int, epoch: String, request: Request): Reply = connect { input, output ->
        val payload = Json.encodeToString(request).encodeToByteArray()
        if (payload.size > 8192) throw IOException("Описание вложения слишком длинное.")
        authenticate(input, output)
        output.writeByte(command)
        output.writeUTF(epoch)
        output.writeInt(payload.size)
        output.write(payload)
        output.flush()
        readSyncResponse(input)
    }

    private fun authenticate(input: DataInputStream, output: DataOutputStream) {
        output.writeByte(1)
        output.writeUTF(token)
        output.flush()
        when (input.read()) {
            1 -> Unit
            0 -> throw LanUnpairedException("ПК не подтвердил сохранённое подключение.")
            else -> throw IOException("ПК не подтвердил подключение.")
        }
    }

    private fun readDiaryResponse(input: DataInputStream): DiarySyncResponse = readSyncResponse(input)

    private inline fun <reified T> readSyncResponse(input: DataInputStream): T {
        val size = input.readInt()
        if (size !in 1..12_000_000) throw IOException("Такой формат обмена не поддерживается.")
        val bytes = ByteArray(size).also(input::readFully)
        return try {
            Json.decodeFromString<T>(bytes.decodeToString())
        } catch (_: IllegalArgumentException) {
            throw IOException("ПК прислал некорректные данные дневника.")
        }
    }

    private fun <T> connect(action: (DataInputStream, DataOutputStream) -> T): T {
        val context = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(PinnedCertificate(fingerprint)), null)
        }
        Socket(Proxy.NO_PROXY).use { network ->
            network.connect(InetSocketAddress(host, port), 5000)
            (context.socketFactory.createSocket(network, host, port, true) as SSLSocket).use { connection ->
                connection.soTimeout = 5000
                connection.sslParameters = connection.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
                connection.startHandshake()
                return action(DataInputStream(connection.inputStream), DataOutputStream(connection.outputStream))
            }
        }
    }

    companion object {
        private const val PROTOCOL = "listamia-lan-v2"
        private val ipPart = Regex("0|[1-9][0-9]{0,2}")
        private val portPattern = Regex("[1-9][0-9]{0,4}")
        private val fingerprintPattern = Regex("[0-9a-f]{64}")
        private val tokenPattern = Regex("[A-Za-z0-9_-]{43}")

        fun parse(input: String): LanPairing {
            val code = input.trim()
            if (code.startsWith("L2.")) return parseQr(code)
            val parts = code.split('|', limit = 6)
            require(parts.size == 5 && parts[0] == PROTOCOL && localAddress(parts[1]) &&
                portPattern.matches(parts[2]) && parts[2].toInt() in 1..65535 &&
                fingerprintPattern.matches(parts[3]) && tokenPattern.matches(parts[4])) {
                "Вставьте полный код подключения из Листамии на ПК."
            }
            return LanPairing(parts[1], parts[2].toInt(), ByteArray(32) { offset ->
                parts[3].substring(offset * 2, offset * 2 + 2).toInt(16).toByte()
            }, parts[4])
        }

        private fun parseQr(code: String): LanPairing {
            require(code.length == 97) { "Это не QR-код подключения Листамии." }
            val bytes = try {
                Base64.getUrlDecoder().decode(code.substring(3))
            } catch (_: IllegalArgumentException) {
                throw IllegalArgumentException("Это не QR-код подключения Листамии.")
            }
            require(bytes.size == 70) { "Это не QR-код подключения Листамии." }
            val buffer = ByteBuffer.wrap(bytes)
            val host = List(4) { buffer.get().toInt() and 255 }.joinToString(".")
            val port = buffer.short.toInt() and 65535
            require(localAddress(host) && port > 0) { "QR-код содержит неверный адрес ПК." }
            val fingerprint = ByteArray(32).also { buffer.get(it) }
            val token = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also { buffer.get(it) })
            return LanPairing(host, port, fingerprint, token)
        }

        private fun localAddress(value: String): Boolean {
            val parts = value.split('.')
            if (parts.size != 4 || parts.any { !ipPart.matches(it) || it.toInt() > 255 }) return false
            val first = parts[0].toInt()
            val second = parts[1].toInt()
            return first == 10 || first == 172 && second in 16..31 || first == 192 && second == 168
        }
    }
}

internal class LanUnpairedException(message: String) : IOException(message)

internal data class LanEnrollment(val invitation: LanPairing, val phone: LanPairing) {
    fun finish() = try {
        phone.checkConnection()
    } catch (_: LanUnpairedException) {
        invitation.enroll(phone)
        phone.checkConnection()
    }
}

private class PinnedCertificate(private val fingerprint: ByteArray) : X509TrustManager {
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        throw CertificateException("Подтверждение сертификата клиента не поддерживается")
    }

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val leaf = chain?.firstOrNull() ?: throw CertificateException("ПК не предъявил сертификат")
        leaf.checkValidity()
        val digest = MessageDigest.getInstance("SHA-256")
        val actual = digest.digest(leaf.publicKey.encoded)
        if (!MessageDigest.isEqual(actual, fingerprint) && !MessageDigest.isEqual(digest.digest(leaf.encoded), fingerprint)) {
            throw CertificateException("Сертификат ПК не совпадает с кодом")
        }
    }
}

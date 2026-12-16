package fr.thomas.jellyfintv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketAddress
import java.net.SocketTimeoutException
import java.util.Collections

data class FoundServer(val id: String, val name: String, val url: String)

@Serializable
data class DiscoveryReply(
    @SerialName("Address") val address: String? = null,
    @SerialName("Id") val id: String,
    @SerialName("Name") val name: String? = null,
) {
    /**
     * Adresses à essayer, dans l'ordre. Celle annoncée peut être inutilisable depuis la TV (VPN, conteneur, 127.0.0.1) :
     * l'expéditeur de la réponse, lui, est forcément joignable.
     */
    fun candidates(sender: String): List<String> {
        val announced = address?.toHttpUrlOrNull()
            ?.takeUnless { it.host == "localhost" || it.host.startsWith("127.") || it.host == "0.0.0.0" || it.host == "::1" }
        val port = address?.toHttpUrlOrNull()?.takeIf { !it.isHttps }?.port ?: 8096
        return listOfNotNull(announced?.toString()?.trimEnd('/'), "http://$sender:$port").distinct()
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun parse(text: String): DiscoveryReply? =
            runCatching { json.decodeFromString<DiscoveryReply>(text) }.getOrNull()?.takeIf { it.id.isNotBlank() }
    }
}

/**
 * Trouve les serveurs Prisme et Jellyfin du réseau local : question diffusée en UDP, réponse directe du serveur.
 * Cherche tant que le flux est collecté, pour voir aussi un serveur démarré après l'ouverture de l'écran.
 */
class ServerDiscovery(
    private val targets: () -> List<SocketAddress> = ::broadcastTargets,
    /** Vérifie qu'une adresse mène bien au serveur dont l'identifiant est donné. */
    private val leadsTo: suspend (url: String, id: String) -> Boolean,
) {
    fun servers(): Flow<FoundServer> = channelFlow {
        val known = Collections.synchronizedSet(HashSet<String>())
        DatagramSocket().use { socket ->
            socket.broadcast = true
            socket.soTimeout = 250
            val buffer = ByteArray(4096)
            var attempts = 0
            var nextQuestion = System.nanoTime()
            while (isActive) {
                if (System.nanoTime() - nextQuestion >= 0) {
                    // Une interface peut refuser la diffusion sans empêcher les autres de répondre.
                    targets().forEach { runCatching { socket.send(DatagramPacket(QUESTION, QUESTION.size, it)) } }
                    // Rapproché au début (un paquet UDP peut se perdre), puis discret.
                    nextQuestion = System.nanoTime() + (if (attempts++ < 4) 700L else 4_000L) * 1_000_000
                }
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (_: IOException) {
                    delay(500)
                    continue
                }
                val reply = DiscoveryReply.parse(String(packet.data, 0, packet.length)) ?: continue
                if (known.add(reply.id)) verify(reply, packet.address.hostAddress.orEmpty(), known)
            }
        }
    }.buffer(Channel.UNLIMITED).flowOn(Dispatchers.IO)

    private fun ProducerScope<FoundServer>.verify(reply: DiscoveryReply, sender: String, known: MutableSet<String>) = launch {
        val url = reply.candidates(sender).firstOrNull { leadsTo(it, reply.id) }
        if (url != null) send(FoundServer(reply.id, reply.name?.takeIf(String::isNotBlank) ?: "Serveur", url))
        // Encore en démarrage, peut-être : la prochaine réponse donnera une nouvelle chance.
        else known.remove(reply.id)
    }

    companion object {
        private const val PORT = 7359
        private val QUESTION = "Who is JellyfinServer?".toByteArray()

        /** La diffusion générale ne passe pas sur tous les réseaux : viser aussi chaque sous-réseau. */
        private fun broadcastTargets(): List<SocketAddress> {
            val subnets = runCatching {
                NetworkInterface.getNetworkInterfaces().toList()
                    .filter { it.isUp && !it.isLoopback }
                    .flatMap { it.interfaceAddresses }
                    .mapNotNull { it.broadcast }
            }.getOrDefault(emptyList())
            return (subnets + InetAddress.getByAddress(ByteArray(4) { -1 })).distinct().map { InetSocketAddress(it, PORT) }
        }
    }
}

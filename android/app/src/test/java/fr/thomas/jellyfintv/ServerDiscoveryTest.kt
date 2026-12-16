package fr.thomas.jellyfintv

import fr.thomas.jellyfintv.data.*
import fr.thomas.jellyfintv.ui.login.mergeServer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

class ServerDiscoveryTest {
    private fun reply(address: String?) = DiscoveryReply(address, "abc", "Salon")

    @Test fun `l'adresse annoncée passe avant celle de l'expéditeur`() {
        assertEquals(listOf("https://films.exemple.fr/prisme", "http://192.168.1.11:8096"),
            reply("https://films.exemple.fr/prisme/").candidates("192.168.1.11"))
        assertEquals(listOf("http://192.168.1.11:8096"), reply("http://192.168.1.11:8096").candidates("192.168.1.11"))
    }

    @Test fun `une adresse locale au serveur est remplacée en gardant le port`() {
        assertEquals(listOf("http://192.168.1.11:9000"), reply("http://127.0.0.1:9000").candidates("192.168.1.11"))
        assertEquals(listOf("http://192.168.1.11:8096"), reply(null).candidates("192.168.1.11"))
    }

    @Test fun `une réponse étrangère est ignorée`() {
        assertNull(DiscoveryReply.parse("bonjour"))
        assertNull(DiscoveryReply.parse("""{"Id":"","Name":"x"}"""))
        assertEquals("abc", DiscoveryReply.parse("""{"Address":null,"Id":"abc","Name":"Salon","EndpointAddress":null}""")?.id)
    }

    @Test fun `le dernier serveur utilisé prend son nom sans être ajouté deux fois`() {
        val saved = FoundServer("", "192.168.1.11:8096", "http://192.168.1.11:8096")
        val found = FoundServer("abc", "Salon", "http://192.168.1.11:8096")
        assertEquals(listOf(found), mergeServer(listOf(saved), found))
        assertEquals(listOf(found, found.copy(id = "def", url = "http://192.168.1.12:8096")),
            mergeServer(listOf(found), found.copy(id = "def", url = "http://192.168.1.12:8096")))
    }

    @Test fun `un serveur pas encore prêt est trouvé à la réponse suivante`() {
        DatagramSocket(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0)).use { server ->
            thread(isDaemon = true) {
                runCatching {
                    while (true) {
                        val question = DatagramPacket(ByteArray(100), 100).also(server::receive)
                        assertEquals("Who is JellyfinServer?", String(question.data, 0, question.length))
                        val answer = """{"Address":"http://127.0.0.1:8096","Id":"abc","Name":"Salon"}""".toByteArray()
                        server.send(DatagramPacket(answer, answer.size, question.socketAddress))
                    }
                }
            }
            val checks = AtomicInteger()
            val discovery = ServerDiscovery({ listOf(server.localSocketAddress) }) { _, id -> id == "abc" && checks.incrementAndGet() > 1 }
            val found = runBlocking { withTimeout(5_000) { discovery.servers().first() } }
            assertEquals(FoundServer("abc", "Salon", "http://127.0.0.1:8096"), found)
            assertEquals(2, checks.get())
        }
    }
}

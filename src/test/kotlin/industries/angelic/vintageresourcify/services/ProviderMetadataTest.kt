package industries.angelic.vintageresourcify.services

import industries.angelic.vintageresourcify.services.curseforge.CurseForgeApiService
import industries.angelic.vintageresourcify.services.curseforge.CurseForgeProject
import industries.angelic.vintageresourcify.services.curseforge.CurseForgeVersion
import industries.angelic.vintageresourcify.util.providerRequest
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class ProviderMetadataTest {
    @Test fun synchronousProviderFailureUsesTheSameErrorPath() {
        val failure = IllegalStateException("offline")
        val request = providerRequest<String> { throw failure }
        assertSame(failure, assertThrows(ExecutionException::class.java) { request.get() }.cause)
    }

    @Test fun reopeningAfterAnOutageRetriesDescriptionsAndChangelogs() {
        val service = object : CurseForgeApiService("test", "https://example.invalid") {
            var offline = true
            override fun fetchDescription(project: IProject) = if (offline) null else "Overview"
            override fun fetchChangelog(projectId: String, fileId: String) = if (offline) null else "Changes"
        }
        val project = CurseForgeProject(1, "Pack", "Summary", emptyList(), null, emptyList(),
            CurseForgeProject.Links("https://example.invalid", null, null, null), emptyList(), true).bindService(service)
        val version = CurseForgeVersion(2, 1, "Release", "pack.zip", null, null,
            emptyList(), 1, listOf("1.7.10"), 0, "", emptyList(), 0L).bindService(service)
        assertThrows(ExecutionException::class.java) { project.getDescription().get(5, TimeUnit.SECONDS) }
        assertThrows(ExecutionException::class.java) { version.getChangeLog().get(5, TimeUnit.SECONDS) }
        service.offline = false
        assertEquals("Overview", project.getDescription().get(5, TimeUnit.SECONDS))
        assertEquals("Changes", version.getChangeLog().get(5, TimeUnit.SECONDS))
    }

    @Test fun versionRequestsShareWorkUntilFailureAndRetryIndependentlyOfCallerCancellation() {
        val calls = AtomicInteger()
        val release = CountDownLatch(1)
        val service = object : CurseForgeApiService("test", "https://example.invalid") {
            override fun fetchMinecraftVersions(): List<String> {
                if (calls.incrementAndGet() == 1) error("offline")
                check(release.await(5, TimeUnit.SECONDS))
                return listOf("1.7.10")
            }
        }

        assertThrows(ExecutionException::class.java) { service.getMinecraftVersions().get(5, TimeUnit.SECONDS) }
        val requests = try {
            val loading = service.getMinecraftVersions()
            val others = List(32) { service.getMinecraftVersions() }
            assertTrue(loading.cancel(false))
            others
        } finally {
            release.countDown()
        }
        for (request in requests + service.getMinecraftVersions()) {
            assertEquals(mapOf("1.7.10" to "1.7.10"), request.get(5, TimeUnit.SECONDS))
        }
        assertEquals(2, calls.get())
    }
}

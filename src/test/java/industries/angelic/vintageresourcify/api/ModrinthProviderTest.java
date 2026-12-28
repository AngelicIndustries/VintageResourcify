package industries.angelic.vintageresourcify.api;

import static org.junit.Assert.*;

import java.io.File;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.TimeUnit;

import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import industries.angelic.vintageresourcify.services.DistributionPolicy;
import industries.angelic.vintageresourcify.services.IProject;
import industries.angelic.vintageresourcify.services.IService;
import industries.angelic.vintageresourcify.services.IVersion;
import industries.angelic.vintageresourcify.services.ProjectType;
import industries.angelic.vintageresourcify.services.ServiceRegistry;
import industries.angelic.vintageresourcify.services.UpdateResults;
import industries.angelic.vintageresourcify.services.modrinth.ModrinthApiService;

public class ModrinthProviderTest {

    private static final String API = "https://127.0.0.2/api/v2";
    private static final String SITE = "https://127.0.0.3";
    private static final String VERSION = "{\"name\":\"Example 2\",\"project_id\":\"p\",\"version_number\":\"2\","
        + "\"version_type\":\"release\",\"date_published\":\"2026-09-24T00:00:00Z\","
        + "\"game_versions\":[\"1.7.10\"],\"loaders\":[\"minecraft\"],\"files\":[{"
        + "\"url\":\"https://127.0.0.3/pack.zip\",\"filename\":\"pack.zip\",\"primary\":true,"
        + "\"hashes\":{\"sha1\":\"0000000000000000000000000000000000000000\"}}],"
        + "\"dependencies\":[{\"project_id\":\"dep\",\"dependency_type\":\"required\"}]}";

    @Rule
    public TemporaryFolder temporary = new TemporaryFolder();

    @BeforeClass
    public static void useOfflineResponses() {
        OfflineHttps.route("127.0.0.2", (url, body, connection) -> response(url));
    }

    private static String response(URL url) {
        switch (url.getPath()) {
            case "/api/v2/search":
                return "{\"total_hits\":1,\"hits\":[{\"project_id\":\"p\",\"slug\":\"pack\","
                    + "\"title\":\"Pack\",\"project_type\":\"resourcepack\"}]}";
            case "/api/v2/project/pack/members":
                return "[{\"user\":{\"username\":\"author\"},\"role\":\"Owner\"}]";
            case "/api/v2/project/pack/version":
                return "[" + VERSION + "]";
            case "/api/v2/projects":
                if (url.getQuery()
                    .contains("dep")) {
                    return "[{\"id\":\"dep\",\"slug\":\"dependency\",\"project_type\":\"resourcepack\"}]";
                }
                return "[{\"id\":\"p\",\"slug\":\"pack\",\"project_type\":\"resourcepack\"}]";
            case "/api/v2/version_files":
                return "{\"da39a3ee5e6b4b0d3255bfef95601890afd80709\":" + VERSION + "}";
            case "/api/v2/version_files/update":
                return "{\"a9993e364706816aba3e25717850c26c9cd0d89d\":" + VERSION + "}";
            default:
                throw new AssertionError("Unexpected endpoint: " + url);
        }
    }

    @Test
    public void registeredAdapterKeepsRequestsAndLinksOnItsPlatform() throws Exception {
        assertEquals(
            RegistrationResult.REGISTERED,
            ProviderApi.registerModrinth("compatible_test", "Compatible", " " + API + "/// ", SITE + "/"));
        IService service = ProviderApi.getProvider("compatible_test");
        assertEquals("Compatible", service.getName());
        assertTrue(DistributionPolicy.canDownloadFrom("compatible_test"));
        assertTrue(ServiceRegistry.INSTANCE.isAddonProvider("compatible_test"));
        assertTrue(service.canFetchProjectUrl(URI.create(SITE + "/resourcepack/pack")));
        assertFalse(service.canFetchProjectUrl(URI.create("https://modrinth.com/resourcepack/pack")));
        IProject project = service
            .search(
                "pack",
                "relevance",
                Collections.singletonList("1.7.10"),
                Collections.emptyList(),
                0,
                ProjectType.RESOURCE_PACK)
            .getProjects()
            .get(0);
        assertEquals(SITE + "/resourcepack/pack", project.getBrowserUrl());
        assertEquals(
            SITE + "/user/author",
            project.getMembers()
                .get(5, TimeUnit.SECONDS)
                .get(0)
                .getUrl());
        IVersion version = project.getVersions()
            .get(5, TimeUnit.SECONDS)
            .get(0);
        assertEquals(
            SITE + "/resourcepack/dependency",
            version.getDependencies()
                .get(5, TimeUnit.SECONDS)
                .get(0)
                .getProject()
                .getBrowserUrl());

        IProject full = service.getProjectsFromIds(Collections.singletonList("p"))
            .get("p");
        assertEquals(
            SITE + "/user/author",
            full.getMembers()
                .get(5, TimeUnit.SECONDS)
                .get(0)
                .getUrl());
        assertEquals(
            SITE + "/resourcepack/dependency",
            full.getVersions()
                .get(5, TimeUnit.SECONDS)
                .get(0)
                .getDependencies()
                .get(5, TimeUnit.SECONDS)
                .get(0)
                .getProject()
                .getBrowserUrl());

        File installed = temporary.newFile("pack.zip");
        Files.write(installed.toPath(), "abc".getBytes(StandardCharsets.UTF_8));
        IVersion update = service.getUpdates(Collections.singletonList(installed), ProjectType.RESOURCE_PACK, "1.7.10")
            .get(5, TimeUnit.SECONDS)
            .get(installed);
        assertEquals(
            SITE + "/resourcepack/dependency",
            update.getDependencies()
                .get(5, TimeUnit.SECONDS)
                .get(0)
                .getProject()
                .getBrowserUrl());
        ServiceRegistry.INSTANCE.loadConfiguredServices();
        assertSame(service, ProviderApi.getProvider("compatible_test"));
        assertEquals(
            RegistrationResult.DUPLICATE_ID,
            ProviderApi.registerModrinth("compatible_test", "Duplicate", API, SITE));
    }

    @Test
    public void filteredUpdatesDistinguishCopiesMissingBuildsAndUnknownFiles() throws Exception {
        IService service = new ModrinthApiService("Test", API, SITE, "test");
        File first = temporary.newFile("original.zip");
        File second = temporary.newFile("renamed.zip");
        File missing = temporary.newFile("no-build.zip");
        File unknown = temporary.newFile("unknown.zip");
        Files.write(first.toPath(), "abc".getBytes(StandardCharsets.UTF_8));
        Files.write(second.toPath(), Files.readAllBytes(first.toPath()));
        Files.write(unknown.toPath(), "unknown".getBytes(StandardCharsets.UTF_8));
        UpdateResults results = (UpdateResults) service
            .getUpdates(Arrays.asList(first, second, missing, unknown), ProjectType.RESOURCE_PACK, "1.7.10")
            .get(5, TimeUnit.SECONDS);
        assertEquals(2, results.size());
        assertNotNull(results.get(first));
        assertSame(results.get(first), results.get(second));
        assertEquals(Collections.singletonMap(missing, "p"), results.getUnmatchedProjects());
        assertFalse(results.containsKey(unknown));
        assertTrue(
            results.getFailed()
                .isEmpty());
    }

    @Test
    public void rejectsMalformedEndpointsBeforeRegistering() {
        for (String invalid : new String[] { "http://example.org/api/v2", "https://user:pass@example.org/api/v2",
            "https://example.org/api/v2?key=secret", "https://example.org/#fragment", "not a URL" }) {
            assertThrows(
                IllegalArgumentException.class,
                () -> ProviderApi.registerModrinth("bad_endpoint", "Example", invalid, SITE));
            assertThrows(
                IllegalArgumentException.class,
                () -> ProviderApi.registerModrinth("bad_endpoint", "Example", API, invalid));
        }
        assertNull(ProviderApi.getProvider("bad_endpoint"));
        assertThrows(
            IllegalArgumentException.class,
            () -> ProviderApi.registerModrinth("bad_endpoint", " ", API, SITE));
        assertEquals(RegistrationResult.INVALID_ID, ProviderApi.registerModrinth("Bad ID", "Example", API, SITE));
        assertEquals(RegistrationResult.RESERVED_ID, ProviderApi.registerModrinth("modrinth", "Example", API, SITE));
    }
}

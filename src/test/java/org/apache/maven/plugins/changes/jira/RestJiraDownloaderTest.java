/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.maven.plugins.changes.jira;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.apache.maven.plugin.logging.SystemStreamLog;
import org.apache.maven.settings.Server;
import org.apache.maven.settings.Settings;
import org.apache.maven.settings.crypto.SettingsDecrypter;
import org.apache.maven.settings.crypto.SettingsDecryptionRequest;
import org.apache.maven.settings.crypto.SettingsDecryptionResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RestJiraDownloaderTest {

    private static final String EMPTY_SEARCH = "{\"issues\":[]}";

    private HttpServer server;

    private final List<String> authorizationHeaders = Collections.synchronizedList(new ArrayList<>());

    private volatile String redirectServerInfoTo;

    private volatile int serverInfoStatus = 200;

    private final List<String> paths = Collections.synchronizedList(new ArrayList<>());

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            // the JDK 8 HttpServer drops kept-alive connections after a bodiless response
            exchange.getResponseHeaders().add("Connection", "close");
            paths.add(exchange.getRequestURI().getPath());
            authorizationHeaders.add(exchange.getRequestHeaders().getFirst("Authorization"));
            String path = exchange.getRequestURI().getPath();
            int status = 200;
            String body = "{}";
            if (path.endsWith("/serverInfo") && redirectServerInfoTo != null) {
                exchange.getResponseHeaders().add("Location", redirectServerInfoTo);
                exchange.sendResponseHeaders(302, -1);
                exchange.close();
                return;
            }
            if (path.endsWith("/serverInfo")) {
                status = serverInfoStatus;
            }
            if (path.endsWith("/search")) {
                body = EMPTY_SEARCH;
            } else if (path.contains("/rest/auth/")) {
                status = 404;
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private RestJiraDownloader downloader(String user, String password, Server serverSettings) {
        Settings settings = mock(Settings.class);
        SettingsDecrypter decrypter = mock(SettingsDecrypter.class);
        if (serverSettings != null) {
            when(settings.getServer("jira")).thenReturn(serverSettings);
            SettingsDecryptionResult result = mock(SettingsDecryptionResult.class);
            when(result.getProblems()).thenReturn(Collections.emptyList());
            when(result.getServer()).thenReturn(serverSettings);
            when(decrypter.decrypt(org.mockito.ArgumentMatchers.any(SettingsDecryptionRequest.class)))
                    .thenReturn(result);
        }
        RestJiraDownloader d = new RestJiraDownloader();
        d.setLog(new SystemStreamLog());
        d.setSettings(settings);
        d.setSettingsDecrypter(decrypter);
        d.setJiraUser(user);
        d.setJiraPassword(password);
        if (serverSettings != null) {
            d.setJiraServerId("jira");
        }
        d.setNbEntries(10);
        return d;
    }

    private static String basic(String user, String password) {
        return "Basic " + Base64.getEncoder().encodeToString((user + ":" + password).getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void userAndApiTokenAreSentAsBasicAuthOnEveryRequest() throws Exception {
        downloader("me@example.org", "api-token", null).download(url(), "PRJ");

        assertTrue(paths.contains("/rest/api/2/serverInfo"), paths.toString());
        assertTrue(paths.contains("/rest/api/2/search"), paths.toString());
        assertEquals(paths.size(), authorizationHeaders.size());
        assertFalse(authorizationHeaders.isEmpty());
        for (String header : authorizationHeaders) {
            assertEquals(basic("me@example.org", "api-token"), header);
        }
    }

    @Test
    void tokenWithoutUserIsSentAsBearer() throws Exception {
        downloader(null, "pat-token", null).download(url(), "PRJ");

        assertTrue(paths.contains("/rest/api/2/serverInfo"), paths.toString());
        assertFalse(authorizationHeaders.isEmpty());
        for (String header : authorizationHeaders) {
            assertEquals("Bearer pat-token", header);
        }
    }

    @Test
    void credentialsFromSettingsServerAreUsed() throws Exception {
        Server s = new Server();
        s.setId("jira");
        s.setUsername("me@example.org");
        s.setPassword("api-token");

        downloader(null, null, s).download(url(), "PRJ");

        assertFalse(authorizationHeaders.isEmpty());
        for (String header : authorizationHeaders) {
            assertEquals(basic("me@example.org", "api-token"), header);
        }
    }

    @Test
    void noCredentialsSendsNoAuthorizationHeaderAndNoSessionLogin() throws Exception {
        downloader(null, null, null).download(url(), "PRJ");

        assertFalse(authorizationHeaders.isEmpty());
        for (String header : authorizationHeaders) {
            assertNull(header);
        }
        assertTrue(paths.stream().noneMatch(p -> p.contains("/rest/auth/")), paths.toString());
    }

    @Test
    void authorizationIsNotSentToAnotherOriginAfterRedirect() throws Exception {
        List<String> otherHeaders = Collections.synchronizedList(new ArrayList<>());
        List<String> otherPaths = Collections.synchronizedList(new ArrayList<>());
        HttpServer other = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        other.createContext("/", exchange -> {
            // the JDK 8 HttpServer drops kept-alive connections after a bodiless response
            exchange.getResponseHeaders().add("Connection", "close");
            otherPaths.add(exchange.getRequestURI().getPath());
            otherHeaders.add(exchange.getRequestHeaders().getFirst("Authorization"));
            byte[] bytes = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        other.start();
        try {
            redirectServerInfoTo = "http://127.0.0.1:" + other.getAddress().getPort() + "/rest/api/2/serverInfo";

            downloader("me@example.org", "api-token", null).download(url(), "PRJ");

            assertEquals(Collections.singletonList("/rest/api/2/serverInfo"), otherPaths);
            assertEquals(Collections.singletonList(null), otherHeaders);
            // the JIRA origin itself still gets the header
            assertTrue(authorizationHeaders.contains(basic("me@example.org", "api-token")));
        } finally {
            other.stop(0);
        }
    }

    @Test
    void unauthorizedAndForbiddenAreReportedAsAuthenticationFailure() {
        for (int status : new int[] {401, 403}) {
            serverInfoStatus = status;

            MojoExecutionException e = assertThrows(
                    MojoExecutionException.class,
                    () -> downloader("me@example.org", "wrong", null).download(url(), "PRJ"));

            assertTrue(e.getMessage().contains("Authentication failure status " + status), e.getMessage());
        }
    }

    @Test
    void reportErrorsWithoutEntityReportsStatusCode() {
        ClassicHttpResponse response = mock(ClassicHttpResponse.class);
        when(response.getCode()).thenReturn(204);
        when(response.getEntity()).thenReturn(null);

        MojoExecutionException e =
                assertThrows(MojoExecutionException.class, () -> new RestJiraDownloader().reportErrors(response));

        assertTrue(e.getMessage().contains("response 204"), e.getMessage());
    }

    @Test
    void unresolvedResolutionIsNotLookedUp() throws Exception {
        RestJiraDownloader downloader = new RestJiraDownloader();
        com.fasterxml.jackson.databind.JsonNode resolutions = new ObjectMapper()
                .readTree("[{\"id\":\"1\",\"name\":\"Fixed\"},{\"id\":\"3\",\"name\":\"Duplicate\"}]");

        assertEquals("Unresolved", downloader.resolveOneItem(resolutions, "resolution", "unresolved"));
        assertEquals("Unresolved", downloader.resolveOneItem(resolutions, "resolution", "Unresolved"));
        assertEquals("1", downloader.resolveOneItem(resolutions, "resolution", "Fixed"));
        assertThrows(MojoFailureException.class, () -> downloader.resolveOneItem(resolutions, "status", "Unresolved"));
    }

    @Test
    void wildcardStatusDisablesStatusFilter() throws Exception {
        RestJiraDownloader downloader = new RestJiraDownloader();
        for (String all : new String[] {"*", " * ", "all", "ALL"}) {
            java.util.List<String> target = new java.util.ArrayList<>();
            // a null client proves that no request is made
            downloader.resolveList(target, null, "status", all, "http://localhost/rest/api/2/status");
            assertTrue(target.isEmpty(), all);
        }
    }

    @Test
    void warnsWhenTotalExceedsReturnedIssues() throws Exception {
        List<String> warnings = new ArrayList<>();
        RestJiraDownloader downloader = new RestJiraDownloader();
        downloader.setLog(new org.apache.maven.plugin.logging.SystemStreamLog() {
            @Override
            public void warn(CharSequence content) {
                warnings.add(content.toString());
            }
        });
        ObjectMapper mapper = new ObjectMapper();

        com.fasterxml.jackson.databind.JsonNode truncated = mapper.readTree("{\"total\":5,\"issues\":[{},{}]}");
        downloader.warnIfTruncated(truncated, truncated.get("issues"));
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).contains("5") && warnings.get(0).contains("maxEntries"), warnings.get(0));

        com.fasterxml.jackson.databind.JsonNode complete = mapper.readTree("{\"total\":2,\"issues\":[{},{}]}");
        downloader.warnIfTruncated(complete, complete.get("issues"));
        assertEquals(1, warnings.size());
    }

    @Test
    void explicitUrlAndProjectKeySkipIssueManagementParsing() {
        RestJiraDownloader downloader = new RestJiraDownloader();
        downloader.setJiraUrl("https://issues.example.org/");
        downloader.setJiraProjectKey("ABC");

        // no MavenProject is set: parsing the issue management URL would fail
        java.util.Map<String, String> map = downloader.getJiraUrlAndProject();

        assertEquals("https://issues.example.org", map.get("url"));
        assertEquals("ABC", map.get("project"));
    }

    @Test
    void invalidBrowseUrlIsReportedInMessage() {
        IllegalArgumentException e = assertThrows(
                IllegalArgumentException.class,
                () -> JiraHelper.getJiraUrlAndProjectName("https://issues.example.org/jira?jql=x"));

        assertTrue(e.getMessage().contains("https://issues.example.org/jira?jql=x"), e.getMessage());
    }

    @Test
    void nonProxyHostsBypassOnlyMatchingHosts() {
        assertTrue(RestJiraDownloader.isNonProxyHost("jira.example.com", "jira.example.com"));
        assertTrue(RestJiraDownloader.isNonProxyHost("JIRA.Example.com", "localhost|jira.example.COM"));
        assertTrue(RestJiraDownloader.isNonProxyHost("jira.example.com", "*.example.com|localhost"));
        assertTrue(RestJiraDownloader.isNonProxyHost("jira.example.com", "jira.*"));
        // a list naming only other hosts must not disable the proxy
        assertFalse(RestJiraDownloader.isNonProxyHost("jira.example.com", "localhost|127.0.0.1"));
        assertFalse(RestJiraDownloader.isNonProxyHost("jira.example.com", "*.example.org"));
        assertFalse(RestJiraDownloader.isNonProxyHost("jira.example.com", "example.com"));
        assertFalse(RestJiraDownloader.isNonProxyHost("jira.example.com", ""));
        assertFalse(RestJiraDownloader.isNonProxyHost("jira.example.com", null));
    }
}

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
package org.apache.maven.plugins.changes.github;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.apache.maven.model.IssueManagement;
import org.apache.maven.plugin.logging.Log;
import org.apache.maven.plugins.changes.issues.Issue;
import org.apache.maven.project.MavenProject;
import org.apache.maven.settings.Server;
import org.apache.maven.settings.Settings;
import org.apache.maven.settings.building.DefaultSettingsProblem;
import org.apache.maven.settings.building.SettingsProblem.Severity;
import org.apache.maven.settings.crypto.DefaultSettingsDecryptionRequest;
import org.apache.maven.settings.crypto.SettingsDecrypter;
import org.apache.maven.settings.crypto.SettingsDecryptionRequest;
import org.apache.maven.settings.crypto.SettingsDecryptionResult;
import org.junit.jupiter.api.Test;
import org.kohsuke.github.GHIssue;
import org.kohsuke.github.GHIssueState;
import org.kohsuke.github.GHUser;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class GitHubDownloaderTest {

    @Test
    public void testCreateIssue() throws Exception {
        IssueManagement issueManagement = newGitHubIssueManagement();
        GitHubDownloader gitHubDownloader = newGitHubDownloader(issueManagement);

        GHIssue githubIssue = mock(GHIssue.class);
        when(githubIssue.getNumber()).thenReturn(1);
        when(githubIssue.getTitle()).thenReturn("Title");
        when(githubIssue.getBody()).thenReturn("Body");
        when(githubIssue.getUser()).thenReturn(new GHUser());
        when(githubIssue.getState()).thenReturn(GHIssueState.OPEN);

        Issue issue = gitHubDownloader.createIssue(githubIssue);

        assertEquals(Integer.toString(githubIssue.getNumber()), issue.getId());
        assertEquals(Integer.toString(githubIssue.getNumber()), issue.getKey());
        assertEquals(githubIssue.getTitle(), issue.getSummary());
        assertEquals(githubIssue.getState().name(), issue.getStatus());
        assertEquals(issueManagement.getUrl() + githubIssue.getNumber(), issue.getLink());
    }

    @Test
    public void testConfigureAuthenticationWithProblems() throws Exception {
        IssueManagement issueManagement = newGitHubIssueManagement();
        GitHubDownloader gitHubDownloader = newGitHubDownloader(issueManagement);
        Settings settings = new Settings();
        Server server = newServer("github-server");
        settings.addServer(server);
        SettingsDecrypter decrypter = mock(SettingsDecrypter.class);
        SettingsDecryptionResult result = mock(SettingsDecryptionResult.class);
        Log log = mock(Log.class);
        when(result.getProblems())
                .thenReturn(Collections.singletonList(
                        new DefaultSettingsProblem("Ups " + server.getId(), Severity.ERROR, null, -1, -1, null)));
        when(result.getServer()).thenReturn(server);
        when(decrypter.decrypt(any(SettingsDecryptionRequest.class))).thenReturn(result);

        gitHubDownloader.configureAuthentication(decrypter, "github-server", settings, log);

        verify(log).error("Ups github-server", null);
        ArgumentCaptor<SettingsDecryptionRequest> argument = ArgumentCaptor.forClass(SettingsDecryptionRequest.class);
        verify(decrypter).decrypt(argument.capture());
        List<Server> servers = argument.getValue().getServers();
        assertEquals(1, servers.size());
        assertSame(server, servers.get(0));
    }

    @Test
    public void testConfigureAuthenticationWithNoServer() throws Exception {
        IssueManagement issueManagement = newGitHubIssueManagement();
        GitHubDownloader gitHubDownloader = newGitHubDownloader(issueManagement);
        Settings settings = new Settings();
        Server server = newServer("not-the-right-one");
        settings.addServer(server);
        SettingsDecrypter decrypter = mock(SettingsDecrypter.class);
        SettingsDecryptionResult result = mock(SettingsDecryptionResult.class);
        Log log = mock(Log.class);
        when(result.getProblems()).thenReturn(Collections.emptyList());
        when(result.getServer()).thenReturn(server);
        when(decrypter.decrypt(new DefaultSettingsDecryptionRequest(server))).thenReturn(result);

        gitHubDownloader.configureAuthentication(decrypter, "github-server", settings, log);

        verify(log).warn("Can't find server id [github-server] configured in settings.xml");
    }

    @Test
    public void testResolveProxyFromSettings() {
        Settings settings = new Settings();
        settings.addProxy(newProxy("proxy.example.org", 3128, "localhost|*.internal.example.org"));

        java.net.Proxy proxy = GitHubDownloader.resolveProxy(settings, "api.github.com");

        assertEquals(java.net.Proxy.Type.HTTP, proxy.type());
        assertEquals("proxy.example.org", ((InetSocketAddress) proxy.address()).getHostString());
        assertEquals(3128, ((InetSocketAddress) proxy.address()).getPort());
        assertNull(GitHubDownloader.resolveProxy(settings, "git.internal.example.org"));
        assertNull(GitHubDownloader.resolveProxy(settings, "localhost"));
        assertNull(GitHubDownloader.resolveProxy(new Settings(), "api.github.com"));
    }

    @Test
    public void testNonProxyHostsAreCaseInsensitive() {
        Settings settings = new Settings();
        settings.addProxy(newProxy("proxy.example.org", 3128, "LocalHost|*.Internal.Example.org"));

        assertNull(GitHubDownloader.resolveProxy(settings, "localhost"));
        assertNull(GitHubDownloader.resolveProxy(settings, "GIT.INTERNAL.example.org"));
    }

    @Test
    public void testHttpsProxyIsPreferred() {
        Settings settings = new Settings();
        settings.addProxy(newProxy("http-proxy.example.org", 3128, null));
        org.apache.maven.settings.Proxy https = newProxy("https-proxy.example.org", 3129, null);
        https.setId("https-proxy");
        https.setProtocol("https");
        settings.addProxy(https);
        org.apache.maven.settings.Proxy inactive = newProxy("inactive.example.org", 1, null);
        inactive.setProtocol("https");
        inactive.setActive(false);
        settings.addProxy(inactive);

        java.net.Proxy proxy = GitHubDownloader.resolveProxy(settings, "api.github.com");

        assertEquals("https-proxy.example.org", ((InetSocketAddress) proxy.address()).getHostString());
        assertEquals(3129, ((InetSocketAddress) proxy.address()).getPort());
    }

    @Test
    public void testFirstActiveProxyIsFallback() {
        Settings settings = new Settings();
        org.apache.maven.settings.Proxy inactive = newProxy("inactive.example.org", 1, null);
        inactive.setActive(false);
        settings.addProxy(inactive);
        settings.addProxy(newProxy("first.example.org", 3128, null));
        settings.addProxy(newProxy("second.example.org", 3129, null));

        java.net.Proxy proxy = GitHubDownloader.resolveProxy(settings, "api.github.com");

        assertEquals("first.example.org", ((InetSocketAddress) proxy.address()).getHostString());
    }

    @Test
    public void testRequestsGoThroughConfiguredProxy() throws Exception {
        try (ServerSocket proxyServer = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            Settings settings = new Settings();
            settings.addProxy(newProxy("127.0.0.1", proxyServer.getLocalPort(), null));
            IssueManagement issueManagement = new IssueManagement();
            issueManagement.setUrl("http://github.example.invalid/owner/repo/issues");
            GitHubDownloader downloader = newGitHubDownloader(issueManagement);
            downloader.configureProxy(settings, mock(Log.class));

            ExecutorService executor = Executors.newSingleThreadExecutor();
            try {
                Future<String> requestLine = executor.submit(() -> {
                    try (Socket socket = proxyServer.accept()) {
                        BufferedReader reader = new BufferedReader(
                                new InputStreamReader(socket.getInputStream(), StandardCharsets.ISO_8859_1));
                        String line = reader.readLine();
                        socket.getOutputStream()
                                .write("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\n\r\n"
                                        .getBytes(StandardCharsets.ISO_8859_1));
                        return line;
                    }
                });
                assertThrows(IOException.class, downloader::getIssueList);
                assertTrue(
                        requestLine.get(10, TimeUnit.SECONDS).contains("http://github.example.invalid"),
                        "request was not sent to the proxy");
            } finally {
                executor.shutdownNow();
            }
        }
    }

    @Test
    public void testConfiguredGithubHostIsHonoredInNonProxyHosts() throws Exception {
        Settings settings = new Settings();
        settings.addProxy(newProxy("proxy.example.org", 3128, "github.com"));

        IssueManagement issueManagement = new IssueManagement();
        issueManagement.setUrl("https://github.com/owner/repo/issues");
        GitHubDownloader downloader = newGitHubDownloader(issueManagement);

        assertNull(downloader.configuredProxy(settings));
    }

    private static org.apache.maven.settings.Proxy newProxy(String host, int port, String nonProxyHosts) {
        org.apache.maven.settings.Proxy proxy = new org.apache.maven.settings.Proxy();
        proxy.setId("test-proxy");
        proxy.setActive(true);
        proxy.setProtocol("http");
        proxy.setHost(host);
        proxy.setPort(port);
        proxy.setNonProxyHosts(nonProxyHosts);
        return proxy;
    }

    private Server newServer(String id) {
        Server server = new Server();
        server.setId(id);
        server.setUsername("some-user");
        server.setPassword("Sup3rSecret");
        return server;
    }

    private GitHubDownloader newGitHubDownloader(IssueManagement issueManagement) throws IOException {
        MavenProject mavenProject = new MavenProject();
        mavenProject.setIssueManagement(issueManagement);
        return new GitHubDownloader(mavenProject, true, false);
    }

    private IssueManagement newGitHubIssueManagement() {
        IssueManagement issueManagement = new IssueManagement();
        issueManagement.setSystem("GitHub");
        issueManagement.setUrl("https://github.com/dadoonet/spring-elasticsearch/issues/");
        return issueManagement;
    }
}

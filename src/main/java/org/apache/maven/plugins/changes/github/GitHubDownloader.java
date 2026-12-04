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

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.MalformedURLException;
import java.net.Proxy;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.apache.maven.plugin.logging.Log;
import org.apache.maven.plugins.changes.issues.Issue;
import org.apache.maven.project.MavenProject;
import org.apache.maven.settings.Server;
import org.apache.maven.settings.Settings;
import org.apache.maven.settings.building.SettingsProblem;
import org.apache.maven.settings.crypto.DefaultSettingsDecryptionRequest;
import org.apache.maven.settings.crypto.SettingsDecrypter;
import org.apache.maven.settings.crypto.SettingsDecryptionResult;
import org.kohsuke.github.GHIssue;
import org.kohsuke.github.GHIssueState;
import org.kohsuke.github.GHLabel;
import org.kohsuke.github.GitHubBuilder;

/**
 * @since 2.8
 */
public class GitHubDownloader {

    /**
     * The github client.
     */
    private GitHubBuilder client;

    /**
     * The host the GitHub API requests are sent to.
     */
    private String apiHost;

    /**
     * The host configured in the issue management URL.
     */
    private String githubHost;

    /**
     * A boolean to indicate if we should include open issues as well
     */
    private boolean includeOpenIssues;

    /**
     * A boolean to indicate if we should only include issues with milestones
     */
    private boolean onlyMilestoneIssues;

    /**
     * The owner/organization of the github repo.
     */
    private String githubOwner;

    /**
     * The name of the github repo.
     */
    private String githubRepo;

    /**
     * The url to the github repo's issue management
     */
    private String githubIssueURL;

    public GitHubDownloader(MavenProject project, boolean includeOpenIssues, boolean onlyMilestoneIssues)
            throws IOException {
        this.includeOpenIssues = includeOpenIssues;
        this.onlyMilestoneIssues = onlyMilestoneIssues;

        URL githubURL = new URL(project.getIssueManagement().getUrl());
        this.githubHost = githubURL.getHost();

        // The githubclient prefers to connect to 'github.com' using the api domain, unlike github enterprise
        // which can connect fine using its domain, so for github.com use empty constructor
        if (githubURL.getHost().equalsIgnoreCase("github.com")) {
            this.apiHost = "api.github.com";
            this.client = new GitHubBuilder();
        } else {
            this.apiHost = githubURL.getHost();
            this.client = new GitHubBuilder()
                    .withEndpoint(githubURL.getProtocol() + "://" + githubURL.getHost()
                            + (githubURL.getPort() == -1 ? "" : ":" + githubURL.getPort()));
        }

        this.githubIssueURL = project.getIssueManagement().getUrl();
        if (!this.githubIssueURL.endsWith("/")) {
            this.githubIssueURL = this.githubIssueURL + "/";
        }

        String urlPath = githubURL.getPath();
        if (urlPath.startsWith("/")) {
            urlPath = urlPath.substring(1);
        }

        if (urlPath.endsWith("/")) {
            urlPath = urlPath.substring(0, urlPath.length() - 2);
        }

        String[] urlPathParts = urlPath.split("/");

        if (urlPathParts.length != 3) {
            throw new MalformedURLException(
                    "GitHub issue management URL must look like, " + "[GITHUB_DOMAIN]/[OWNER]/[REPO]/issues");
        }

        this.githubOwner = urlPathParts[0];
        this.githubRepo = urlPathParts[1];
    }

    /**
     * Routes the GitHub API requests through the active proxy of the Maven settings, unless the configured GitHub host
     * or the API host matches the proxy's {@code nonProxyHosts}. Proxy credentials are not supported: the proxy is used
     * without authentication and a warning is logged when the settings define a username.
     *
     * @param settings the Maven settings
     * @param log the log
     */
    public void configureProxy(Settings settings, Log log) {
        Proxy proxy = configuredProxy(settings);
        if (proxy == null) {
            return;
        }
        org.apache.maven.settings.Proxy configured = selectProxy(settings);
        if (configured.getUsername() != null && !configured.getUsername().isEmpty()) {
            log.warn("Credentials of proxy [" + configured.getId()
                    + "] configured in settings.xml are not supported for the GitHub report, connecting without them");
        }
        client.withProxy(proxy);
    }

    Proxy configuredProxy(Settings settings) {
        return resolveProxy(settings, apiHost, githubHost);
    }

    /**
     * Returns the {@link Proxy} to use for the given hosts, or {@code null} when no proxy is active or any of the hosts
     * is excluded by the proxy's {@code nonProxyHosts}.
     */
    static Proxy resolveProxy(Settings settings, String... hosts) {
        org.apache.maven.settings.Proxy active = selectProxy(settings);
        if (active == null) {
            return null;
        }
        for (String host : hosts) {
            if (isNonProxyHost(host, active.getNonProxyHosts())) {
                return null;
            }
        }
        Proxy.Type type = active.getProtocol() != null
                        && active.getProtocol().toLowerCase(Locale.ROOT).startsWith("socks")
                ? Proxy.Type.SOCKS
                : Proxy.Type.HTTP;
        return new Proxy(type, new InetSocketAddress(active.getHost(), active.getPort()));
    }

    /**
     * Selects the active proxy with host whose protocol is {@code https}, as the GitHub API is served over HTTPS, and
     * falls back to the first active proxy with a host.
     */
    private static org.apache.maven.settings.Proxy selectProxy(Settings settings) {
        if (settings == null) {
            return null;
        }
        org.apache.maven.settings.Proxy first = null;
        for (org.apache.maven.settings.Proxy candidate : settings.getProxies()) {
            if (!candidate.isActive()
                    || candidate.getHost() == null
                    || candidate.getHost().isEmpty()) {
                continue;
            }
            if ("https".equalsIgnoreCase(candidate.getProtocol())) {
                return candidate;
            }
            if (first == null) {
                first = candidate;
            }
        }
        return first;
    }

    private static boolean isNonProxyHost(String host, String nonProxyHosts) {
        if (nonProxyHosts == null || nonProxyHosts.isEmpty()) {
            return false;
        }
        // same format as the http.nonProxyHosts system property: '|' separated, '*' wildcard
        String lowerHost = host.toLowerCase(Locale.ROOT);
        for (String pattern : nonProxyHosts.split("[|,]")) {
            pattern = pattern.trim().toLowerCase(Locale.ROOT);
            if (!pattern.isEmpty()
                    && lowerHost.matches(Arrays.stream(pattern.split("\\*", -1))
                            .map(Pattern::quote)
                            .collect(Collectors.joining(".*")))) {
                return true;
            }
        }
        return false;
    }

    protected Issue createIssue(GHIssue githubIssue) throws IOException {
        Issue issue = new Issue();

        issue.setKey(String.valueOf(githubIssue.getNumber()));
        issue.setId(String.valueOf(githubIssue.getNumber()));

        issue.setLink(this.githubIssueURL + githubIssue.getNumber());

        issue.setCreated(githubIssue.getCreatedAt());

        issue.setUpdated(githubIssue.getUpdatedAt());

        if (githubIssue.getAssignee() != null) {
            if (githubIssue.getAssignee().getName() != null) {
                issue.setAssignee(githubIssue.getAssignee().getName());
            } else {
                issue.setAssignee(githubIssue.getAssignee().getLogin());
            }
        }

        issue.setSummary(githubIssue.getTitle());

        if (githubIssue.getMilestone() != null) {
            issue.addFixVersion(githubIssue.getMilestone().getTitle());
        }

        issue.setReporter(githubIssue.getUser().getLogin());

        issue.setStatus(githubIssue.getState().name());

        final Collection<GHLabel> labels = githubIssue.getLabels();
        if (labels != null && !labels.isEmpty()) {
            issue.setType(labels.stream().findAny().get().getName());
        }

        return issue;
    }

    public List<Issue> getIssueList() throws IOException {
        List<Issue> issueList = new ArrayList<>();

        if (includeOpenIssues) {
            final List<GHIssue> openIssues =
                    client.build().getRepository(githubOwner + "/" + githubRepo).getIssues(GHIssueState.OPEN);
            for (final GHIssue issue : openIssues) {
                if (!onlyMilestoneIssues || issue.getMilestone() != null) {
                    issueList.add(createIssue(issue));
                }
            }
        }

        final List<GHIssue> closedIssues =
                client.build().getRepository(githubOwner + "/" + githubRepo).getIssues(GHIssueState.CLOSED);

        for (final GHIssue issue : closedIssues) {
            if (!onlyMilestoneIssues || issue.getMilestone() != null) {
                issueList.add(createIssue(issue));
            }
        }

        return issueList;
    }

    public void configureAuthentication(
            SettingsDecrypter decrypter, String githubAPIServerId, Settings settings, Log log) {
        boolean configured = false;

        List<Server> servers = settings.getServers();

        for (Server server : servers) {
            if (server.getId().equals(githubAPIServerId)) {
                SettingsDecryptionResult result = decrypter.decrypt(new DefaultSettingsDecryptionRequest(server));
                for (SettingsProblem problem : result.getProblems()) {
                    log.error(problem.getMessage(), problem.getException());
                }
                server = result.getServer();
                String password = server.getPassword();
                client.withJwtToken(password);

                configured = true;
                break;
            }
        }

        if (!configured) {
            log.warn("Can't find server id [" + githubAPIServerId + "] configured in settings.xml");
        }
    }
}

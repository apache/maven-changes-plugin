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
package org.apache.maven.plugins.changes;

import java.io.File;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;

import org.apache.maven.doxia.sink.impl.Xhtml5BaseSink;
import org.apache.maven.plugin.logging.Log;
import org.apache.maven.plugin.logging.SystemStreamLog;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Renders the changes report to a Doxia sink and checks the generated markup.
 */
public class ChangesReportRendererTest {

    private static String render(String changesXml, String system, String url, Map<String, String> links) {
        StringWriter out = new StringWriter();
        Xhtml5BaseSink sink = new Xhtml5BaseSink(out);
        ChangesXML xml = new ChangesXML(new File(changesXml), new SystemStreamLog());
        ChangesReportRenderer renderer =
                new ChangesReportRenderer(sink, ResourceBundle.getBundle("changes-report", Locale.ENGLISH), xml);
        renderer.setIssueLinksPerSystem(links);
        renderer.setSystem(system);
        renderer.setUrl(url);
        renderer.setTeam("team.html");
        renderer.setAddActionDate(true);
        renderer.setEscapeText(true);
        renderer.render();
        return out.toString();
    }

    @Test
    public void testIssueLinksPerSystemWithConfiguredSystem() {
        Map<String, String> links = new HashMap<>();
        links.put("jira", "http://myjira/browse/%ISSUE%");
        links.put("qc", "http://localhost/%ISSUE%");

        String html = render("src/test/unit/report/system-changes.xml", "jira", "http://localhost", links);

        assertTrue(html.contains("href=\"http://myjira/browse/MCHANGES-88\""), html);
        assertTrue(html.contains("href=\"http://localhost/1212\""), html);
        assertTrue(html.contains("2008-01-01"), "action date missing");
    }

    @Test
    public void testIssueLinksPerSystemWithoutIssueManagement() {
        Map<String, String> links = new HashMap<>();
        links.put("default", "http://myjira/browse/%ISSUE%");
        links.put("qc", "http://localhost/%ISSUE%");
        links.put("redmine", "http://www.redmine.org/show/issue/%ISSUE%");

        String html = render("src/test/unit/report/system-changes.xml", null, null, links);

        assertTrue(html.contains("href=\"http://myjira/browse/MCHANGES-88\""), html);
        assertTrue(html.contains("href=\"http://localhost/1212\""), html);
        assertTrue(html.contains("href=\"http://www.redmine.org/show/issue/88\""), html);
        assertTrue(html.contains("2008-01-01"), "action date missing");
    }

    @Test
    public void testNoLinkForSystemWithoutTemplate() {
        String html = render("src/test/unit/report/system-changes.xml", null, null, new HashMap<>());

        assertFalse(html.contains("href=\"http://myjira"), html);
        assertFalse(html.contains("href=\"http://localhost/1212\""), html);
        assertTrue(html.contains("MCHANGES-88"), html);
    }

    private static final String TEAM_FIXTURE = "src/test/unit/report/system-changes.xml";

    /** Collects warnings in a list. */
    private static final class WarnLog extends SystemStreamLog {
        final List<String> warnings = new ArrayList<>();

        @Override
        public void warn(CharSequence content) {
            warnings.add(content.toString());
        }
    }

    private static String renderTeam(String team, List<String> developerIds, Log log) {
        StringWriter out = new StringWriter();
        Xhtml5BaseSink sink = new Xhtml5BaseSink(out);
        ChangesXML xml = new ChangesXML(new File(TEAM_FIXTURE), new SystemStreamLog());
        ChangesReportRenderer renderer =
                new ChangesReportRenderer(sink, ResourceBundle.getBundle("changes-report", Locale.ENGLISH), xml);
        renderer.setIssueLinksPerSystem(new HashMap<>());
        renderer.setTeam(team);
        renderer.setDeveloperIds(developerIds);
        renderer.setLog(log);
        renderer.setEscapeText(true);
        renderer.render();
        return out.toString();
    }

    @Test
    public void testDeveloperIdIsLinkedToTeam() {
        WarnLog log = new WarnLog();

        String html = renderTeam("team.html", Arrays.asList("me", "jruiz", "TheOneAndOnly"), log);

        assertTrue(html.contains("href=\"team.html#me\""), html);
        assertTrue(html.contains("href=\"team.html#jruiz\""), html);
        assertTrue(html.contains("href=\"team.html#TheOneAndOnly\""), html);
        assertTrue(log.warnings.isEmpty(), log.warnings.toString());
    }

    @Test
    public void testUnknownDeveloperIdsLinkEveryDev() {
        WarnLog log = new WarnLog();

        String html = renderTeam("team.html", null, log);

        assertTrue(html.contains("href=\"team.html#me\""), html);
        assertTrue(html.contains("href=\"team.html#jruiz\""), html);
        assertTrue(log.warnings.isEmpty(), log.warnings.toString());
    }

    @Test
    public void testCustomTeamPageLinksEveryDev() {
        WarnLog log = new WarnLog();

        String html = renderTeam("https://example.org/committers.html", Arrays.asList("someone"), log);

        assertTrue(html.contains("href=\"https://example.org/committers.html#me\""), html);
        assertTrue(html.contains("href=\"https://example.org/committers.html#jruiz\""), html);
        assertTrue(log.warnings.isEmpty(), log.warnings.toString());
    }

    @Test
    public void testUnknownDeveloperIsPlainTextWithSingleWarning() {
        WarnLog log = new WarnLog();

        // "me" is used by four actions, "TheOneAndOnly" and "jruiz" are not developers
        String html = renderTeam("team.html", Arrays.asList("someone"), log);

        assertFalse(html.contains("href=\"team.html#me\""), html);
        assertFalse(html.contains("href=\"team.html#jruiz\""), html);
        assertTrue(html.contains("jruiz"), html);
        assertEquals(3, log.warnings.size(), log.warnings.toString());
        assertEquals(1, log.warnings.stream().filter(w -> w.contains("'me'")).count(), log.warnings.toString());
        assertTrue(log.warnings.get(0).contains("not a developer id in the POM"), log.warnings.toString());
    }

    @Test
    public void testMixedDevelopersLinkOnlyKnownIds() {
        WarnLog log = new WarnLog();

        String html = renderTeam("team.html", Arrays.asList("me"), log);

        assertTrue(html.contains("href=\"team.html#me\""), html);
        assertFalse(html.contains("href=\"team.html#jruiz\""), html);
        assertEquals(2, log.warnings.size(), log.warnings.toString());
    }

    @Test
    public void testNoTeamNeverLinksOrWarns() {
        WarnLog log = new WarnLog();

        String html = renderTeam("none", Arrays.asList("someone"), log);

        assertFalse(html.contains("team.html#"), html);
        assertTrue(html.contains("jruiz"), html);
        assertTrue(log.warnings.isEmpty(), log.warnings.toString());
    }

    @Test
    public void testScopeIsRenderedAsPrefix() {
        String html = render("src/test/unit/scope/scoped-changes.xml", null, null, new HashMap<>());
        assertTrue(html.contains("core: Added a scoped action."), html);
        assertFalse(html.contains("null:"), html);
        assertTrue(html.contains("Fixed an unscoped action."), html);
    }

    @Test
    public void testGitHubUrlWithAndWithoutTrailingSlash() {
        Map<String, String> links = new HashMap<>();
        links.put("github", "%URL%/%ISSUE%");
        for (String url : new String[] {"https://github.com/o/r/issues", "https://github.com/o/r/issues/"}) {
            String html = render("src/test/unit/report/system-changes.xml", "github", url, links);
            assertTrue(html.contains("href=\"https://github.com/o/r/issues/MCHANGES-88\""), url + ": " + html);
        }
    }

    @Test
    public void testJiraUrlStillDropsProjectKey() {
        Map<String, String> links = new HashMap<>();
        links.put("jira", "%URL%/%ISSUE%");
        String html = render(
                "src/test/unit/report/system-changes.xml", "jira", "https://jira.example.com/browse/PROJ", links);
        assertTrue(html.contains("href=\"https://jira.example.com/browse/MCHANGES-88\""), html);
    }
}

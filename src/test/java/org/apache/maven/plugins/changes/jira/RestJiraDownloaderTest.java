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

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.MojoFailureException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RestJiraDownloaderTest {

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
}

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
package org.apache.maven.plugins.changes.issues;

import java.util.ArrayList;
import java.util.List;

import org.apache.maven.plugin.MojoExecutionException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Tests for the IssueUtils class.
 *
 * @author Dennis Lundberg
 * @version $Id$
 * @since 2.4
 */
public class IssueUtilsTest {
    @Test
    public void testFilterIssuesWithVersionPrefix() {
        Issue issue1;
        issue1 = new Issue();
        issue1.setId("1");
        issue1.addFixVersion("myPrefix-1.0");

        Issue issue2;
        issue2 = new Issue();
        issue2.setId("2");
        issue2.addFixVersion("1.0");

        List<Issue> issueList = new ArrayList<>();
        issueList.add(issue1);
        issueList.add(issue2);

        List<Issue> filteredIssues;
        try {
            filteredIssues = IssueUtils.filterIssuesWithVersionPrefix(issueList, null);
            assertEquals(2, filteredIssues.size());

            filteredIssues = IssueUtils.filterIssuesWithVersionPrefix(issueList, "");
            assertEquals(2, filteredIssues.size());

            filteredIssues = IssueUtils.filterIssuesWithVersionPrefix(issueList, "myPrefix-");
            assertEquals(1, filteredIssues.size());
        } catch (MojoExecutionException e) {
            fail(e.getMessage());
        }

        try {
            IssueUtils.filterIssuesWithVersionPrefix(issueList, "yourPrefix-");
            fail("No issues should be found.");
        } catch (MojoExecutionException e) {
            // Expected
        }
    }

    @Test
    public void testGetIssuesForVersionSnapshotSuffix() {
        Issue released = new Issue();
        released.setId("1");
        released.addFixVersion("1.0");

        Issue snapshot = new Issue();
        snapshot.setId("2");
        snapshot.addFixVersion("1.0-SNAPSHOT");

        List<Issue> issues = new ArrayList<>();
        issues.add(released);
        issues.add(snapshot);

        List<Issue> stripped = IssueUtils.getIssuesForVersion(issues, "1.0-SNAPSHOT");
        assertEquals(1, stripped.size());
        assertEquals("1", stripped.get(0).getId());

        List<Issue> kept = IssueUtils.getIssuesForVersion(issues, "1.0-SNAPSHOT", true);
        assertEquals(1, kept.size());
        assertEquals("2", kept.get(0).getId());
    }
}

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
package org.apache.maven.plugins.changes.announcement;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.apache.maven.api.plugin.testing.InjectMojo;
import org.apache.maven.api.plugin.testing.MojoParameter;
import org.apache.maven.api.plugin.testing.MojoTest;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.logging.Log;
import org.codehaus.plexus.util.FileUtils;
import org.junit.jupiter.api.Test;

import static org.apache.maven.api.plugin.testing.MojoExtension.getBasedir;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * @author Olivier Lamy
 * @version $Id$
 */
@MojoTest
public class AnnouncementMojoTest {
    @InjectMojo(goal = "announcement-generate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/announce-changes.xml")
    @MojoParameter(name = "announcementDirectory", value = "target/test")
    @MojoParameter(name = "version", value = "1.1")
    @MojoParameter(name = "template", value = "announcement.vm")
    @MojoParameter(
            name = "templateDirectory",
            value = "src/main/resources/org/apache/maven/plugins/changes/announcement/")
    @MojoParameter(name = "introduction", value = "Nice library")
    @Test
    public void testAnnounceGeneration(AnnouncementMojo mojo) throws Exception {
        File announcementDirectory = prepareAnnouncementDirectory();
        mojo.execute();

        String result =
                new String(Files.readAllBytes(announcementDirectory.toPath().resolve("announcement.vm")));

        assertContains("Nice library", result);
        assertContains("Changes in this version include:", result);
        assertContains("New features:", result);
        assertContains("o Added additional documentation on how to configure the plugin.", result);
        assertContains("Fixed Bugs:", result);
        assertContains("o Enable retrieving component-specific issues.  Issue: MCHANGES-88.", result);
        assertContains("Changes:", result);
        assertContains("o Handle different issue systems.", result);
        assertContains("o Updated dependencies.", result);
        assertContains("Removed:", result);
        assertContains("o The element type \" link \" must be terminated by the matching end-tag.", result);
        assertContains("Deleted the erroneous code.", result);
    }

    @InjectMojo(goal = "announcement-generate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/check/snapshot-changes.xml")
    @MojoParameter(name = "announcementDirectory", value = "target/test-snapshot-entry")
    @MojoParameter(name = "version", value = "1.0")
    @MojoParameter(name = "template", value = "announcement.vm")
    @MojoParameter(
            name = "templateDirectory",
            value = "src/main/resources/org/apache/maven/plugins/changes/announcement/")
    @Test
    public void testSnapshotEntryIsAnnouncedWithWarning(AnnouncementMojo mojo) throws Exception {
        File dir = new File(getBasedir(), "target/test-snapshot-entry");
        FileUtils.deleteDirectory(dir);
        Log log = mock(Log.class);
        mojo.setLog(log);

        mojo.execute();

        verify(log).warn("No release '1.0' found, announcing '1.0-SNAPSHOT'. Rename it before the release.");
        assertTrue(new File(dir, "announcement.vm").isFile());
    }

    @InjectMojo(goal = "announcement-generate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/announce-changes.xml")
    @MojoParameter(name = "announcementDirectory", value = "target/test-custom-template")
    @MojoParameter(name = "version", value = "1.1")
    @MojoParameter(name = "finalName", value = "maven-changes-plugin-test-1.1")
    @MojoParameter(name = "template", value = "test-announce.vm")
    @MojoParameter(name = "templateDirectory", value = "src/test/unit/announce-custom")
    @MojoParameter(name = "introduction", value = "Test Announcement Custom template")
    @Test
    public void testCustomTemplate(AnnouncementMojo mojo) throws Exception {
        File dir = new File(getBasedir(), "target/test-custom-template");
        FileUtils.deleteDirectory(dir);
        dir.mkdirs();

        mojo.execute();

        String result =
                new String(Files.readAllBytes(dir.toPath().resolve("test-announce.vm")), StandardCharsets.UTF_8);
        assertTrue(result.contains("maven-changes-plugin-test-1.1 release"), result);
        assertTrue(result.contains("Test Announcement Custom template"), result);
        assertTrue(result.contains("Document: Changes report Project by Mr Zloug <zloug@toto.com>"), result);
        assertFalse(result.contains("$"), "unresolved velocity reference in: " + result);
    }

    @InjectMojo(goal = "announcement-generate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/does-not-exist.xml")
    @MojoParameter(name = "announcementDirectory", value = "target/test-no-releases")
    @MojoParameter(name = "version", value = "1.1")
    @Test
    public void testNoReleasesFailsByDefault(AnnouncementMojo mojo) {
        MojoExecutionException error = assertThrows(MojoExecutionException.class, mojo::execute);
        assertTrue(error.getMessage().contains("No releases found"), error.getMessage());
    }

    @InjectMojo(goal = "announcement-generate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/does-not-exist.xml")
    @MojoParameter(name = "announcementDirectory", value = "target/test-no-releases")
    @MojoParameter(name = "version", value = "1.1")
    @MojoParameter(name = "failIfNoReleases", value = "false")
    @Test
    public void testNoReleasesSkippedWhenNotFailing(AnnouncementMojo mojo) throws Exception {
        File dir = new File(getBasedir(), "target/test-no-releases");
        FileUtils.deleteDirectory(dir);

        mojo.execute();

        assertFalse(dir.exists() && dir.list().length > 0, "no announcement must be generated");
    }

    @InjectMojo(goal = "announcement-generate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/announce-changes.xml")
    @MojoParameter(name = "announcementDirectory", value = "target/test")
    @MojoParameter(name = "version", value = "1.1")
    @MojoParameter(name = "finalName", value = "maven-changes-plugin-test-1.1")
    @MojoParameter(name = "template", value = "null-replace.vm")
    @MojoParameter(
            name = "templateDirectory",
            value = "src/test/resources/org/apache/maven/plugins/changes/announcement")
    @Test
    public void testTemplateErrorNamesTemplate(AnnouncementMojo mojo) throws Exception {
        prepareAnnouncementDirectory();
        MojoExecutionException error = assertThrows(MojoExecutionException.class, mojo::execute);
        assertTrue(error.getMessage().contains("null-replace.vm"), error.getMessage());
        assertTrue(error.getMessage().contains("method 'replace' on reference '$finalName'"), error.getMessage());
        assertTrue(error.getMessage().contains("[line "), error.getMessage());
        assertTrue(error.getMessage().contains("NullPointerException"), error.getMessage());
    }

    @InjectMojo(goal = "announcement-generate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/announce-changes.xml")
    @MojoParameter(name = "announcementDirectory", value = "target/test")
    @MojoParameter(name = "version", value = "1.1")
    @MojoParameter(name = "issueManagementSystems", value = "changes.xml,Trac")
    @Test
    public void testTracIsRejected(AnnouncementMojo mojo) {
        MojoExecutionException error = assertThrows(MojoExecutionException.class, mojo::execute);
        assertTrue(error.getMessage().contains("Trac is no longer supported"), error.getMessage());
    }

    private File prepareAnnouncementDirectory() throws IOException {
        File announcementDirectory = new File(getBasedir(), "target/test");

        if (announcementDirectory.exists()) {
            FileUtils.deleteDirectory(announcementDirectory);
            announcementDirectory.mkdirs();
        } else {
            announcementDirectory.mkdirs();
        }
        return announcementDirectory;
    }

    private static void assertContains(String content, String announce) {
        assertTrue(announce.indexOf(content) >= 1);
    }
}

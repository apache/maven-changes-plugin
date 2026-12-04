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

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;

import org.apache.maven.api.plugin.testing.InjectMojo;
import org.apache.maven.api.plugin.testing.MojoParameter;
import org.apache.maven.api.plugin.testing.MojoTest;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.changes.AbstractChangesMojo;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@MojoTest
class AnnouncementMailMojoTest {

    @InjectMojo(goal = "announcement-mail", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "runOnlyAtExecutionRoot", value = "true")
    @MojoParameter(name = "basedir", value = "/not/the/execution/root")
    @Test
    void notConfiguredIsSkippedOutsideExecutionRoot(AnnouncementMailMojo mojo) throws Exception {
        Field field = AbstractChangesMojo.class.getDeclaredField("mavenSession");
        field.setAccessible(true);
        MavenSession session = (MavenSession) field.get(mojo);
        when(session.getExecutionRootDirectory()).thenReturn("/the/execution/root");
        assertDoesNotThrow(mojo::execute);
    }

    @InjectMojo(goal = "announcement-mail", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "smtpHost", value = "localhost")
    @Test
    void toAddressesAreRequiredWhenRunning(AnnouncementMailMojo mojo) {
        MojoExecutionException e = assertThrows(MojoExecutionException.class, mojo::execute);
        assertTrue(e.getMessage().contains("toAddresses"), e.getMessage());
    }

    @InjectMojo(goal = "announcement-mail", pom = "src/test/unit/plugin-config.xml")
    @Test
    void smtpHostIsRequiredWhenRunning(AnnouncementMailMojo mojo) {
        mojo.setToAddresses(Collections.<Object>singletonList("dev@example.org"));
        MojoExecutionException e = assertThrows(MojoExecutionException.class, mojo::execute);
        assertTrue(e.getMessage().contains("smtpHost"), e.getMessage());
    }

    /**
     * Maven validates required parameters from the plugin descriptor in every module, before execute() runs, so
     * these two must not be required for runOnlyAtExecutionRoot to be usable.
     */
    @Test
    void descriptorDoesNotRequireToAddressesAndSmtpHost() throws Exception {
        Path descriptor = Paths.get("target/classes/META-INF/maven/plugin.xml");
        String xml = new String(Files.readAllBytes(descriptor), StandardCharsets.UTF_8);
        String mojo = xml.substring(xml.indexOf("<goal>announcement-mail</goal>"));
        mojo = mojo.substring(0, mojo.indexOf("</mojo>"));
        for (String name : new String[] {"toAddresses", "smtpHost"}) {
            int start = mojo.indexOf("<name>" + name + "</name>");
            assertTrue(start >= 0, name);
            String parameter = mojo.substring(start, mojo.indexOf("</parameter>", start));
            assertTrue(parameter.contains("<required>false</required>"), name + " must not be required");
        }
    }
}

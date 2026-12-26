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

import org.apache.maven.api.plugin.testing.InjectMojo;
import org.apache.maven.api.plugin.testing.MojoParameter;
import org.apache.maven.api.plugin.testing.MojoTest;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugin.logging.Log;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * @author Dennis Lundberg
 * @version $Id$
 * @since 2.4
 */
@MojoTest
public class ChangesCheckMojoTest {
    @Test
    public void testIsValidDate() {
        String pattern;

        // null pattern
        pattern = null;
        assertFalse(ChangesCheckMojo.isValidDate(null, pattern));
        assertFalse(ChangesCheckMojo.isValidDate("", pattern));
        assertFalse(ChangesCheckMojo.isValidDate("2010-12-16", pattern));
        assertFalse(ChangesCheckMojo.isValidDate("pending", pattern));

        // empty pattern
        pattern = "";
        assertFalse(ChangesCheckMojo.isValidDate(null, pattern));
        assertFalse(ChangesCheckMojo.isValidDate("", pattern));
        assertFalse(ChangesCheckMojo.isValidDate("2010-12-16", pattern));
        assertFalse(ChangesCheckMojo.isValidDate("pending", pattern));

        // valid pattern
        pattern = "yyyy-MM-dd";
        assertFalse(ChangesCheckMojo.isValidDate(null, pattern));
        assertFalse(ChangesCheckMojo.isValidDate("", pattern));
        assertFalse(ChangesCheckMojo.isValidDate("2010-DD-MM", pattern));
        assertTrue(ChangesCheckMojo.isValidDate("2010-12-16", pattern));
        assertFalse(ChangesCheckMojo.isValidDate("pending", pattern));
    }

    @Test
    public void testIsValidateWithLocale() {
        String pattern;
        String locale = null;

        // null locale
        pattern = "yyyy-MM-dd";
        assertFalse(ChangesCheckMojo.isValidDate(null, pattern, locale));
        assertFalse(ChangesCheckMojo.isValidDate("", pattern, locale));
        assertTrue(ChangesCheckMojo.isValidDate("2010-12-06", pattern, locale));
        assertFalse(ChangesCheckMojo.isValidDate("pending", pattern, locale));

        // unknown locale specified, should use default locale
        locale = "ab_CD";
        assertFalse(ChangesCheckMojo.isValidDate(null, pattern, locale));
        assertFalse(ChangesCheckMojo.isValidDate("", pattern, locale));
        assertTrue(ChangesCheckMojo.isValidDate("2010-12-06", pattern, locale));
        assertFalse(ChangesCheckMojo.isValidDate("pending", pattern, locale));

        // pattern with months as number
        pattern = "yyyy-MM-dd";

        // Czech locale
        locale = "cs_CZ";
        assertFalse(ChangesCheckMojo.isValidDate(null, pattern, locale));
        assertFalse(ChangesCheckMojo.isValidDate("", pattern, locale));
        assertTrue(ChangesCheckMojo.isValidDate("2010-12-06", pattern, locale));
        assertFalse(ChangesCheckMojo.isValidDate("pending", pattern, locale));

        // English locale
        locale = "en_US";
        assertFalse(ChangesCheckMojo.isValidDate(null, pattern, locale));
        assertFalse(ChangesCheckMojo.isValidDate("", pattern, locale));
        assertTrue(ChangesCheckMojo.isValidDate("2010-12-06", pattern, locale));
        assertFalse(ChangesCheckMojo.isValidDate("pending", pattern, locale));

        // pattern with months as text
        pattern = "dd MMM yyyy";

        // English locale
        locale = "en_US";
        assertFalse(ChangesCheckMojo.isValidDate(null, pattern, locale));
        assertFalse(ChangesCheckMojo.isValidDate("", pattern, locale));
        assertTrue(ChangesCheckMojo.isValidDate("06 Dec 2010", pattern, locale));
        assertFalse(ChangesCheckMojo.isValidDate("pending", pattern, locale));
    }

    // In JDK 9, the Unicode Consortium's Common Locale Data Repository (CLDR) data is enabled as the default locale
    // data,
    //   so that you can use standard locale data without any further action.
    // In JDK 8, although CLDR locale data is bundled with the JRE, it isn’t enabled by default.
    // source: https://docs.oracle.com/javase/9/migrate/toc.htm#JSMIG-GUID-A20F2989-BFA9-482D-8618-6CBB4BAAE310
    @Test
    public void testCompat() {
        // @TODO fix for Java 9+
        // System.setProperty( "java.locale.providers", "COMPAT,CLDR" ) is not picked up...
        assumeTrue(System.getProperty("java.version").startsWith("1."));

        // pattern with months as text
        String pattern = "dd MMM yyyy";

        String originalJavaLocaleProviders = null;
        if (!System.getProperty("java.version").startsWith("1.")) {
            originalJavaLocaleProviders = System.setProperty("java.locale.providers", "COMPAT,CLDR");
        }
        try {
            // Czech locale
            String locale = "cs_CZ";
            assertFalse(ChangesCheckMojo.isValidDate(null, pattern, locale));
            assertFalse(ChangesCheckMojo.isValidDate("", pattern, locale));
            assertTrue(ChangesCheckMojo.isValidDate("06 XII 2010", pattern, locale));
            assertFalse(ChangesCheckMojo.isValidDate("pending", pattern, locale));
        } finally {
            if (originalJavaLocaleProviders != null) {
                System.setProperty("java.locale.providers", originalJavaLocaleProviders);
            } else {
                System.clearProperty("java.locale.providers");
            }
        }
    }

    private static final String POM = "src/test/unit/plugin-config.xml";

    @InjectMojo(goal = "changes-check", pom = POM)
    @MojoParameter(name = "xmlPath", value = "src/test/unit/check/pending-release-changes.xml")
    @MojoParameter(name = "version", value = "1.0")
    @Test
    public void testPendingReleaseDateFails(ChangesCheckMojo mojo) {
        MojoExecutionException e = assertThrows(MojoExecutionException.class, mojo::execute);
        assertTrue(e.getMessage().endsWith("pending-release-changes.xml has an invalid release date."));
    }

    @InjectMojo(goal = "changes-check", pom = POM)
    @MojoParameter(name = "xmlPath", value = "src/test/unit/check/valid-changes.xml")
    @MojoParameter(name = "version", value = "1.0")
    @Test
    public void testValidReleaseDatePasses(ChangesCheckMojo mojo) throws Exception {
        Log log = mock(Log.class);
        mojo.setLog(log);

        mojo.execute();

        verify(log, never()).warn(contains("does not exist"));
        verify(log, never()).warn(contains("invalid release date"));
        verify(log, never()).error(contains("invalid release date"));
    }

    @InjectMojo(goal = "changes-check", pom = POM)
    @MojoParameter(name = "xmlPath", value = "src/test/unit/check/pending-changes.xml")
    @MojoParameter(name = "version", value = "1.0-SNAPSHOT")
    @MojoParameter(name = "skipSnapshots", value = "true")
    @Test
    public void testSkipSnapshotsSkipsInvalidDate(ChangesCheckMojo mojo) throws Exception {
        mojo.execute();
    }

    @InjectMojo(goal = "changes-check", pom = POM)
    @MojoParameter(name = "xmlPath", value = "src/test/unit/check/pending-changes.xml")
    @MojoParameter(name = "version", value = "1.0-SNAPSHOT")
    @MojoParameter(name = "skipSnapshots", value = "false")
    @Test
    public void testSnapshotIsCheckedWhenNotSkipped(ChangesCheckMojo mojo) {
        assertThrows(MojoExecutionException.class, mojo::execute);
    }

    @InjectMojo(goal = "changes-check", pom = POM)
    @MojoParameter(name = "xmlPath", value = "src/test/unit/check/snapshot-changes.xml")
    @MojoParameter(name = "version", value = "1.0-SNAPSHOT")
    @Test
    public void testSnapshotEntryPassesForSnapshot(ChangesCheckMojo mojo) throws Exception {
        mojo.execute();
    }

    @InjectMojo(goal = "changes-check", pom = POM)
    @MojoParameter(name = "xmlPath", value = "src/test/unit/check/snapshot-changes.xml")
    @MojoParameter(name = "version", value = "1.0")
    @Test
    public void testSnapshotEntryFailsForRelease(ChangesCheckMojo mojo) {
        MojoExecutionException e = assertThrows(MojoExecutionException.class, mojo::execute);
        assertTrue(e.getMessage().endsWith("still names the release '1.0-SNAPSHOT', rename it to '1.0'."));
    }

    @InjectMojo(goal = "changes-check", pom = POM)
    @MojoParameter(name = "xmlPath", value = "src/test/unit/check/does-not-exist.xml")
    @MojoParameter(name = "version", value = "1.0")
    @Test
    public void testMissingFileOnlyWarns(ChangesCheckMojo mojo) throws Exception {
        mojo.execute();
    }
}

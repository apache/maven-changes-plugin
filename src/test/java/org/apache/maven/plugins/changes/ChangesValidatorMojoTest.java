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

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

/**
 * @author Olivier Lamy
 * @since 29 juil. 2008
 * @version $Id$
 */
@MojoTest
public class ChangesValidatorMojoTest {

    @InjectMojo(goal = "changes-validate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "changesXsdVersion", value = "2.0.0")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/changes.xml")
    @MojoParameter(name = "failOnError", value = "true")
    @Test
    public void testValidationSuccess(ChangesValidatorMojo mojo) throws Exception {
        mojo.execute();
    }

    @InjectMojo(goal = "changes-validate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "changesXsdVersion", value = "2.0.0")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/non-valid-changes.xml")
    @MojoParameter(name = "failOnError", value = "true")
    @Test
    public void testValidationFailedWithMojoFailure(ChangesValidatorMojo mojo) throws Exception {
        try {
            mojo.execute();
            fail(" A MojoExecutionException should occur here. Changes file is not valid and failOnError is true ");
        } catch (MojoExecutionException e) {
            // expected
        }
    }

    @InjectMojo(goal = "changes-validate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "changesXsdVersion", value = "1.0.0")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/non-valid-changes.xml")
    @MojoParameter(name = "failOnError", value = "false")
    @Test
    public void testValidationFailedWithNoMojoFailure(ChangesValidatorMojo mojo) throws Exception {
        mojo.execute();
    }

    @InjectMojo(goal = "changes-validate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/validate/schema-invalid-changes.xml")
    @MojoParameter(name = "failOnError", value = "true")
    @Test
    public void testSchemaExceptionMessageNamesFile(ChangesValidatorMojo mojo) {
        MojoExecutionException e = assertThrows(MojoExecutionException.class, mojo::execute);
        assertTrue(e.getMessage().contains("changes.xml file is not valid"), e.getMessage());
        assertTrue(e.getMessage().contains("schema-invalid-changes.xml"), e.getMessage());
    }

    @InjectMojo(goal = "changes-validate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/validate/schema-invalid-changes.xml")
    @MojoParameter(name = "failOnError", value = "false")
    @Test
    public void testInvalidFileOnlyWarnsWhenNotFailing(ChangesValidatorMojo mojo) throws Exception {
        Log log = mock(Log.class);
        mojo.setLog(log);

        mojo.execute();

        verify(log).warn("validation errors: ");
        verify(log).info(contains("skip previous validation errors due to failOnError=false."));
    }

    @InjectMojo(goal = "changes-validate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "changesXsdVersion", value = "2.1.0")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/scope/scoped-changes.xml")
    @MojoParameter(name = "failOnError", value = "true")
    @Test
    public void testScopeValidatesAgainst210(ChangesValidatorMojo mojo) throws Exception {
        mojo.execute();
    }

    @InjectMojo(goal = "changes-validate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "changesXsdVersion", value = "2.0.0")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/scope/scoped-changes.xml")
    @MojoParameter(name = "failOnError", value = "true")
    @Test
    public void testScopeIsNotValidAgainst200(ChangesValidatorMojo mojo) {
        assertThrows(MojoExecutionException.class, mojo::execute);
    }

    @InjectMojo(goal = "changes-validate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/changes.xml")
    @MojoParameter(name = "failOnError", value = "true")
    @Test
    public void testUnsetVersionUsesNamespaceOf200File(ChangesValidatorMojo mojo) throws Exception {
        mojo.execute();
    }

    @InjectMojo(goal = "changes-validate", pom = "src/test/unit/plugin-config.xml")
    @MojoParameter(name = "xmlPath", value = "src/test/unit/scope/scoped-changes.xml")
    @MojoParameter(name = "failOnError", value = "true")
    @Test
    public void testUnsetVersionUsesNamespaceOf210File(ChangesValidatorMojo mojo) throws Exception {
        mojo.execute();
    }
}

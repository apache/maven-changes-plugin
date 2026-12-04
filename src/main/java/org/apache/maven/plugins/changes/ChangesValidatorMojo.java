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

import javax.inject.Inject;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.List;

import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.apache.maven.plugins.changes.schema.ChangesSchemaValidator;
import org.apache.maven.plugins.changes.schema.DefaultChangesSchemaValidator;
import org.apache.maven.plugins.changes.schema.SchemaValidatorException;
import org.apache.maven.plugins.changes.schema.XmlValidationHandler;
import org.xml.sax.SAXParseException;

/**
 * Goal which validates the <code>changes.xml</code> file.
 *
 * @author Olivier Lamy
 * @version $Id$
 * @since 2.1
 */
@Mojo(name = "changes-validate", threadSafe = true)
public class ChangesValidatorMojo extends AbstractChangesMojo {

    /**
     * The changes xsd version to validate against, for example <code>2.0.0</code> or <code>2.1.0</code>. If not set,
     * the version is taken from the namespace of the root element
     * (<code>http://maven.apache.org/changes/&lt;version&gt;</code>), falling back to <code>2.0.0</code> when the
     * file declares no namespace or a version this plugin does not bundle.
     */
    @Parameter(property = "changes.xsdVersion")
    private String changesXsdVersion;

    /**
     * Mojo failure if validation failed. If false and validation failed, only a warning will be logged.
     */
    @Parameter(property = "changes.validate.failed", defaultValue = "false")
    private boolean failOnError;

    /**
     * The path of the <code>changes.xml</code> file that will be validated.
     */
    @Parameter(property = "changes.xmlPath", defaultValue = "src/changes/changes.xml")
    private File xmlPath;

    private static final String NAMESPACE_PREFIX = "http://maven.apache.org/changes/";

    private static final String DEFAULT_XSD_VERSION = "2.0.0";

    private ChangesSchemaValidator changesSchemaValidator;

    @Inject
    public ChangesValidatorMojo(ChangesSchemaValidator changesSchemaValidator) {
        this.changesSchemaValidator = changesSchemaValidator;
    }

    /**
     * @see org.apache.maven.plugin.Mojo#execute()
     */
    @Override
    public void execute() throws MojoExecutionException {
        // Run only at the execution root
        if (runOnlyAtExecutionRoot && !isThisTheExecutionRoot()) {
            getLog().info("Skipping the changes validate in this project because it's not the Execution Root");
        } else {
            if (!xmlPath.exists()) {
                getLog().warn("changes.xml file " + xmlPath.getAbsolutePath() + " does not exist.");
                return;
            }

            try {
                String xsdVersion = changesXsdVersion != null ? changesXsdVersion : detectXsdVersion();
                XmlValidationHandler xmlValidationHandler =
                        changesSchemaValidator.validateXmlWithSchema(xmlPath, xsdVersion, failOnError);
                boolean hasErrors = !xmlValidationHandler.getErrors().isEmpty();
                if (hasErrors) {
                    logSchemaValidation(xmlValidationHandler.getErrors());
                    if (failOnError) {
                        throw new MojoExecutionException("changes.xml file " + xmlPath.getAbsolutePath()
                                + " is not valid. See previous errors.");
                    } else {
                        getLog().info(" skip previous validation errors due to failOnError=false.");
                    }
                }
            } catch (SchemaValidatorException e) {
                if (failOnError) {
                    throw new MojoExecutionException(
                            "changes.xml file is not valid: " + xmlPath.getAbsolutePath() + ": " + e.getMessage(), e);
                }
            }
        }
    }

    private String detectXsdVersion() {
        String namespace = null;
        try (InputStream in = Files.newInputStream(xmlPath.toPath())) {
            XMLInputFactory factory = XMLInputFactory.newFactory();
            factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
            factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
            XMLStreamReader reader = factory.createXMLStreamReader(in);
            try {
                while (reader.hasNext()) {
                    if (reader.next() == XMLStreamConstants.START_ELEMENT) {
                        namespace = reader.getNamespaceURI();
                        break;
                    }
                }
            } finally {
                reader.close();
            }
        } catch (Exception e) {
            getLog().debug("Cannot read the namespace of " + xmlPath + ": " + e.getMessage());
        }

        if (namespace != null && namespace.startsWith(NAMESPACE_PREFIX)) {
            String version = namespace.substring(NAMESPACE_PREFIX.length());
            String schemaPath = DefaultChangesSchemaValidator.CHANGES_SCHEMA_PATH + "changes-" + version + ".xsd";
            if (Thread.currentThread().getContextClassLoader().getResource(schemaPath) != null) {
                getLog().debug("Validating against changes.xml schema " + version + " declared by the file.");
                return version;
            }
            getLog().warn("Unknown changes.xml schema version " + version + ", validating against "
                    + DEFAULT_XSD_VERSION + ".");
        } else if (namespace == null || namespace.isEmpty()) {
            getLog().debug("No changes.xml namespace found, validating against " + DEFAULT_XSD_VERSION + ".");
        } else {
            getLog().debug("Namespace " + namespace + " is not a changes.xml namespace, validating against "
                    + DEFAULT_XSD_VERSION + ".");
        }
        return DEFAULT_XSD_VERSION;
    }

    private void logSchemaValidation(List<SAXParseException> errors) {
        getLog().warn("changes.xml file is not valid: " + xmlPath.getAbsolutePath());
        getLog().warn("validation errors: ");
        for (SAXParseException error : errors) {
            getLog().warn(error.getMessage());
        }
    }
}

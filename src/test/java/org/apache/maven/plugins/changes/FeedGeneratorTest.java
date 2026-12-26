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

import javax.xml.parsers.DocumentBuilderFactory;

import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

import org.apache.maven.plugins.changes.model.Action;
import org.apache.maven.plugins.changes.model.Release;
import org.junit.jupiter.api.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * @author ltheussl
 */
public class FeedGeneratorTest {
    private static final String ATOM = "http://www.w3.org/2005/Atom";

    private static final String DC = "http://purl.org/dc/elements/1.1/";

    private static final String RELEASE_LINK = "https://example.org/changes-report.html#a1.0_beta";

    private static final String RELEASE_DESCRIPTION =
            "<p>a <b>bold</b> & c ]]> \uD83D\uDE80</p><p>Version 1.0 beta is available with 1 fixed issues.</p>";

    /**
     * Test of isSupportedFeedType method, of class FeedGenerator.
     */
    @Test
    public void testIsSupportedFeedType() {
        final FeedGenerator generator = new FeedGenerator(Locale.ENGLISH);

        assertTrue(generator.isSupportedFeedType("rss_2.0"), "rss_2.0 not supported?");
        assertTrue(generator.isSupportedFeedType("atom_1.0"), "atom_1.0 not supported?");

        assertFalse(generator.isSupportedFeedType("rss_1.0"));
        assertFalse(generator.isSupportedFeedType(""));
        assertFalse(generator.isSupportedFeedType(null));
        assertFalse(generator.isSupportedFeedType("rss"));
    }

    @Test
    public void testExportRss() throws Exception {
        Element rss = export("rss_2.0", Collections.singletonList(createRelease("2026-03-04")));

        assertEquals("rss", rss.getNodeName());
        assertEquals("2.0", rss.getAttribute("version"));
        Element channel = child(rss, null, "channel");
        assertEquals("Project: <T> & \u00e9", text(channel, null, "title"));
        assertEquals("https://example.org/changes-report.html", text(channel, null, "link"));
        assertEquals("These are the latest changes of this project.", text(channel, null, "description"));
        assertEquals("en", text(channel, null, "language"));
        assertEquals("Jane Doe", text(channel, DC, "creator"));
        assertDoesNotThrow(() -> parseRssDate(text(channel, null, "pubDate")));

        Element item = child(channel, null, "item");
        assertEquals("1.0 beta", text(item, null, "title"));
        assertEquals(RELEASE_LINK, text(item, null, "link"));
        assertEquals(RELEASE_LINK, text(item, null, "guid"));
        assertEquals(RELEASE_DESCRIPTION, text(item, null, "description"));
        assertEquals(Instant.parse("2026-03-04T00:00:00Z"), parseRssDate(text(item, null, "pubDate")));
    }

    @Test
    public void testExportAtom() throws Exception {
        Element feed = export("atom_1.0", Collections.singletonList(createRelease("2026-03-04")));

        assertEquals(ATOM, feed.getNamespaceURI());
        assertEquals("feed", feed.getLocalName());
        assertEquals("en", feed.getAttribute("xml:lang"));
        assertEquals("https://example.org/changes-report.html", text(feed, ATOM, "id"));
        assertEquals("Project: <T> & \u00e9", text(feed, ATOM, "title"));
        assertEquals("These are the latest changes of this project.", text(feed, ATOM, "subtitle"));
        assertEquals(
                "https://example.org/changes-report.html",
                child(feed, ATOM, "link").getAttribute("href"));
        assertEquals("alternate", child(feed, ATOM, "link").getAttribute("rel"));
        assertDoesNotThrow(() -> Instant.parse(text(feed, ATOM, "updated")));
        assertEquals("Jane Doe", text(child(feed, ATOM, "author"), ATOM, "name"));

        Element entry = child(feed, ATOM, "entry");
        assertEquals(RELEASE_LINK, text(entry, ATOM, "id"));
        assertEquals("1.0 beta", text(entry, ATOM, "title"));
        assertEquals(RELEASE_LINK, child(entry, ATOM, "link").getAttribute("href"));
        assertEquals("2026-03-04T00:00:00Z", text(entry, ATOM, "updated"));
        assertEquals("2026-03-04T00:00:00Z", text(entry, ATOM, "published"));
        assertEquals("html", child(entry, ATOM, "summary").getAttribute("type"));
        assertEquals(RELEASE_DESCRIPTION, text(entry, ATOM, "summary"));
    }

    @Test
    public void testExportWithoutReleases() throws Exception {
        assertNull(child(child(export("rss_2.0", Collections.emptyList()), null, "channel"), null, "item"));
        assertNull(child(export("atom_1.0", Collections.emptyList()), ATOM, "entry"));
    }

    @Test
    public void testExportUnusableReleaseDate() throws Exception {
        Instant start = Instant.now().truncatedTo(ChronoUnit.SECONDS);

        for (String date : new String[] {null, "in SVN", "0000-00-00", "9999-99-99"}) {
            List<Release> releases = Collections.singletonList(createRelease(date));

            Element item = child(child(export("rss_2.0", releases), null, "channel"), null, "item");
            assertFalse(parseRssDate(text(item, null, "pubDate")).isBefore(start), date);

            Element entry = child(export("atom_1.0", releases), ATOM, "entry");
            Instant updated = Instant.parse(text(entry, ATOM, "updated"));
            assertFalse(updated.isBefore(start), date);
            assertTrue(updated.isBefore(start.plus(1, ChronoUnit.HOURS)), date);
        }
    }

    @Test
    public void testExportDropsIllegalXmlCharacters() throws Exception {
        Release release = createRelease("2026-03-04");
        release.setDescription("a\u0001b\uFFFEc\uD83Dd\te");
        String expected = "<p>abcd\te</p><p>Version 1.0 beta is available with 1 fixed issues.</p>";

        Element rss = export("rss_2.0", Collections.singletonList(release));
        assertEquals(expected, text(child(child(rss, null, "channel"), null, "item"), null, "description"));

        Element feed = export("atom_1.0", Collections.singletonList(release));
        assertEquals(expected, text(child(feed, ATOM, "entry"), ATOM, "summary"));
    }

    @Test
    public void testExportWithoutVersion() throws Exception {
        Release release = createRelease("2026-03-04");
        release.setVersion(null);

        Element feed = export("atom_1.0", Collections.singletonList(release));
        assertEquals("", text(child(feed, ATOM, "entry"), ATOM, "title"));
    }

    @Test
    public void testExportUnsupportedFeedType() {
        IllegalArgumentException ex =
                assertThrows(IllegalArgumentException.class, () -> export("rss_1.0", Collections.emptyList()));

        assertEquals("Unsupported feed type 'rss_1.0', supported types are [rss_2.0, atom_1.0]", ex.getMessage());
    }

    private static Release createRelease(String date) {
        Release release = new Release();
        release.setVersion("1.0 beta");
        release.setDescription("a <b>bold</b> & c ]]> \uD83D\uDE80");
        release.setDateRelease(date);
        release.addAction(new Action());
        return release;
    }

    private static Element export(String feedType, List<Release> releases) throws Exception {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH);
        dateFormat.setTimeZone(TimeZone.getTimeZone("UTC"));

        FeedGenerator generator = new FeedGenerator(Locale.ENGLISH);
        generator.setAuthor("Jane Doe");
        generator.setTitle("Project: <T> & \u00e9");
        generator.setLink("https://example.org/changes-report.html");
        generator.setDateFormat(dateFormat);

        StringWriter writer = new StringWriter();
        generator.export(releases, feedType, writer);

        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        Document document = factory.newDocumentBuilder()
                .parse(new ByteArrayInputStream(writer.toString().getBytes(StandardCharsets.UTF_8)));
        return document.getDocumentElement();
    }

    private static Instant parseRssDate(String date) {
        return OffsetDateTime.parse(date, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
    }

    private static String text(Element parent, String namespace, String name) {
        return child(parent, namespace, name).getTextContent();
    }

    private static Element child(Element parent, String namespace, String name) {
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (name.equals(node.getLocalName())
                    && (namespace == null
                            ? node.getNamespaceURI() == null
                            : namespace.equals(node.getNamespaceURI()))) {
                return (Element) node;
            }
        }
        return null;
    }
}

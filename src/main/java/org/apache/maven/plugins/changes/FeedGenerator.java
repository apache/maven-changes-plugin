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

import javax.xml.XMLConstants;
import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

import java.io.IOException;
import java.io.Writer;
import java.text.DateFormat;
import java.text.ParseException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;

import org.apache.maven.doxia.util.DoxiaUtils;
import org.apache.maven.plugins.changes.model.Release;

/**
 * @author ltheussl
 */
public class FeedGenerator {
    private static final String RSS_2_0 = "rss_2.0";

    private static final String ATOM_1_0 = "atom_1.0";

    private static final List<String> SUPPORTED_FEED_TYPES =
            Collections.unmodifiableList(Arrays.asList(RSS_2_0, ATOM_1_0));

    private static final String ATOM_NAMESPACE = "http://www.w3.org/2005/Atom";

    private static final String DC_NAMESPACE = "http://purl.org/dc/elements/1.1/";

    private final ResourceBundle rbundle;

    private String link;

    private String title;

    private String author;

    private DateFormat dateFormat;

    /**
     * Initialize feedGenerator for a given locale.
     *
     * @param locale a locale for i18n
     */
    public FeedGenerator(final Locale locale) {
        this.rbundle = ResourceBundle.getBundle(
                "changes-report", locale, this.getClass().getClassLoader());
    }

    /**
     * The author of the feed.
     *
     * @return the author
     */
    public String getAuthor() {
        return author;
    }

    /**
     * Set the author of the feed.
     *
     * @param author not null
     */
    public void setAuthor(final String author) {
        this.author = author.trim(); // this also assures that author is not null.
    }

    /**
     * The title of the feed.
     *
     * @return the title
     */
    public String getTitle() {
        return title;
    }

    /**
     * Set the title of the feed.
     *
     * @param title not null
     */
    public void setTitle(final String title) {
        this.title = title.trim(); // this also assures that title is not null.
    }

    /**
     * The DateFormat.
     *
     * @return may be null
     */
    public DateFormat getDateFormat() {
        return dateFormat;
    }

    /**
     * Set the date format. This should match the date format used for the release dates in changes.xml.
     *
     * @param dateFormat may be null
     */
    public void setDateFormat(final DateFormat dateFormat) {
        this.dateFormat = dateFormat;
    }

    /**
     * The main link of the feed.
     *
     * @return the link
     */
    public String getLink() {
        return link;
    }

    /**
     * Set the main link of the feed.
     *
     * @param link not null
     */
    public void setLink(final String link) {
        this.link = link.trim(); // this also assures that link is not null.
    }

    /**
     * Determine if a given feed type is supported. The currently supported values are:
     * <code>"rss_2.0", "atom_1.0"</code>.
     *
     * @param type the feed type to check. May be null.
     * @return true if the given type is supported, false otherwise
     */
    public boolean isSupportedFeedType(final String type) {
        return getSupportedFeedTypes().contains(type);
    }

    /**
     * A List of supported feed types.
     *
     * @return a List of supported feed types
     * @see #isSupportedFeedType(java.lang.String)
     */
    public List<String> getSupportedFeedTypes() {
        return SUPPORTED_FEED_TYPES;
    }

    /**
     * Extract a feed and export it to a Writer.
     *
     * @param releases the List of Releases. Only the last release is used in the feed.
     * @param feedType The type of the feed to generate. See {@link #isSupportedFeedType(java.lang.String)} for
     *            supported values.
     * @param writer a Writer. Note that this is flushed but not closed upon exit.
     * @throws IOException if an error occurs during export
     * @throws IllegalArgumentException if the feed type is not supported
     */
    public void export(final List<Release> releases, final String feedType, final Writer writer) throws IOException {
        if (!isSupportedFeedType(feedType)) {
            throw new IllegalArgumentException(
                    "Unsupported feed type '" + feedType + "', supported types are " + getSupportedFeedTypes());
        }

        // TODO: is the first release guaranteed to be the latest?
        final Release release = releases.isEmpty() ? null : releases.get(0);

        try {
            final XMLStreamWriter xml = XMLOutputFactory.newFactory().createXMLStreamWriter(writer);
            xml.writeStartDocument("UTF-8", "1.0");
            if (ATOM_1_0.equals(feedType)) {
                writeAtom(xml, release);
            } else {
                writeRss(xml, release);
            }
            xml.writeEndDocument();
            xml.flush();
        } catch (XMLStreamException ex) {
            throw new IOException(ex.getMessage(), ex);
        }
    }

    private void writeRss(final XMLStreamWriter xml, final Release release) throws XMLStreamException {
        startElement(xml, "rss");
        xml.writeAttribute("version", "2.0");
        xml.writeNamespace("dc", DC_NAMESPACE);
        startElement(xml, "channel");
        writeElement(xml, "title", title);
        writeElement(xml, "link", link);
        writeElement(xml, "description", getFeedDescription());
        if (!getLanguage().isEmpty()) {
            writeElement(xml, "language", getLanguage());
        }
        writeElement(xml, "pubDate", formatRssDate(Instant.now()));
        // managingEditor and author require an email address
        newLine(xml);
        xml.writeStartElement("dc", "creator", DC_NAMESPACE);
        writeText(xml, author);
        xml.writeEndElement();

        if (release != null) {
            startElement(xml, "item");
            writeElement(xml, "title", release.getVersion());
            writeElement(xml, "link", getReleaseLink(release));
            writeElement(xml, "description", getReleaseDescription(release));
            writeElement(xml, "pubDate", formatRssDate(getDate(release.getDateRelease(), dateFormat)));
            writeElement(xml, "guid", getReleaseLink(release));
            endElement(xml);
        }

        endElement(xml);
        endElement(xml);
    }

    private void writeAtom(final XMLStreamWriter xml, final Release release) throws XMLStreamException {
        startElement(xml, "feed");
        xml.writeDefaultNamespace(ATOM_NAMESPACE);
        if (!getLanguage().isEmpty()) {
            xml.writeAttribute(XMLConstants.XML_NS_PREFIX, XMLConstants.XML_NS_URI, "lang", getLanguage());
        }
        writeElement(xml, "id", link);
        writeElement(xml, "title", title);
        writeElement(xml, "subtitle", getFeedDescription());
        writeAtomLink(xml, link);
        writeElement(xml, "updated", formatAtomDate(Instant.now()));
        startElement(xml, "author");
        writeElement(xml, "name", author);
        endElement(xml);

        if (release != null) {
            final String date = formatAtomDate(getDate(release.getDateRelease(), dateFormat));
            startElement(xml, "entry");
            writeElement(xml, "id", getReleaseLink(release));
            writeElement(xml, "title", release.getVersion());
            writeAtomLink(xml, getReleaseLink(release));
            writeElement(xml, "updated", date);
            writeElement(xml, "published", date);
            newLine(xml);
            xml.writeStartElement("summary");
            xml.writeAttribute("type", "html");
            writeText(xml, getReleaseDescription(release));
            xml.writeEndElement();
            endElement(xml);
        }

        endElement(xml);
    }

    private static void writeAtomLink(final XMLStreamWriter xml, final String href) throws XMLStreamException {
        newLine(xml);
        xml.writeEmptyElement("link");
        xml.writeAttribute("rel", "alternate");
        xml.writeAttribute("href", String.valueOf(href));
    }

    private static void writeElement(final XMLStreamWriter xml, final String name, final String text)
            throws XMLStreamException {
        newLine(xml);
        xml.writeStartElement(name);
        writeText(xml, text);
        xml.writeEndElement();
    }

    private static void writeText(final XMLStreamWriter xml, final String text) throws XMLStreamException {
        if (text != null) {
            // the JDK writer passes illegal characters through, and the feed would not parse
            final StringBuilder legal = new StringBuilder(text.length());
            // not a regex: a negated character class splits surrogate pairs on Java 8
            text.codePoints().filter(FeedGenerator::isXmlCharacter).forEach(legal::appendCodePoint);
            xml.writeCharacters(legal.toString());
        }
    }

    private static boolean isXmlCharacter(final int c) {
        return c == '\t'
                || c == '\n'
                || c == '\r'
                || (c >= 0x20 && c <= 0xD7FF)
                || (c >= 0xE000 && c <= 0xFFFD)
                || c >= 0x10000;
    }

    private static void startElement(final XMLStreamWriter xml, final String name) throws XMLStreamException {
        newLine(xml);
        xml.writeStartElement(name);
    }

    private static void endElement(final XMLStreamWriter xml) throws XMLStreamException {
        newLine(xml);
        xml.writeEndElement();
    }

    private static void newLine(final XMLStreamWriter xml) throws XMLStreamException {
        xml.writeCharacters("\n");
    }

    private static String formatRssDate(final Instant date) {
        return DateTimeFormatter.RFC_1123_DATE_TIME.format(date.atOffset(ZoneOffset.UTC));
    }

    private static String formatAtomDate(final Instant date) {
        return date.truncatedTo(ChronoUnit.SECONDS).toString();
    }

    private String getFeedDescription() {
        return rbundle.getString("report.changes.text.rssfeed.description");
    }

    private String getLanguage() {
        return rbundle.getLocale().getLanguage();
    }

    private String getReleaseLink(final Release release) {
        return link + "#" + DoxiaUtils.encodeId(release.getVersion());
    }

    private static String getReleaseDescription(final Release release) {
        final StringBuilder sb = new StringBuilder(512);

        final String description = release.getDescription();

        if (description != null && !description.trim().isEmpty()) {
            sb.append("<p>").append(description).append("</p>");
        }

        sb.append("<p>Version ").append(release.getVersion()).append(" is available with ");
        sb.append(release.getActions().size()).append(" fixed issues.</p>");

        return sb.toString();
    }

    private static Instant getDate(final String dateRelease, final DateFormat dateFormat) {
        if (dateFormat == null || dateRelease == null) {
            return Instant.now();
        }

        try {
            final Instant date = dateFormat.parse(dateRelease).toInstant();
            final int year = date.atOffset(ZoneOffset.UTC).getYear();
            // a lenient format turns 0000-00-00 into a year that neither feed format can express
            return year >= 1 && year <= 9999 ? date : Instant.now();
        } catch (ParseException ex) {
            return Instant.now();
        }
    }
}

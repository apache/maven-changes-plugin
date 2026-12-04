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
package org.apache.maven.plugins.changes.announcement.mailsender;

import javax.mail.internet.AddressException;
import javax.mail.internet.InternetAddress;

import java.io.UnsupportedEncodingException;
import java.util.ArrayList;
import java.util.List;

/**
 * An email to be sent by {@link ProjectJavamailMailSender}.
 */
public class MailMessage {
    private InternetAddress from;

    private final List<InternetAddress> to = new ArrayList<>();

    private final List<InternetAddress> cc = new ArrayList<>();

    private final List<InternetAddress> bcc = new ArrayList<>();

    private String subject;

    private String content;

    private String contentType;

    public void setFrom(String email, String name) throws MailSenderException {
        from = address(email, name);
    }

    public void addTo(String email, String name) throws MailSenderException {
        to.add(address(email, name));
    }

    public void addCc(String email, String name) throws MailSenderException {
        cc.add(address(email, name));
    }

    public void addBcc(String email, String name) throws MailSenderException {
        bcc.add(address(email, name));
    }

    private static InternetAddress address(String email, String name) throws MailSenderException {
        if (email == null || email.trim().isEmpty()) {
            throw new MailSenderException("Invalid email address < " + email + " >");
        }
        try {
            // not strict: addresses without a domain, such as "root", are accepted
            InternetAddress address = new InternetAddress(email);
            if (name != null && !name.isEmpty()) {
                address.setPersonal(name);
            }
            return address;
        } catch (AddressException | UnsupportedEncodingException e) {
            throw new MailSenderException("Invalid email address < " + email + " >", e);
        }
    }

    public InternetAddress getFrom() {
        return from;
    }

    public List<InternetAddress> getToAddresses() {
        return to;
    }

    public List<InternetAddress> getCcAddresses() {
        return cc;
    }

    public List<InternetAddress> getBccAddresses() {
        return bcc;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }
}

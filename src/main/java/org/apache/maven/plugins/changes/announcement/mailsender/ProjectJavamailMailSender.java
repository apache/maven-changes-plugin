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

import javax.mail.Address;
import javax.mail.Authenticator;
import javax.mail.Message;
import javax.mail.MessagingException;
import javax.mail.PasswordAuthentication;
import javax.mail.SendFailedException;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;

import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Properties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sends an email through SMTP using JavaMail.
 */
public class ProjectJavamailMailSender {
    private static final Logger LOGGER = LoggerFactory.getLogger(ProjectJavamailMailSender.class);

    private static final String SSL_FACTORY = "javax.net.ssl.SSLSocketFactory";

    private static final int DEFAULT_SMTP_PORT = 25;

    private static final String TIMEOUT_MILLIS = "60000";

    private String smtpHost;

    private int smtpPort;

    private boolean sslMode;

    private boolean tlsEnabled;

    private String username;

    private String password;

    private Properties props;

    public void setSmtpHost(String smtpHost) {
        this.smtpHost = smtpHost;
    }

    public void setSmtpPort(int smtpPort) {
        this.smtpPort = smtpPort;
    }

    public void setSslMode(boolean sslMode, boolean tlsEnabled) {
        this.sslMode = sslMode;
        this.tlsEnabled = tlsEnabled;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public void initialize() {
        if (smtpHost == null || smtpHost.isEmpty()) {
            LOGGER.error("Error in configuration: Missing smtpHost.");
        }

        if (smtpPort == 0) {
            smtpPort = DEFAULT_SMTP_PORT;
        }

        props = new Properties();

        props.put("mail.smtp.host", smtpHost);

        props.put("mail.smtp.port", String.valueOf(smtpPort));

        if (username != null) {
            props.put("mail.smtp.auth", "true");
        }

        // deliver to the accepted recipients when the server rejects some of them
        props.put("mail.smtp.sendpartial", "true");

        props.put("mail.smtp.connectiontimeout", TIMEOUT_MILLIS);

        props.put("mail.smtp.timeout", TIMEOUT_MILLIS);

        props.put("mail.debug", String.valueOf(LOGGER.isDebugEnabled()));

        if (sslMode) {
            props.put("mail.smtp.socketFactory.port", String.valueOf(smtpPort));

            props.put("mail.smtp.socketFactory.class", SSL_FACTORY);

            props.put("mail.smtp.socketFactory.fallback", "false");
        }

        if (tlsEnabled) {
            props.put("mail.smtp.starttls.enable", "true");
        }
    }

    public void send(MailMessage mail) throws MailSenderException {
        if (mail.getFrom() == null) {
            throw new MailSenderException("Missing the sender of the mail.");
        }
        if (mail.getToAddresses().isEmpty()
                && mail.getCcAddresses().isEmpty()
                && mail.getBccAddresses().isEmpty()) {
            throw new MailSenderException("Missing the recipients of the mail.");
        }

        try {
            Authenticator auth = null;

            if (username != null) {
                auth = new Authenticator() {
                    @Override
                    protected PasswordAuthentication getPasswordAuthentication() {
                        return new PasswordAuthentication(username, password);
                    }
                };
            }

            Session session = Session.getInstance(props, auth);

            session.setDebug(LOGGER.isDebugEnabled());

            Message msg = new MimeMessage(session);
            msg.setFrom(mail.getFrom());
            setRecipients(msg, Message.RecipientType.TO, mail.getToAddresses());
            setRecipients(msg, Message.RecipientType.CC, mail.getCcAddresses());
            setRecipients(msg, Message.RecipientType.BCC, mail.getBccAddresses());

            msg.setSubject(mail.getSubject());
            msg.setContent(mail.getContent(), mail.getContentType() == null ? "text/plain" : mail.getContentType());
            msg.setSentDate(new Date());

            Transport.send(msg);
        } catch (SendFailedException e) {
            Address[] validSent = e.getValidSentAddresses();
            if (validSent == null || validSent.length == 0) {
                throw new MailSenderException("Error while sending mail.", e);
            }
            LOGGER.warn(
                    "Mail was delivered to {} but rejected for {}",
                    Arrays.toString(validSent),
                    Arrays.toString(e.getInvalidAddresses()));
        } catch (MessagingException e) {
            throw new MailSenderException("Error while sending mail.", e);
        }
    }

    private static void setRecipients(Message msg, Message.RecipientType type, List<InternetAddress> addresses)
            throws MessagingException {
        if (!addresses.isEmpty()) {
            msg.setRecipients(type, addresses.toArray(new InternetAddress[0]));
        }
    }
}

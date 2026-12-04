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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectJavamailMailSenderTest {

    @Test
    void sendsOneMessageToAllRecipients() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            ExecutorService executor = Executors.newSingleThreadExecutor();
            try {
                Future<String> received = executor.submit(() -> receive(server));

                ProjectJavamailMailSender sender = new ProjectJavamailMailSender();
                sender.setSmtpHost("127.0.0.1");
                sender.setSmtpPort(server.getLocalPort());
                sender.initialize();

                MailMessage mail = new MailMessage();
                mail.setFrom("from@example.org", "The Sender");
                mail.addTo("to@example.org", "");
                mail.addCc("cc@example.org", "");
                mail.addBcc("bcc@example.org", "");
                mail.setSubject("Hello");
                mail.setContent("<b>body</b>");
                mail.setContentType("text/html");
                sender.send(mail);

                String smtp = received.get(10, TimeUnit.SECONDS);
                assertTrue(smtp.contains("MAIL FROM:<from@example.org>"), smtp);
                assertTrue(smtp.contains("RCPT TO:<to@example.org>"), smtp);
                assertTrue(smtp.contains("RCPT TO:<cc@example.org>"), smtp);
                assertTrue(smtp.contains("RCPT TO:<bcc@example.org>"), smtp);
                assertTrue(smtp.contains("From: The Sender <from@example.org>"), smtp);
                assertTrue(smtp.contains("Cc: cc@example.org"), smtp);
                assertTrue(!smtp.contains("Bcc:"), smtp);
                assertTrue(smtp.contains("Subject: Hello"), smtp);
                assertTrue(smtp.contains("Content-Type: text/html"), smtp);
                assertTrue(smtp.contains("<b>body</b>"), smtp);
            } finally {
                executor.shutdownNow();
            }
        }
    }

    @Test
    void deliversToAcceptedRecipientsWhenOneIsRejected() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            ExecutorService executor = Executors.newSingleThreadExecutor();
            try {
                Future<String> received = executor.submit(() -> receive(server));

                ProjectJavamailMailSender sender = new ProjectJavamailMailSender();
                sender.setSmtpHost("127.0.0.1");
                sender.setSmtpPort(server.getLocalPort());
                sender.initialize();

                MailMessage mail = new MailMessage();
                mail.setFrom("from@example.org", "");
                mail.addTo("rejected@example.org", "");
                mail.addTo("accepted@example.org", "");
                mail.setSubject("Hello");
                mail.setContent("body");
                sender.send(mail);

                String smtp = received.get(10, TimeUnit.SECONDS);
                assertTrue(smtp.contains("RCPT TO:<accepted@example.org>"), smtp);
                assertTrue(smtp.contains("\nDATA"), "message was not delivered: " + smtp);
            } finally {
                executor.shutdownNow();
            }
        }
    }

    @Test
    void failsWhenAllRecipientsAreRejected() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            ExecutorService executor = Executors.newSingleThreadExecutor();
            try {
                executor.submit(() -> receive(server));

                ProjectJavamailMailSender sender = new ProjectJavamailMailSender();
                sender.setSmtpHost("127.0.0.1");
                sender.setSmtpPort(server.getLocalPort());
                sender.initialize();

                MailMessage mail = new MailMessage();
                mail.setFrom("from@example.org", "");
                mail.addTo("rejected@example.org", "");
                mail.setSubject("Hello");
                mail.setContent("body");

                assertThrows(MailSenderException.class, () -> sender.send(mail));
            } finally {
                executor.shutdownNow();
            }
        }
    }

    @Test
    void acceptsAddressWithoutDomain() throws Exception {
        MailMessage mail = new MailMessage();
        mail.addTo("root", "");

        assertEquals("root", mail.getToAddresses().get(0).getAddress());
    }

    @Test
    void rejectsBlankAddress() {
        assertThrows(MailSenderException.class, () -> new MailMessage().addTo(" ", ""));
        assertThrows(MailSenderException.class, () -> new MailMessage().addTo(null, ""));
    }

    @Test
    void rejectsMessageWithoutRecipients() throws Exception {
        ProjectJavamailMailSender sender = new ProjectJavamailMailSender();
        sender.setSmtpHost("127.0.0.1");
        sender.initialize();
        MailMessage mail = new MailMessage();
        mail.setFrom("from@example.org", "");

        assertThrows(MailSenderException.class, () -> sender.send(mail));
    }

    @Test
    void rejectsInvalidAddress() {
        assertThrows(MailSenderException.class, () -> new MailMessage().addTo("not an address", ""));
    }

    /** A minimal SMTP server accepting one message; returns the whole conversation. */
    private static String receive(ServerSocket server) throws IOException {
        StringBuilder log = new StringBuilder();
        try (Socket socket = server.accept()) {
            BufferedReader reader =
                    new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.ISO_8859_1));
            OutputStream out = socket.getOutputStream();
            reply(out, "220 localhost fake SMTP");
            String line;
            boolean data = false;
            while ((line = reader.readLine()) != null) {
                log.append(line).append('\n');
                if (data) {
                    if (line.equals(".")) {
                        data = false;
                        reply(out, "250 queued");
                    }
                    continue;
                }
                String cmd = line.toUpperCase();
                if (cmd.startsWith("DATA")) {
                    data = true;
                    reply(out, "354 go ahead");
                } else if (cmd.startsWith("RCPT TO:<REJECTED@")) {
                    reply(out, "550 no such user");
                } else if (cmd.startsWith("QUIT")) {
                    reply(out, "221 bye");
                    break;
                } else {
                    reply(out, "250 OK");
                }
            }
        }
        return log.toString();
    }

    private static void reply(OutputStream out, String line) throws IOException {
        out.write((line + "\r\n").getBytes(StandardCharsets.ISO_8859_1));
        out.flush();
    }
}

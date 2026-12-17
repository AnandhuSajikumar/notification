package com.nodev.notification.bl.sender.smtp;

import com.nodev.notification.bl.entity.enums.Channel;
import com.nodev.notification.bl.sender.GatewayConfig;
import com.nodev.notification.bl.sender.OutboundHostValidator;
import com.nodev.notification.bl.sender.ProviderAdapter;
import com.nodev.notification.bl.sender.SendResult;
import com.nodev.notification.bl.template.EmailMessage;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.eclipse.angus.mail.smtp.SMTPSenderFailedException;
import org.eclipse.angus.mail.util.MailConnectException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.net.ssl.SSLException;
import java.net.InetAddress;
import java.security.cert.CertificateException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Sends email through the tenant's own SMTP server (#1, #3). EMAIL, provider type "smtp".
 *
 * Settings:    host, port (25, 465, 587 or 2525 only), security (starttls | ssl | none), fromAddress.
 * Credentials: username, password.
 *
 * Because the tenant chooses the host, this connects to an address we do not control, from inside our
 * network. Safeguards, each deliberate:
 *  - PORTS: only 25, 465, 587, 2525, always, so this can never be pointed at PostgreSQL, Redis, Kafka or SSH.
 *    The port policy lives here, not in OutboundHostValidator, because it is specific to SMTP.
 *  - HOST: OutboundHostValidator rejects loopback, private, link-local and other non-public destinations.
 *    At save time without network access, and again at send time on EVERY address the name resolves to.
 *  - DNS REBINDING: the validated address is the one connected to (PinnedSocketFactory), while TLS still
 *    verifies the certificate and sends SNI for the host name the tenant configured. See that class.
 *  - TLS: the security mode must be stated. starttls means STARTTLS is REQUIRED, never opportunistic;
 *    the certificate must match the host name; TLS 1.2 or newer. "none" is accepted only when
 *    notification.smtp.allow-unencrypted is true (development).
 *  - TIMEOUTS on connect, read and write, so a send can never hang.
 *  - NO LEAKS: reasons returned to the tenant are fixed sentences. Never a raw SMTP or exception message
 *    (which can contain the recipient, a server banner or network details), never an IP address. Mail debug
 *    output must stay off: it prints credentials.
 *
 * Known limits (also in the handover notes): generic messages do not remove TIMING differences between
 * failure kinds; the "ignored" extra DNS lookup Angus makes still happens; Angus connects to one address
 * per attempt, so up to MAX_ATTEMPTS addresses are tried in turn, IPv4 first. Network-level egress rules
 * are still recommended in production: they stop everything this class cannot.
 *
 * Stateless apart from fixed configuration: safe to share between threads. No database access.
 */
@Component
@Slf4j
public class SmtpProviderAdapter implements ProviderAdapter<EmailMessage> {

    public static final String PROVIDER_TYPE = "smtp";

    static final String HOST = "host";
    static final String PORT = "port";
    static final String SECURITY = "security";
    static final String FROM_ADDRESS = "fromAddress";
    static final String USERNAME = "username";
    static final String PASSWORD = "password";

    // The SMTP port policy. Enforced whatever notification.smtp.allow-private-hosts says.
    static final Set<Integer> ALLOWED_PORTS = Set.of(25, 465, 587, 2525);

    private static final Set<String> SETTING_FIELDS = Set.of(HOST, PORT, SECURITY, FROM_ADDRESS);
    private static final Set<String> CREDENTIAL_FIELDS = Set.of(USERNAME, PASSWORD);
    private static final int MAX_TEXT_LENGTH = 255;
    private static final int MAX_PASSWORD_LENGTH = 1024;
    private static final int MAX_ATTEMPTS = 3;
    private static final Pattern HELO_NAME = Pattern.compile("^[A-Za-z0-9]([A-Za-z0-9.-]*[A-Za-z0-9])?$");

    // Fixed sentences. They are what the tenant sees and what is stored on the attempt.
    static final String CONNECT_FAILED = "Could not connect to the SMTP server";
    static final String HOST_NOT_ALLOWED = "The SMTP host is not allowed";
    static final String AUTH_REJECTED = "The SMTP server rejected the gateway's credentials";
    static final String AUTH_UNSUPPORTED = "The SMTP server does not offer an authentication method this service supports";
    static final String AUTH_TEMPORARY = "The SMTP server could not authenticate the gateway right now";
    static final String TLS_CERTIFICATE = "The SMTP server's TLS certificate could not be verified";
    static final String TLS_FAILED = "Could not establish a secure connection to the SMTP server";
    static final String STARTTLS_UNSUPPORTED = "The SMTP server does not support the required STARTTLS";
    static final String RECIPIENT_REJECTED = "The SMTP server rejected the recipient address";
    static final String SENDER_REJECTED = "The SMTP server rejected the gateway's From address";
    static final String MESSAGE_REJECTED = "The SMTP server rejected the message";
    static final String TEMPORARY_REJECTION = "The SMTP server could not accept the message right now";
    static final String RECIPIENT_INVALID = "The recipient address is not a valid email address";
    static final String MESSAGE_NOT_BUILT = "The message could not be built for sending";

    // Only used to build the message; never connects. Session.getInstance is cheap and thread-safe.
    private static final Session BUILD_SESSION = Session.getInstance(new Properties());

    private enum Security {
        STARTTLS, SSL, NONE;

        static Security parse(String value) {
            return switch (value) {
                case "starttls" -> STARTTLS;
                case "ssl" -> SSL;
                case "none" -> NONE;
                default -> null;
            };
        }
    }

    private final OutboundHostValidator hostValidator;
    private final boolean allowUnencrypted;
    private final int connectionTimeoutMs;
    private final int readTimeoutMs;
    private final int writeTimeoutMs;
    private final String heloName;

    @Autowired
    public SmtpProviderAdapter(
            @Value("${notification.smtp.allow-private-hosts:false}") boolean allowPrivateHosts,
            @Value("${notification.smtp.allow-unencrypted:false}") boolean allowUnencrypted,
            @Value("${notification.smtp.connection-timeout-ms:10000}") int connectionTimeoutMs,
            @Value("${notification.smtp.read-timeout-ms:30000}") int readTimeoutMs,
            @Value("${notification.smtp.write-timeout-ms:30000}") int writeTimeoutMs,
            @Value("${notification.smtp.helo-name:localhost}") String heloName) {
        this(new OutboundHostValidator(allowPrivateHosts), allowUnencrypted,
                connectionTimeoutMs, readTimeoutMs, writeTimeoutMs, heloName);
    }

    // Also used by tests, with a validator whose resolver is replaced.
    public SmtpProviderAdapter(OutboundHostValidator hostValidator, boolean allowUnencrypted,
                               int connectionTimeoutMs, int readTimeoutMs, int writeTimeoutMs, String heloName) {
        if (connectionTimeoutMs <= 0 || readTimeoutMs <= 0 || writeTimeoutMs <= 0) {
            throw new IllegalArgumentException("SMTP timeouts must be greater than zero");
        }
        if (heloName == null || !HELO_NAME.matcher(heloName).matches()) {
            throw new IllegalArgumentException("notification.smtp.helo-name must be a plain host name");
        }
        this.hostValidator = hostValidator;
        this.allowUnencrypted = allowUnencrypted;
        this.connectionTimeoutMs = connectionTimeoutMs;
        this.readTimeoutMs = readTimeoutMs;
        this.writeTimeoutMs = writeTimeoutMs;
        this.heloName = heloName;

        if (hostValidator.allowsPrivateHosts()) {
            log.warn("SMTP: private and internal hosts are ALLOWED (notification.smtp.allow-private-hosts). "
                    + "Development only: never enable this in production.");
        }
        if (allowUnencrypted) {
            log.warn("SMTP: unencrypted connections are ALLOWED (notification.smtp.allow-unencrypted). "
                    + "Development only: never enable this in production.");
        }
    }

    @Override
    public Channel channel() {
        return Channel.EMAIL;
    }

    @Override
    public String providerType() {
        return PROVIDER_TYPE;
    }

    @Override
    public List<String> validate(Map<String, Object> settings, Map<String, String> credentials) {
        List<String> problems = new ArrayList<>();

        rejectUnknown("setting", settings.keySet(), SETTING_FIELDS, problems);
        rejectUnknown("credential", credentials.keySet(), CREDENTIAL_FIELDS, problems);

        String host = text(settings, HOST, MAX_TEXT_LENGTH, problems);
        if (host != null) {
            problems.addAll(hostValidator.checkHost(HOST, host));     // syntax and literal IPs, no network
        }

        validatePort(settings, problems);

        String security = text(settings, SECURITY, MAX_TEXT_LENGTH, problems);
        if (security != null) {
            Security mode = Security.parse(security);
            if (mode == null) {
                problems.add("security must be one of: starttls, ssl, none");
            } else if (mode == Security.NONE && !allowUnencrypted) {
                problems.add("security 'none' (unencrypted SMTP) is not allowed");
            }
        }

        String from = text(settings, FROM_ADDRESS, MAX_TEXT_LENGTH, problems);
        if (from != null && !isPlainAddress(from)) {
            problems.add(FROM_ADDRESS + " must be a single valid email address");
        }

        text(credentials, USERNAME, MAX_TEXT_LENGTH, problems);
        text(credentials, PASSWORD, MAX_PASSWORD_LENGTH, problems);

        return problems;
    }

    @Override
    public SendResult send(EmailMessage message, String address, GatewayConfig gateway) {
        Map<String, Object> settings = gateway.settings();
        Map<String, String> credentials = gateway.credentials();

        // The gateway may have been saved before a rule existed: check again. Problem sentences name fields only.
        List<String> problems = validate(settings, credentials);
        if (!problems.isEmpty()) {
            return new SendResult.PermanentFailure(
                    "The gateway configuration is no longer valid: " + String.join("; ", problems));
        }
        if (!isPlainAddress(address)) {
            return new SendResult.PermanentFailure(RECIPIENT_INVALID);
        }

        String host = (String) settings.get(HOST);
        int port = ((Number) settings.get(PORT)).intValue();
        Security security = Security.parse((String) settings.get(SECURITY));
        String from = (String) settings.get(FROM_ADDRESS);

        MimeMessage mime;
        try {
            mime = buildMessage(message, from, address);
        } catch (MessagingException e) {
            log.warn("SMTP: message could not be built ({})", e.getClass().getSimpleName());
            return new SendResult.PermanentFailure(MESSAGE_NOT_BUILT);
        }

        // Resolve now, judge every address, then connect to one of THOSE addresses (not to the name).
        OutboundHostValidator.Resolution resolution = hostValidator.resolve(host);
        if (resolution instanceof OutboundHostValidator.Resolution.Rejected) {
            log.warn("SMTP: destination rejected by the outbound host policy");
            return new SendResult.PermanentFailure(HOST_NOT_ALLOWED);
        }
        if (!(resolution instanceof OutboundHostValidator.Resolution.Allowed allowed)) {
            log.warn("SMTP: host name did not resolve");
            return new SendResult.TemporaryFailure(CONNECT_FAILED);
        }

        String username = credentials.get(USERNAME);
        String password = credentials.get(PASSWORD);
        List<InetAddress> candidates = allowed.addresses();
        int attempts = Math.min(candidates.size(), MAX_ATTEMPTS);

        for (int i = 0; i < attempts; i++) {
            try {
                return transmit(mime, host, port, security, username, password, candidates.get(i));
            } catch (MailConnectException e) {
                // Nothing was connected, so the next validated address is safe to try.
                log.warn("SMTP: connection failed (address {} of {})", i + 1, attempts);
            } catch (MessagingException e) {
                SendResult result = classify(e);
                log.warn("SMTP: send failed: {} replyCode={} outcome={}",
                        e.getClass().getSimpleName(), replyCodeOf(e), result.getClass().getSimpleName());
                return result;
            }
        }
        return new SendResult.TemporaryFailure(CONNECT_FAILED);
    }

    private SendResult transmit(MimeMessage message, String host, int port, Security security,
                                String username, String password, InetAddress pinned) throws MessagingException {
        Session session = Session.getInstance(sessionProperties(pinned, security));
        Transport transport = session.getTransport("smtp");
        try {
            // The tenant's host NAME is passed, so TLS checks the certificate and sends SNI for it; the
            // socket factory in the session properties decides which address is really connected to.
            transport.connect(host, port, username, password);
            transport.sendMessage(message, message.getAllRecipients());
        } finally {
            // A failure while closing must never turn an accepted message into a failure: that would cause a duplicate.
            try {
                transport.close();
            } catch (MessagingException e) {
                log.debug("SMTP: closing the connection failed ({})", e.getClass().getSimpleName());
            }
        }
        // SMTP gives no provider message id; the Message-ID we generated is what the tenant can trace in its own logs.
        return new SendResult.Accepted(message.getMessageID());
    }

    private Properties sessionProperties(InetAddress pinned, Security security) {
        Properties p = new Properties();
        p.put("mail.smtp.auth", "true");
        p.put("mail.smtp.localhost", heloName);                      // not our internal host name
        p.put("mail.smtp.connectiontimeout", String.valueOf(connectionTimeoutMs));
        p.put("mail.smtp.timeout", String.valueOf(readTimeoutMs));
        p.put("mail.smtp.writetimeout", String.valueOf(writeTimeoutMs));
        p.put("mail.smtp.sendpartial", "false");

        // The pin. The factory is an OBJECT (Properties.put), not a class name. fallback MUST be false:
        // Angus defaults to true, which silently retries with an un-pinned connection when this one fails.
        p.put("mail.smtp.socketFactory", new PinnedSocketFactory(pinned));
        p.put("mail.smtp.socketFactory.fallback", "false");

        switch (security) {
            case STARTTLS -> {
                p.put("mail.smtp.starttls.enable", "true");
                p.put("mail.smtp.starttls.required", "true");        // required, never opportunistic
                requireVerifiedTls(p);
            }
            case SSL -> {
                p.put("mail.smtp.ssl.enable", "true");
                requireVerifiedTls(p);
            }
            case NONE -> {
                // Development only: validate() refuses this unless notification.smtp.allow-unencrypted is on.
            }
        }
        return p;
    }

    private static void requireVerifiedTls(Properties p) {
        p.put("mail.smtp.ssl.checkserveridentity", "true");          // certificate must match the host name
        p.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");
        // mail.smtp.ssl.trust is deliberately NOT set: it would switch certificate trust off.
    }

    private MimeMessage buildMessage(EmailMessage message, String from, String to) throws MessagingException {
        String subject = message.subject();
        if (subject.indexOf('\r') >= 0 || subject.indexOf('\n') >= 0) {
            throw new MessagingException("Line break in subject");          // the builder strips these; defence in depth
        }
        String domain = from.substring(from.indexOf('@') + 1);

        MimeMessage mime = new MimeMessage(BUILD_SESSION) {
            // The default Message-ID uses this server's host name, which would reveal it to every recipient.
            @Override
            protected void updateMessageID() throws MessagingException {
                setHeader("Message-ID", "<" + UUID.randomUUID() + "@" + domain + ">");
            }
        };
        mime.setFrom(new InternetAddress(from, true));
        mime.setRecipient(Message.RecipientType.TO, new InternetAddress(to, true));
        mime.setSubject(subject, "UTF-8");
        mime.setSentDate(new Date());

        String text = message.textBody();
        String html = message.htmlBody();
        if (text != null && html != null) {
            MimeMultipart alternative = new MimeMultipart("alternative");
            MimeBodyPart plain = new MimeBodyPart();
            plain.setText(text, "UTF-8", "plain");
            MimeBodyPart rich = new MimeBodyPart();
            rich.setText(html, "UTF-8", "html");
            alternative.addBodyPart(plain);                                 // plainest first, richest last
            alternative.addBodyPart(rich);
            mime.setContent(alternative);
        } else if (html != null) {
            mime.setText(html, "UTF-8", "html");
        } else {
            mime.setText(text, "UTF-8", "plain");
        }
        mime.saveChanges();
        return mime;
    }

    /**
     * Sorts a Jakarta Mail failure into the two retry outcomes. Reasons are fixed sentences: the server's
     * own text can contain the recipient address, a banner or network details and is never passed on.
     * 4xx replies are temporary, 5xx permanent (RFC 5321). Package-private so tests can feed it exceptions.
     */
    static SendResult classify(MessagingException e) {
        List<Throwable> chain = chainOf(e);

        for (Throwable t : chain) {
            if (t instanceof AuthenticationFailedException auth) {
                String text = auth.getMessage();
                if (text != null && text.startsWith("No authentication mechanisms")) {
                    return new SendResult.PermanentFailure(AUTH_UNSUPPORTED);
                }
                int code = leadingReplyCode(text);
                return code >= 400 && code < 500
                        ? new SendResult.TemporaryFailure(AUTH_TEMPORARY)
                        : new SendResult.PermanentFailure(AUTH_REJECTED);
            }
        }
        // A certificate that does not verify (wrong host name, untrusted, expired) will fail the same way again.
        for (Throwable t : chain) {
            if (t instanceof CertificateException) {
                return new SendResult.PermanentFailure(TLS_CERTIFICATE);
            }
        }
        for (Throwable t : chain) {
            if (t instanceof MessagingException m && m.getMessage() != null
                    && m.getMessage().startsWith("STARTTLS is required")) {
                return new SendResult.PermanentFailure(STARTTLS_UNSUPPORTED);
            }
        }
        if (e instanceof MailConnectException) {
            return new SendResult.TemporaryFailure(CONNECT_FAILED);
        }
        for (Throwable t : chain) {
            if (t instanceof SSLException) {
                return new SendResult.TemporaryFailure(TLS_FAILED);
            }
        }
        for (Throwable t : chain) {
            if (t instanceof SMTPAddressFailedException a) {
                return byReplyCode(a.getReturnCode(), RECIPIENT_REJECTED);
            }
        }
        for (Throwable t : chain) {
            if (t instanceof SMTPSenderFailedException s) {
                return byReplyCode(s.getReturnCode(), SENDER_REJECTED);
            }
        }
        for (Throwable t : chain) {
            if (t instanceof SMTPSendFailedException f) {
                return byReplyCode(f.getReturnCode(), MESSAGE_REJECTED);
            }
        }
        return new SendResult.TemporaryFailure(TEMPORARY_REJECTION);
    }

    private static SendResult byReplyCode(int code, String permanentReason) {
        return code >= 500 && code < 600
                ? new SendResult.PermanentFailure(permanentReason)
                : new SendResult.TemporaryFailure(TEMPORARY_REJECTION);
    }

    private static int replyCodeOf(Throwable e) {
        for (Throwable t : chainOf(e)) {
            if (t instanceof SMTPAddressFailedException a) return a.getReturnCode();
            if (t instanceof SMTPSenderFailedException s) return s.getReturnCode();
            if (t instanceof SMTPSendFailedException f) return f.getReturnCode();
        }
        return -1;
    }

    // The exception, then everything it wraps or chains to, each once, bounded.
    private static List<Throwable> chainOf(Throwable start) {
        List<Throwable> found = new ArrayList<>();
        Deque<Throwable> todo = new ArrayDeque<>();
        todo.add(start);
        while (!todo.isEmpty() && found.size() < 16) {
            Throwable t = todo.poll();
            if (t == null || found.stream().anyMatch(known -> known == t)) {
                continue;
            }
            found.add(t);
            if (t.getCause() != null) {
                todo.add(t.getCause());
            }
            if (t instanceof MessagingException m && m.getNextException() != null) {
                todo.add(m.getNextException());
            }
        }
        return found;
    }

    private static int leadingReplyCode(String text) {
        if (text != null && text.length() >= 3
                && Character.isDigit(text.charAt(0)) && Character.isDigit(text.charAt(1)) && Character.isDigit(text.charAt(2))) {
            return Integer.parseInt(text.substring(0, 3));
        }
        return -1;
    }

    /** One plain address ("a@b.com"): no display name, no group, no whitespace, no control or non-ASCII characters. */
    static boolean isPlainAddress(String value) {
        if (value == null || value.length() > 254) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c <= ' ' || c >= 127) {
                return false;
            }
        }
        try {
            InternetAddress parsed = new InternetAddress(value, true);
            parsed.validate();
            return !parsed.isGroup() && value.equals(parsed.getAddress());
        } catch (AddressException e) {
            return false;
        }
    }

    private static void validatePort(Map<String, Object> settings, List<String> problems) {
        Object value = settings.get(PORT);
        if (value == null) {
            problems.add(PORT + " is required");
            return;
        }
        boolean whole = value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte;
        if (!whole) {
            problems.add(PORT + " must be a whole number");
            return;
        }
        // Compared as a long BEFORE narrowing: 4294967321 would otherwise wrap around to 25 as an int.
        long port = ((Number) value).longValue();
        if (port < 0 || port > 65535 || !ALLOWED_PORTS.contains((int) port)) {
            problems.add(PORT + " must be one of 25, 465, 587, 2525");
        }
    }

    // A required text field. The problem names the field, never the value.
    private static String text(Map<String, ?> values, String field, int maxLength, List<String> problems) {
        Object value = values.get(field);
        if (value == null) {
            problems.add(field + " is required");
            return null;
        }
        if (!(value instanceof String text)) {
            problems.add(field + " must be text");
            return null;
        }
        if (text.isBlank()) {
            problems.add(field + " must not be blank");
            return null;
        }
        if (text.length() > maxLength) {
            problems.add(field + " must be at most " + maxLength + " characters");
            return null;
        }
        return text;
    }

    // Unknown fields are rejected so junk (or a secret in the wrong place) is never stored. Only the field NAMES are echoed.
    private static void rejectUnknown(String what, Set<String> given, Set<String> allowed, List<String> problems) {
        List<String> unknown = given.stream()
                .filter(name -> !allowed.contains(name))
                .sorted()
                .limit(5)
                .map(name -> name.replaceAll("\\p{Cntrl}", "?"))
                .map(name -> name.length() > 32 ? name.substring(0, 32) + "..." : name)
                .toList();
        if (!unknown.isEmpty()) {
            problems.add("unknown " + what + " field(s): " + String.join(", ", unknown));
        }
    }
}

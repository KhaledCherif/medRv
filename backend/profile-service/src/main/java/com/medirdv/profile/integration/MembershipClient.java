package com.medirdv.profile.integration;

import com.medirdv.profile.core.ProfileException;

import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.xml.sax.InputSource;

@Component
public class MembershipClient {
    private final String endpoint;
    private final String secret;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();

    MembershipClient(@Value("${profile.insurance-url:http://127.0.0.1:8088/soap/insurance/v1}") String endpoint,
                     @Value("${profile.insurance-secret:}") String secret) { this.endpoint = endpoint; this.secret = secret; }

    public void verify(UUID patientId, String number) {
        try {
            URI uri = URI.create(endpoint);
            if (!("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme()) && (Boolean.parseBoolean(System.getenv("MEDIRDV_LOCAL_PLAINTEXT")) || "localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost()) || "[::1]".equals(uri.getHost())))) || secret.length() < 32) throw new IllegalStateException();
            String body = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><s:Envelope xmlns:s=\"http://schemas.xmlsoap.org/soap/envelope/\" xmlns:i=\"urn:medirdv:insurance-service:v1\"><s:Body><i:CheckMembershipRequest><i:requestId>" + UUID.randomUUID() + "</i:requestId><i:caller><i:callerId>profile-service</i:callerId><i:callerRole>PROFILE</i:callerRole></i:caller><i:patientId>" + patientId + "</i:patientId><i:memberNumber>" + escape(number) + "</i:memberNumber></i:CheckMembershipRequest></s:Body></s:Envelope>";
            var req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3)).header("Content-Type", "text/xml; charset=utf-8").header("SOAPAction", "urn:medirdv:insurance-service:v1/CheckMembership").header("X-Service-Secret", secret).POST(HttpRequest.BodyPublishers.ofString(body)).build();
            var response = client.send(req, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200 || response.body().length() > 16384) throw new IllegalStateException();
            DocumentBuilderFactory f = DocumentBuilderFactory.newInstance(); f.setNamespaceAware(true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, ""); f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var doc = f.newDocumentBuilder().parse(new InputSource(new StringReader(response.body())));
            var root = doc.getDocumentElement();
            if (!"http://schemas.xmlsoap.org/soap/envelope/".equals(root.getNamespaceURI()) || !"Envelope".equals(root.getLocalName())) throw new IllegalStateException();
            var bodies = root.getElementsByTagNameNS("http://schemas.xmlsoap.org/soap/envelope/", "Body");
            if (bodies.getLength() != 1) throw new IllegalStateException();
            var responses = ((org.w3c.dom.Element) bodies.item(0)).getElementsByTagNameNS("urn:medirdv:insurance-service:v1", "CheckMembershipResponse");
            if (responses.getLength() != 1) throw new IllegalStateException();
            var statuses = ((org.w3c.dom.Element) responses.item(0)).getElementsByTagNameNS("urn:medirdv:insurance-service:v1", "status");
            if (statuses.getLength() != 1) throw new IllegalStateException();
            switch (statuses.item(0).getTextContent()) {
                case "ACTIVE" -> { return; }
                case "INACTIVE" -> throw new ProfileException(HttpStatus.UNPROCESSABLE_ENTITY, "MEMBERSHIP_INACTIVE", "Membership is inactive.");
                case "NOT_FOUND" -> throw new ProfileException(HttpStatus.UNPROCESSABLE_ENTITY, "MEMBERSHIP_NOT_FOUND", "Membership was not found.");
                default -> throw new IllegalStateException();
            }
        } catch (ProfileException ex) { throw ex; }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw unavailable(); }
        catch (Exception ex) { throw unavailable(); }
    }
    private static String escape(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;"); }
    private static ProfileException unavailable() { return new ProfileException(HttpStatus.SERVICE_UNAVAILABLE, "MEMBERSHIP_VERIFICATION_UNAVAILABLE", "Membership verification is temporarily unavailable."); }
}

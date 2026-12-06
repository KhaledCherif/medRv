package com.medirdv.appointment.integration;

import com.medirdv.appointment.core.AppointmentActor;
import com.medirdv.appointment.core.AppointmentException;

import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.SchemaFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;
import org.xml.sax.InputSource;

@Component
public class DeclarationClient {
    private static final String NS = "urn:medirdv:insurance-service:v1", SOAP = "http://schemas.xmlsoap.org/soap/envelope/";
    private final String endpoint, secret;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NEVER).build();
    DeclarationClient(@Value("${appointment.insurance-url:http://127.0.0.1:8088/soap/insurance/v1}") String endpoint, @Value("${appointment.insurance-secret:}") String secret) { this.endpoint = endpoint; this.secret = secret; }

    public UUID submit(UUID appointment, UUID patient, InsuranceEligibilityClient.SavedCheck check) {
        String payload = "<i:SubmitDeclarationRequest>" + tag("requestId", UUID.randomUUID().toString()) + caller("appointment-service", "SERVICE")
                + tag("idempotencyKey", "declaration-" + appointment) + tag("appointmentId", appointment.toString()) + tag("patientId", patient.toString())
                + tag("eligibilityCheckId", check.id().toString()) + tag("serviceCode", check.serviceCode()) + tag("serviceDate", check.serviceDate().toString()) + "</i:SubmitDeclarationRequest>";
        Element result = send("SubmitDeclaration", payload);
        if (!field(result, "appointmentId").equals(appointment.toString())) throw unavailable();
        try { return UUID.fromString(field(result, "declarationId")); } catch (IllegalArgumentException ex) { throw unavailable(); }
    }
    public Status status(UUID appointment, UUID declaration, AppointmentActor.Actor actor) {
        String payload = "<i:GetDeclarationStatusRequest>" + tag("requestId", UUID.randomUUID().toString()) + caller(actor.id().toString(), actor.role()) + tag("declarationId", declaration.toString()) + "</i:GetDeclarationStatusRequest>";
        Element result = send("GetDeclarationStatus", payload);
        if (!field(result, "appointmentId").equals(appointment.toString()) || !field(result, "declarationId").equals(declaration.toString())) throw unavailable();
        String updated = optionalField(result, "updatedAt");
        try { return new Status(appointment, field(result, "status"), updated == null ? null : Instant.parse(updated)); }
        catch (RuntimeException ex) { throw unavailable(); }
    }
    private Element send(String operation, String payload) {
        try {
            URI uri = URI.create(endpoint);
            if (!("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme()) && (Boolean.parseBoolean(System.getenv("MEDIRDV_LOCAL_PLAINTEXT")) || "localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost()) || "[::1]".equals(uri.getHost())))) || secret.getBytes(StandardCharsets.UTF_8).length < 32) throw new IllegalStateException();
            String xml = "<s:Envelope xmlns:s='" + SOAP + "' xmlns:i='" + NS + "'><s:Body>" + payload + "</s:Body></s:Envelope>";
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3)).header("Content-Type", "text/xml; charset=utf-8").header("SOAPAction", NS + "/" + operation).header("X-Service-Secret", secret).POST(HttpRequest.BodyPublishers.ofString(xml)).build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200 || response.body().length() > 16384) throw new IllegalStateException();
            var factory = DocumentBuilderFactory.newInstance(); factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true); factory.setFeature("http://xml.org/sax/features/external-general-entities", false); factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, ""); factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var root = factory.newDocumentBuilder().parse(new InputSource(new StringReader(response.body()))).getDocumentElement();
            if (!SOAP.equals(root.getNamespaceURI()) || !"Envelope".equals(root.getLocalName())) throw new IllegalStateException();
            var bodies = root.getElementsByTagNameNS(SOAP, "Body");
            if (bodies.getLength() != 1 || bodies.item(0).getParentNode() != root) throw new IllegalStateException();
            var responses = ((Element) bodies.item(0)).getElementsByTagNameNS(NS, operation + "Response");
            if (responses.getLength() != 1 || responses.item(0).getParentNode() != bodies.item(0)) throw new IllegalStateException();
            Element result = (Element) responses.item(0);
            var sf = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI); sf.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, ""); sf.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            try (var schema = getClass().getResourceAsStream("/contract/insurance-service-types.xsd")) { if (schema == null) throw new IllegalStateException(); sf.newSchema(new StreamSource(schema)).newValidator().validate(new DOMSource(result)); }
            return result;
        } catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw unavailable(); }
        catch (Exception ex) { throw unavailable(); }
    }
    private static String caller(String id, String role) { return "<i:caller>" + tag("callerId", id) + tag("callerRole", role) + "</i:caller>"; }
    private static String tag(String name, String value) { return "<i:" + name + ">" + value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;") + "</i:" + name + ">"; }
    private static String optionalField(Element parent, String name) { var nodes = parent.getElementsByTagNameNS(NS, name); if (nodes.getLength() > 1) throw unavailable(); return nodes.getLength() == 0 ? null : nodes.item(0).getTextContent(); }
    private static String field(Element parent, String name) { var value = optionalField(parent, name); if (value == null) throw unavailable(); return value; }
    private static AppointmentException unavailable() { return new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "DECLARATION_UNAVAILABLE", "Declaration service is temporarily unavailable."); }
    public record Status(UUID appointmentId, String status, Instant updatedAt) {}
}

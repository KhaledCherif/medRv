package com.medirdv.appointment.integration;

import com.medirdv.appointment.core.AppointmentException;
import com.medirdv.appointment.core.EligibilityInput;

import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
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
public class InsuranceEligibilityClient {
    private static final String NS = "urn:medirdv:insurance-service:v1", SOAP = "http://schemas.xmlsoap.org/soap/envelope/";
    private final String endpoint, secret;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NEVER).build();

    InsuranceEligibilityClient(@Value("${appointment.insurance-url:http://127.0.0.1:8088/soap/insurance/v1}") String endpoint,
                               @Value("${appointment.insurance-secret:}") String secret) { this.endpoint = endpoint; this.secret = secret; }

    public Result check(UUID patient, EligibilityInput input) {
            var m = input.member();
            String member = tag("memberNumber", m.memberNumber()) + optional("insurerCode", m.insurerCode()) + tag("givenName", m.givenName()) + tag("familyName", m.familyName()) + optional("dateOfBirth", m.dateOfBirth());
            String payload = "<i:CheckEligibilityRequest>" + tag("requestId", UUID.randomUUID().toString())
                    + "<i:caller>" + tag("callerId", patient.toString()) + tag("callerRole", "PATIENT") + "</i:caller>" + tag("patientId", patient.toString())
                    + "<i:member>" + member + "</i:member>" + tag("doctorId", input.doctorId().toString()) + tag("slotId", input.slotId().toString())
                    + tag("serviceCode", input.serviceCode()) + tag("serviceDate", input.serviceDate().toString()) + "</i:CheckEligibilityRequest>";
            var result = send("CheckEligibility", payload, patient);
            if (!result.doctorId().equals(input.doctorId()) || !result.slotId().equals(input.slotId()) || !result.serviceCode().equals(input.serviceCode()) || !result.serviceDate().equals(input.serviceDate())) throw unavailable();
            return new Result(result.id(), result.doctorId(), result.slotId(), result.outcome(), result.checkedAt(), result.decisionRequired(), result.expiresAt(), result.message());
    }

    public SavedCheck read(UUID patient, UUID checkId) {
        String payload = "<i:GetEligibilityCheckRequest>" + tag("requestId", UUID.randomUUID().toString())
                + "<i:caller>" + tag("callerId", patient.toString()) + tag("callerRole", "PATIENT") + "</i:caller>"
                + tag("eligibilityCheckId", checkId.toString()) + "</i:GetEligibilityCheckRequest>";
        var result = send("GetEligibilityCheck", payload, patient);
        if (!result.id().equals(checkId)) throw unavailable();
        return result;
    }

    private SavedCheck send(String operation, String payload, UUID patient) {
        try {
            URI uri = URI.create(endpoint);
            if (!("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme()) && (Boolean.parseBoolean(System.getenv("MEDIRDV_LOCAL_PLAINTEXT")) || "localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost()) || "[::1]".equals(uri.getHost())))) || secret.getBytes(StandardCharsets.UTF_8).length < 32) throw new IllegalStateException();
            String xml = "<s:Envelope xmlns:s='" + SOAP + "' xmlns:i='" + NS + "'><s:Body>" + payload + "</s:Body></s:Envelope>";
            var request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3)).header("Content-Type", "text/xml; charset=utf-8")
                    .header("SOAPAction", "urn:medirdv:insurance-service:v1/" + operation).header("X-Service-Secret", secret).POST(HttpRequest.BodyPublishers.ofString(xml)).build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 404 && operation.equals("GetEligibilityCheck"))
                throw new AppointmentException(HttpStatus.CONFLICT, "ELIGIBILITY_INVALID", "Eligibility check is invalid or expired.");
            if (response.statusCode() != 200 || response.body().length() > 16384) throw new IllegalStateException();
            var f = DocumentBuilderFactory.newInstance(); f.setNamespaceAware(true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false); f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            f.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, ""); f.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var root = f.newDocumentBuilder().parse(new InputSource(new StringReader(response.body()))).getDocumentElement();
            if (!SOAP.equals(root.getNamespaceURI()) || !"Envelope".equals(root.getLocalName())) throw new IllegalStateException();
            var bodies = root.getElementsByTagNameNS(SOAP, "Body");
            if (bodies.getLength() != 1 || bodies.item(0).getParentNode() != root) throw new IllegalStateException();
            var responses = ((Element) bodies.item(0)).getElementsByTagNameNS(NS, operation + "Response");
            if (responses.getLength() != 1 || responses.item(0).getParentNode() != bodies.item(0)) throw new IllegalStateException();
            Element result = (Element) responses.item(0);
            var sf = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            sf.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, ""); sf.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            try (var schema = getClass().getResourceAsStream("/contract/insurance-service-types.xsd")) {
                if (schema == null) throw new IllegalStateException();
                sf.newSchema(new StreamSource(schema)).newValidator().validate(new DOMSource(result));
            }
            if (!field(result, "patientId").equals(patient.toString())) throw new IllegalStateException();
            String outcome = field(result, "outcome"), decisionText = field(result, "decisionRequired");
            boolean decision = "true".equals(decisionText) || "1".equals(decisionText);
            if (decision == outcome.equals("COVERED")) throw new IllegalStateException();
            String expiry = optionalField(result, "decisionExpiresAt"), message = optionalField(result, "message");
            return new SavedCheck(UUID.fromString(field(result, "eligibilityCheckId")), UUID.fromString(field(result, "doctorId")), UUID.fromString(field(result, "slotId")), outcome,
                    Instant.parse(field(result, "checkedAt")), decision, expiry == null ? null : Instant.parse(expiry), message, field(result, "serviceCode"), LocalDate.parse(field(result, "serviceDate")));
        } catch (AppointmentException ex) { throw ex; }
        catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw unavailable(); }
        catch (Exception ex) { throw unavailable(); }
    }

    private static String tag(String name, String value) { return "<i:" + name + ">" + value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;") + "</i:" + name + ">"; }
    private static String optional(String name, String value) { return value == null ? "" : tag(name, value); }
    private static String field(Element parent, String name) { String result = optionalField(parent, name); if (result == null) throw new IllegalStateException(); return result; }
    private static String optionalField(Element parent, String name) { var nodes = parent.getElementsByTagNameNS(NS, name); if (nodes.getLength() > 1) throw new IllegalStateException(); return nodes.getLength() == 0 ? null : nodes.item(0).getTextContent(); }
    private static AppointmentException unavailable() { return new AppointmentException(HttpStatus.SERVICE_UNAVAILABLE, "INSURANCE_UNAVAILABLE", "Insurance eligibility is temporarily unavailable."); }
    public record Result(UUID eligibilityCheckId, UUID doctorId, UUID slotId, String outcome, Instant checkedAt, boolean decisionRequired, Instant decisionExpiresAt, String message) {}
    public record SavedCheck(UUID id, UUID doctorId, UUID slotId, String outcome, Instant checkedAt, boolean decisionRequired, Instant expiresAt, String message, String serviceCode, LocalDate serviceDate) {}
}

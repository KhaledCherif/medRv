package com.medirdv.insurance;

import java.io.StringReader;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.time.LocalDate;
import java.util.UUID;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.dao.DataAccessException;
import org.springframework.web.bind.annotation.*;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

@RestController
class MembershipEndpoint {
    private static final String NS = "urn:medirdv:insurance-service:v1";
    private static final String SOAP = "http://schemas.xmlsoap.org/soap/envelope/";
    private static final Schema SCHEMA = loadSchema();
    private final String secret;
    private final String appointmentSecret;
    private final EligibilityService eligibility;
    private final DeclarationService declarations;
    private final String[] active;
    private final String[] inactive;

    MembershipEndpoint(@Value("${insurance.shared-secret:}") String secret,
                       @Value("${insurance.appointment-secret:}") String appointmentSecret,
                       @Value("${insurance.active-members:DEMO-ACTIVE}") String active,
                       @Value("${insurance.inactive-members:DEMO-INACTIVE}") String inactive, EligibilityService eligibility, DeclarationService declarations) {
        this.secret = secret;
        this.appointmentSecret = appointmentSecret;
        this.eligibility = eligibility;
        this.declarations = declarations;
        this.active = active.split(",");
        this.inactive = inactive.split(",");
    }

    @PostMapping(value = "/soap/insurance/v1", consumes = MediaType.TEXT_XML_VALUE, produces = MediaType.TEXT_XML_VALUE)
    ResponseEntity<String> check(@RequestHeader(value = "X-Service-Secret", required = false) String supplied, @RequestBody String xml, HttpServletRequest httpRequest) {
        String remote = httpRequest.getRemoteAddr();
        if (!("127.0.0.1".equals(remote) || "::1".equals(remote) || "0:0:0:0:0:0:0:1".equals(remote))) return fault(HttpStatus.FORBIDDEN, "FORBIDDEN");
        if (!matches(secret, supplied) && !matches(appointmentSecret, supplied))
            return fault(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
        if (xml.length() > 16384) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
            Element envelope = doc.getDocumentElement();
            if (!SOAP.equals(envelope.getNamespaceURI()) || !"Envelope".equals(envelope.getLocalName())) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
            NodeList bodies = envelope.getElementsByTagNameNS(SOAP, "Body");
            if (bodies.getLength() != 1) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
            Element body = (Element) bodies.item(0);
            if (body.getParentNode() != envelope) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
            int bodyElements = 0;
            for (var child = body.getFirstChild(); child != null; child = child.getNextSibling()) if (child instanceof Element) bodyElements++;
            if (bodyElements != 1) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
            NodeList checks = body.getElementsByTagNameNS(NS, "CheckEligibilityRequest");
            NodeList reads = body.getElementsByTagNameNS(NS, "GetEligibilityCheckRequest");
            NodeList requests = body.getElementsByTagNameNS(NS, "CheckMembershipRequest");
            NodeList submits = body.getElementsByTagNameNS(NS, "SubmitDeclarationRequest");
            NodeList statuses = body.getElementsByTagNameNS(NS, "GetDeclarationStatusRequest");
            if (checks.getLength() + reads.getLength() + requests.getLength() + submits.getLength() + statuses.getLength() != 1) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
            Element payload = (Element) (checks.getLength() == 1 ? checks.item(0) : reads.getLength() == 1 ? reads.item(0) : submits.getLength() == 1 ? submits.item(0) : statuses.getLength() == 1 ? statuses.item(0) : requests.item(0));
            if (payload.getParentNode() != body) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
            var validator = SCHEMA.newValidator();
            validator.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            validator.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            validator.validate(new DOMSource(payload));
            if (submits.getLength() == 1 || statuses.getLength() == 1) {
                if (!matches(appointmentSecret, supplied) || matches(secret, supplied)) return fault(HttpStatus.FORBIDDEN, "FORBIDDEN");
                return declaration(payload, submits.getLength() == 1);
            }
            if (checks.getLength() == 1 || reads.getLength() == 1) {
                if (!matches(appointmentSecret, supplied) || matches(secret, supplied)) return fault(HttpStatus.FORBIDDEN, "FORBIDDEN");
                return eligibility(checks.getLength() == 1 ? (Element) checks.item(0) : (Element) reads.item(0), checks.getLength() == 1);
            }
            if (!matches(secret, supplied)) return fault(HttpStatus.FORBIDDEN, "FORBIDDEN");
            if (requests.getLength() != 1) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
            Element request = (Element) requests.item(0);
            String member = field(request, "memberNumber");
            String patient = field(request, "patientId");
            String requestId = field(request, "requestId");
            NodeList callers = request.getElementsByTagNameNS(NS, "caller");
            if (callers.getLength() != 1 || !"PROFILE".equals(field((Element) callers.item(0), "callerRole")) || field((Element) callers.item(0), "callerId").isBlank()
                    || patient.isBlank() || requestId.isBlank() || member.isBlank() || member.length() > 100) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
            String status = Arrays.stream(active).map(String::trim).anyMatch(member::equals) ? "ACTIVE"
                    : Arrays.stream(inactive).map(String::trim).anyMatch(member::equals) ? "INACTIVE" : "NOT_FOUND";
            return ResponseEntity.ok(envelope("<i:CheckMembershipResponse><i:status>" + status + "</i:status></i:CheckMembershipResponse>"));
        } catch (DeclarationService.Conflict ex) { return fault(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT"); }
        catch (DeclarationService.InvalidContext ex) { return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST"); }
        catch (DeclarationService.Unavailable ex) { return fault(HttpStatus.SERVICE_UNAVAILABLE, "PROVIDER_UNAVAILABLE"); }
        catch (DataAccessException ex) { return fault(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR"); }
        catch (Exception ex) { return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST"); }
    }

    private ResponseEntity<String> declaration(Element request, boolean submit) {
        NodeList callers = request.getElementsByTagNameNS(NS, "caller");
        if (callers.getLength() != 1 || !valid(field(request, "requestId"))) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
        Element caller = (Element) callers.item(0);
        String role = field(caller, "callerRole"), actor = field(caller, "callerId");
        if (!valid(actor)) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
        DeclarationService.Declaration declaration;
        if (submit) {
            if (!"SERVICE".equals(role) || !"appointment-service".equals(actor)) return fault(HttpStatus.FORBIDDEN, "FORBIDDEN");
            String key = field(request, "idempotencyKey"), appointment = field(request, "appointmentId"), patient = field(request, "patientId"), code = field(request, "serviceCode");
            NodeList members = request.getElementsByTagNameNS(NS, "member");
            if (!valid(key) || !valid(appointment) || !valid(patient) || !valid(code) || members.getLength() != 1) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
            Element member = (Element) members.item(0);
            String number = field(member, "memberNumber"), given = field(member, "givenName"), family = field(member, "familyName"), insurer = field(member, "insurerCode"), birth = field(member, "dateOfBirth");
            if (!valid(number) || !valid(given) || !valid(family) || insurer.length() > 100 || birth.length() > 100) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
            declaration = declarations.submit(new DeclarationService.Input(key, appointment, patient, UUID.fromString(field(request, "eligibilityCheckId")), number, insurer, given, family, birth, code, LocalDate.parse(field(request, "serviceDate"))));
        } else {
            if (!"PATIENT".equals(role) && !"DOCTOR".equals(role)) return fault(HttpStatus.FORBIDDEN, "FORBIDDEN");
            declaration = declarations.read(UUID.fromString(field(request, "declarationId")), role, actor);
            if (declaration == null) return fault(HttpStatus.NOT_FOUND, "NOT_FOUND");
        }
        String name = submit ? "SubmitDeclarationResponse" : "GetDeclarationStatusResponse";
        String timeField = submit ? "createdAt" : "updatedAt";
        return ResponseEntity.ok(envelope("<i:" + name + "><i:declarationId>" + declaration.id() + "</i:declarationId><i:appointmentId>" + escape(declaration.appointment()) + "</i:appointmentId><i:status>" + declaration.status() + "</i:status><i:" + timeField + ">" + declaration.created() + "</i:" + timeField + "></i:" + name + ">"));
    }

    private ResponseEntity<String> eligibility(Element request, boolean create) {
        NodeList callers = request.getElementsByTagNameNS(NS, "caller");
        if (callers.getLength() != 1 || !"PATIENT".equals(field((Element) callers.item(0), "callerRole"))) return fault(HttpStatus.FORBIDDEN, "FORBIDDEN");
        String patient = field((Element) callers.item(0), "callerId");
        if (!valid(patient) || !valid(field(request, "requestId"))) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
        EligibilityService.Check check;
        if (create) {
            String requestedPatient = field(request, "patientId");
            if (!patient.equals(requestedPatient)) return fault(HttpStatus.FORBIDDEN, "FORBIDDEN");
            String doctor = field(request, "doctorId"), slot = field(request, "slotId"), serviceCode = field(request, "serviceCode");
            NodeList members = request.getElementsByTagNameNS(NS, "member");
            if (members.getLength() != 1) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
            Element memberElement = (Element) members.item(0);
            String member = field(memberElement, "memberNumber");
            if (!valid(doctor) || !valid(slot) || !valid(serviceCode) || !valid(member) || !valid(field(memberElement, "givenName")) || !valid(field(memberElement, "familyName"))) return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST");
            check = eligibility.create(patient, doctor, slot, member, serviceCode, LocalDate.parse(field(request, "serviceDate")));
        } else {
            check = eligibility.find(UUID.fromString(field(request, "eligibilityCheckId")), patient);
            if (check == null) return fault(HttpStatus.NOT_FOUND, "NOT_FOUND");
        }
        String name = create ? "CheckEligibilityResponse" : "GetEligibilityCheckResponse";
        String result = "<i:" + name + "><i:eligibilityCheckId>" + check.id() + "</i:eligibilityCheckId><i:patientId>" + escape(check.patient()) + "</i:patientId><i:doctorId>" + escape(check.doctor()) + "</i:doctorId><i:slotId>" + escape(check.slot()) + "</i:slotId><i:outcome>" + check.outcome() + "</i:outcome><i:checkedAt>" + check.checked() + "</i:checkedAt><i:decisionRequired>" + !"COVERED".equals(check.outcome()) + "</i:decisionRequired><i:decisionExpiresAt>" + check.expires() + "</i:decisionExpiresAt><i:serviceCode>" + escape(check.serviceCode()) + "</i:serviceCode><i:serviceDate>" + check.serviceDate() + "</i:serviceDate></i:" + name + ">";
        return ResponseEntity.ok(envelope(result));
    }
    private static boolean valid(String value) { return value != null && !value.isBlank() && value.length() <= 100; }
    private static Schema loadSchema() {
        try {
            SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, ""); factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var stream = MembershipEndpoint.class.getResourceAsStream("/contract/insurance-service-types.xsd");
            if (stream == null) throw new IllegalStateException("Insurance schema missing");
            try (stream) { return factory.newSchema(new StreamSource(stream)); }
        } catch (Exception ex) { throw new IllegalStateException("Unable to load Insurance schema", ex); }
    }
    private static boolean matches(String expected, String supplied) { return expected != null && expected.length() >= 32 && supplied != null && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8)); }
    private static String escape(String s) { return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;"); }

    private static String field(Element parent, String name) {
        NodeList nodes = parent.getElementsByTagNameNS(NS, name);
        return nodes.getLength() == 1 ? nodes.item(0).getTextContent() : "";
    }
    private static ResponseEntity<String> fault(HttpStatus status, String code) {
        return ResponseEntity.status(status).contentType(MediaType.TEXT_XML).body(envelope("<s:Fault><faultcode>s:Client</faultcode><faultstring>Request rejected</faultstring><detail><i:ServiceFault><i:code>" + code + "</i:code><i:message>Request rejected</i:message></i:ServiceFault></detail></s:Fault>"));
    }
    private static String envelope(String body) { return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><s:Envelope xmlns:s=\"" + SOAP + "\" xmlns:i=\"" + NS + "\"><s:Body>" + body + "</s:Body></s:Envelope>"; }
}

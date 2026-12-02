package com.medirdv.insurance;

import java.io.StringReader;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

@RestController
class MembershipEndpoint {
    private static final String NS = "urn:medirdv:insurance-service:v1";
    private static final String SOAP = "http://schemas.xmlsoap.org/soap/envelope/";
    private final String secret;
    private final String[] active;
    private final String[] inactive;

    MembershipEndpoint(@Value("${insurance.shared-secret:}") String secret,
                       @Value("${insurance.active-members:DEMO-ACTIVE}") String active,
                       @Value("${insurance.inactive-members:DEMO-INACTIVE}") String inactive) {
        this.secret = secret;
        this.active = active.split(",");
        this.inactive = inactive.split(",");
    }

    @PostMapping(value = "/soap/insurance/v1", consumes = MediaType.TEXT_XML_VALUE, produces = MediaType.TEXT_XML_VALUE)
    ResponseEntity<String> check(@RequestHeader(value = "X-Service-Secret", required = false) String supplied, @RequestBody String xml, HttpServletRequest httpRequest) {
        String remote = httpRequest.getRemoteAddr();
        if (!("127.0.0.1".equals(remote) || "::1".equals(remote) || "0:0:0:0:0:0:0:1".equals(remote))) return fault(HttpStatus.FORBIDDEN, "FORBIDDEN");
        if (secret.length() < 32 || supplied == null || !MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8)))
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
            NodeList requests = ((Element) bodies.item(0)).getElementsByTagNameNS(NS, "CheckMembershipRequest");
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
        } catch (Exception ex) { return fault(HttpStatus.BAD_REQUEST, "INVALID_REQUEST"); }
    }

    private static String field(Element parent, String name) {
        NodeList nodes = parent.getElementsByTagNameNS(NS, name);
        return nodes.getLength() == 1 ? nodes.item(0).getTextContent() : "";
    }
    private static ResponseEntity<String> fault(HttpStatus status, String code) {
        return ResponseEntity.status(status).contentType(MediaType.TEXT_XML).body(envelope("<s:Fault><faultcode>s:Client</faultcode><faultstring>Request rejected</faultstring><detail><i:ServiceFault><i:code>" + code + "</i:code><i:message>Request rejected</i:message></i:ServiceFault></detail></s:Fault>"));
    }
    private static String envelope(String body) { return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><s:Envelope xmlns:s=\"" + SOAP + "\" xmlns:i=\"" + NS + "\"><s:Body>" + body + "</s:Body></s:Envelope>"; }
}

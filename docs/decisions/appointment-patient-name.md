# Patient names on appointment views

The appointment patient and assigned doctor may read the patient's display name through Appointment REST. Appointment Service first authorizes participation, then calls Profile Service's internal, service-authenticated name-only endpoint. Profile returns no insurance or other profile information. The internal endpoint is not exposed through the public Gateway. The services must establish and verify service identity before implementing this boundary. A failed lookup must not prevent viewing appointment details.

# Appointment completion policy

The assigned doctor may complete a confirmed appointment at or after its scheduled `startAt`. Appointment Service must check the actor, state and time using its own clock. The frontend check is only a convenience. A successful completion records `COMPLETED` and requests the insurance declaration workflow; it does not mean the declaration was accepted. The required idempotency key prevents repeated transition and declaration requests on retries. Declaration payload, failure recovery and status remain separate open implementation decisions.

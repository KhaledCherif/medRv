"""Synthetic check for the isolated medirdv-appointment-check Compose project only."""
import base64
import datetime as dt
import hashlib
import hmac
import json
from pathlib import Path
import subprocess
import time
import urllib.error
import urllib.request
import uuid

ROOT = Path(__file__).resolve().parents[3]
PROJECT = "medirdv-appointment-check"
PORT = 18090


def sql(service, statement):
    subprocess.run(["docker", "exec", f"{PROJECT}-{service}-db-1", "psql", "-U", "medirdv", "-d", "medirdv", "-v", "ON_ERROR_STOP=1", "-c", statement], check=True, capture_output=True)


def request(path, token=None, body=None, key=None):
    headers = {"Content-Type": "application/json"}
    if token: headers["Authorization"] = "Bearer " + token
    if key: headers["Idempotency-Key"] = key
    data = None if body is None else json.dumps(body).encode()
    try:
        with urllib.request.urlopen(urllib.request.Request(f"http://127.0.0.1:{PORT}" + path, data=data, headers=headers), timeout=15) as response:
            return response.status, json.loads(response.read() or b"{}")
    except urllib.error.HTTPError as exc:
        return exc.code, json.loads(exc.read() or b"{}")


def token(secret, user, session, role):
    def encode(value): return base64.urlsafe_b64encode(value).rstrip(b"=")
    now = int(time.time())
    header = encode(json.dumps({"alg": "HS256", "typ": "JWT"}).encode())
    body = encode(json.dumps({"iss": "medirdv-auth", "sub": str(user), "jti": str(session), "iat": now, "exp": now + 900, "roles": [role]}).encode())
    return b".".join((header, body, encode(hmac.new(secret.encode(), header + b"." + body, hashlib.sha256).digest()))).decode()


def main():
    config = dict(line.split("=", 1) for line in (ROOT / ".env").read_text().splitlines() if "=" in line and not line.lstrip().startswith("#"))
    ids = [uuid.uuid4() for _ in range(5)]
    patient, patient_session, doctor_user, doctor_session, doctor = ids
    sql("auth", f"INSERT INTO auth_users VALUES ('{patient}','container-patient-{patient}@example.test','PATIENT',true,now()), ('{doctor_user}','container-doctor-{doctor_user}@example.test','DOCTOR',true,now()); INSERT INTO access_sessions VALUES ('{patient_session}','{patient}',now()+interval '15 minutes',NULL), ('{doctor_session}','{doctor_user}',now()+interval '15 minutes',NULL)")
    sql("profile", f"INSERT INTO patient_profiles (patient_id, first_name, last_name, phone) VALUES ('{patient}','Synthetic','Patient','0123456789'); INSERT INTO doctor_profiles (doctor_id, user_id, display_name, timezone) VALUES ('{doctor}','{doctor_user}','Synthetic Doctor','UTC')")
    patient_token = token(config["AUTH_JWT_SECRET"], patient, patient_session, "PATIENT")
    doctor_token = token(config["AUTH_JWT_SECRET"], doctor_user, doctor_session, "DOCTOR")
    start = (dt.datetime.now(dt.timezone.utc) + dt.timedelta(days=2)).replace(hour=10, minute=0, second=0, microsecond=0)
    end = start + dt.timedelta(minutes=30)
    status, schedule = request("/api/v1/schedules", doctor_token, {"timezone": "UTC", "slots": [{"startAt": start.isoformat(), "endAt": end.isoformat()}]})
    if status != 201: raise RuntimeError(f"Schedule creation failed: HTTP {status}")
    slot = schedule["slots"][0]["slotId"]
    status, available = request(f"/api/v1/doctors/{doctor}/slots?from={start.isoformat().replace('+', '%2B')}&to={(end + dt.timedelta(minutes=1)).isoformat().replace('+', '%2B')}")
    if status != 200 or not available or available[0].get("timezone") != "UTC": raise RuntimeError(f"Availability failed: HTTP {status}")
    payload = {"doctorId": str(doctor), "slotId": slot, "member": {"memberNumber": "DEMO-ACTIVE", "givenName": "Synthetic", "familyName": "Patient"}, "serviceCode": "consultation", "serviceDate": start.date().isoformat()}
    status, eligibility = request("/api/v1/appointments/eligibility-checks", patient_token, payload)
    if status != 200 or eligibility.get("outcome") != "COVERED": raise RuntimeError(f"Eligibility failed: HTTP {status}")
    status, appointment = request("/api/v1/appointments", patient_token, {"doctorId": str(doctor), "slotId": slot, "eligibilityCheckId": eligibility["eligibilityCheckId"]}, "container-booking-1")
    if status != 201 or appointment.get("status") != "PENDING_CONFIRMATION": raise RuntimeError(f"Booking failed: HTTP {status}")
    path = "/api/v1/appointments/" + appointment["appointmentId"]
    status, contact = request(path + "/patient-name", doctor_token)
    if status != 200 or contact.get("phone") != "0123456789": raise RuntimeError(f"Patient contact failed: HTTP {status}")
    status, decision = request(path + "/confirm", doctor_token, {}, "container-confirm-1")
    if status != 200 or decision.get("status") != "CONFIRMED": raise RuntimeError(f"Confirmation failed: HTTP {status}")
    uninsured_start = start + dt.timedelta(hours=2)
    status, schedule = request("/api/v1/schedules", doctor_token, {"timezone": "UTC", "slots": [{"startAt": uninsured_start.isoformat(), "endAt": (uninsured_start + dt.timedelta(minutes=30)).isoformat()}]})
    if status != 201: raise RuntimeError(f"Uninsured schedule creation failed: HTTP {status}")
    uninsured_slot = schedule["slots"][0]["slotId"]
    uninsured_body = {"doctorId": str(doctor), "slotId": uninsured_slot, "withoutInsurance": True, "slotStartAt": uninsured_start.isoformat()}
    status, _ = request("/api/v1/appointments", patient_token, {**uninsured_body, "doctorId": str(uuid.uuid4())}, "uninsured-invalid-doctor")
    if status not in (400, 409): raise RuntimeError(f"Uninsured doctor/slot validation failed: HTTP {status}")
    status, uninsured = request("/api/v1/appointments", patient_token, uninsured_body, "uninsured-booking-1")
    if status != 201 or uninsured.get("eligibilityCheckId") is not None: raise RuntimeError(f"Uninsured booking failed: HTTP {status}")
    status, retry = request("/api/v1/appointments", patient_token, uninsured_body, "uninsured-booking-1")
    if status != 201 or retry.get("appointmentId") != uninsured["appointmentId"]: raise RuntimeError(f"Uninsured retry failed: HTTP {status}")
    uninsured_path = "/api/v1/appointments/" + uninsured["appointmentId"]
    status, _ = request(uninsured_path + "/confirm", doctor_token, {}, "uninsured-confirm-1")
    if status != 200: raise RuntimeError(f"Uninsured confirmation failed: HTTP {status}")
    sql("appointment", f"UPDATE appointments SET start_at = now() - interval '1 minute' WHERE appointment_id = '{uninsured['appointmentId']}'")
    status, completed = request(uninsured_path + "/complete", doctor_token, {}, "uninsured-complete-1")
    if status != 200 or completed.get("status") != "COMPLETED": raise RuntimeError(f"Uninsured completion failed: HTTP {status}")
    status, _ = request(uninsured_path + "/declaration", doctor_token)
    if status != 404: raise RuntimeError(f"Uninsured declaration should not exist: HTTP {status}")
    # Exercise decline and both cancellation actors on separate future slots.
    extra = []
    for index, action in enumerate(("decline", "patient-cancel", "doctor-cancel")):
        starts = start + dt.timedelta(hours=4 + index)
        status, schedule = request("/api/v1/schedules", doctor_token, {"timezone": "UTC", "slots": [{"startAt": starts.isoformat(), "endAt": (starts + dt.timedelta(minutes=30)).isoformat()}]})
        if status != 201: raise RuntimeError(f"Lifecycle schedule failed: HTTP {status}")
        booking = {"doctorId": str(doctor), "slotId": schedule["slots"][0]["slotId"], "withoutInsurance": True, "slotStartAt": starts.isoformat()}
        status, created = request("/api/v1/appointments", patient_token, booking, "lifecycle-book-" + action)
        if status != 201: raise RuntimeError(f"Lifecycle booking failed: HTTP {status}")
        event_path = "/api/v1/appointments/" + created["appointmentId"]
        token_for_action = patient_token if action == "patient-cancel" else doctor_token
        operation = "decline" if action == "decline" else "cancel"
        status, result = request(event_path + "/" + operation, token_for_action, {}, "lifecycle-" + action)
        expected = {"decline": "DECLINED", "patient-cancel": "CANCELLED_BY_PATIENT", "doctor-cancel": "CANCELLED_BY_DOCTOR"}[action]
        if status != 200 or result.get("status") != expected: raise RuntimeError(f"Lifecycle {action} failed: HTTP {status}")
        extra.append((created["appointmentId"], "APPOINTMENT_DECLINED" if action == "decline" else "APPOINTMENT_CANCELLED"))
    expected_notifications = [(appointment["appointmentId"], "APPOINTMENT_REQUESTED"), (appointment["appointmentId"], "APPOINTMENT_CONFIRMED"), (uninsured["appointmentId"], "APPOINTMENT_COMPLETED"), *extra]
    def notification_count(appointment_id, event_type):
        result = subprocess.run(["docker", "exec", f"{PROJECT}-notification-db-1", "psql", "-U", "medirdv", "-d", "medirdv", "-tAc", f"SELECT COUNT(*) FROM notifications WHERE related_appointment_id = '{appointment_id}' AND type = '{event_type}' AND recipient_id IN ('{patient}', '{doctor_user}')"], check=True, capture_output=True, text=True)
        return int(result.stdout.strip())
    for _ in range(30):
        if all(notification_count(appointment_id, event_type) == 2 for appointment_id, event_type in expected_notifications): break
        time.sleep(2)
    else: raise RuntimeError("Lifecycle notifications were not delivered to both participants")
    print("PASS: insured and uninsured bookings, retry, confirm, decline, both cancellations, completion and notifications for both participants")
    print("NOT TESTED: browser, real email, dead-letter replay")


if __name__ == "__main__": main()

"""Isolated synthetic cross-service smoke test. Requires Docker, Java and built service jars."""
import base64
import datetime as dt
import hashlib
import hmac
import json
import os
from pathlib import Path
import socket
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid

ROOT = Path(__file__).resolve().parents[3]
NAME = "medirdv-booking-isolated-check"
PASSWORD = "disposable-local-test-only"
JWT_SECRET = "disposable-auth-secret-for-local-test-only-123"
INSURANCE_SECRET = "disposable-insurance-secret-local-only-123456"
SCHEDULING_SECRET = "disposable-scheduling-secret-local-only-12345"
PROFILE_CONTACT_SECRET = "disposable-profile-contact-secret-local-only-123"
PORTS = (55437, 19081, 19082, 19083, 19084, 19088, 19093)
processes = []
container_created = False


def command(*args):
    return subprocess.run(args, check=True, capture_output=True, text=True).stdout.strip()


def sql(database, statement):
    return command("docker", "exec", NAME, "psql", "-U", "booking_test", "-d", database, "-tA", "-v", "ON_ERROR_STOP=1", "-c", statement)


def request(port, path, payload=None, headers=None):
    data = None if payload is None else json.dumps(payload).encode()
    req = urllib.request.Request(f"http://127.0.0.1:{port}{path}", data=data, headers={"Content-Type": "application/json", **(headers or {})})
    try:
        with urllib.request.urlopen(req, timeout=12) as response:
            return response.status, json.loads(response.read() or b"{}")
    except urllib.error.HTTPError as exc:
        return exc.code, json.loads(exc.read() or b"{}")


def wait_port(port):
    for _ in range(90):
        try:
            with socket.create_connection(("127.0.0.1", port), timeout=1):
                return
        except OSError:
            time.sleep(1)
    raise RuntimeError(f"Service did not start on port {port}")


def start(service, env):
    jar = ROOT / "backend" / service / "target" / f"{service}-0.0.1-SNAPSHOT.jar"
    if not jar.exists():
        raise RuntimeError(f"Missing jar: {jar}; build service first")
    java_home = os.environ.get("JAVA_HOME")
    if not java_home:
        raise RuntimeError("Set JAVA_HOME to the Java 17 JDK before running this test")
    java = Path(java_home) / "bin" / ("java.exe" if os.name == "nt" else "java")
    processes.append(subprocess.Popen([str(java), "-jar", str(jar)], env={**os.environ, **env}, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0)))


def jwt(patient, session, role="PATIENT"):
    def encode(value):
        return base64.urlsafe_b64encode(value).rstrip(b"=")
    now = int(time.time())
    header = encode(json.dumps({"alg": "HS256", "typ": "JWT"}).encode())
    body = encode(json.dumps({"iss": "medirdv-auth", "sub": str(patient), "jti": str(session), "iat": now, "exp": now + 900, "roles": [role]}).encode())
    signature = encode(hmac.new(JWT_SECRET.encode(), header + b"." + body, hashlib.sha256).digest())
    return b".".join((header, body, signature)).decode()


def main():
    global container_created
    for port in PORTS:
        with socket.socket() as sock:
            if sock.connect_ex(("127.0.0.1", port)) == 0:
                raise RuntimeError(f"Port {port} is in use; existing services were left untouched")
    command("docker", "run", "-d", "--name", NAME, "-e", "POSTGRES_USER=booking_test", "-e", "POSTGRES_PASSWORD=" + PASSWORD, "-e", "POSTGRES_DB=postgres", "-p", "127.0.0.1:55437:5432", "postgres:16")
    container_created = True
    wait_port(55437)
    for _ in range(30):
        try:
            sql("postgres", "SELECT 1")
            break
        except subprocess.CalledProcessError:
            time.sleep(1)
    for db in ("auth_test", "profile_test", "insurance_test", "scheduling_test", "appointment_test"):
        for attempt in range(30):
            try:
                sql("postgres", "CREATE DATABASE " + db)
                break
            except subprocess.CalledProcessError:
                if attempt == 29:
                    raise
                time.sleep(1)
    shared = {"SERVER_ADDRESS": "127.0.0.1", "PROFILE_APPOINTMENT_SECRET": PROFILE_CONTACT_SECRET}
    db = lambda name: f"jdbc:postgresql://127.0.0.1:55437/{name}_test"
    start("auth-service", {**shared, "AUTH_PORT": "19081", "AUTH_DB_URL": db("auth"), "AUTH_DB_USER": "booking_test", "AUTH_DB_PASSWORD": PASSWORD, "AUTH_JWT_SECRET": JWT_SECRET})
    start("profile-service", {**shared, "PROFILE_PORT": "19082", "PROFILE_DB_URL": db("profile"), "PROFILE_DB_USER": "booking_test", "PROFILE_DB_PASSWORD": PASSWORD, "PROFILE_AUTH_URL": "http://127.0.0.1:19081", "PROFILE_INSURANCE_ENCRYPTION_KEY": base64.b64encode(b"disposable-32-byte-key-material!").decode()})
    start("insurance-service", {**shared, "INSURANCE_PORT": "19088", "INSURANCE_DB_URL": db("insurance"), "INSURANCE_DB_USER": "booking_test", "INSURANCE_DB_PASSWORD": PASSWORD, "INSURANCE_APPOINTMENT_SECRET": INSURANCE_SECRET})
    start("scheduling-service", {**shared, "SCHEDULING_PORT": "19083", "SCHEDULING_DB_URL": db("scheduling"), "SCHEDULING_DB_USER": "booking_test", "SCHEDULING_DB_PASSWORD": PASSWORD, "SCHEDULING_GRPC_ENABLED": "true", "SCHEDULING_GRPC_PORT": "19093", "SCHEDULING_GRPC_SECRET": SCHEDULING_SECRET})
    start("appointment-service", {**shared, "APPOINTMENT_PORT": "19084", "APPOINTMENT_DB_URL": db("appointment"), "APPOINTMENT_DB_USER": "booking_test", "APPOINTMENT_DB_PASSWORD": PASSWORD, "APPOINTMENT_AUTH_URL": "http://127.0.0.1:19081", "APPOINTMENT_PROFILE_URL": "http://127.0.0.1:19082", "APPOINTMENT_INSURANCE_URL": "http://127.0.0.1:19088/soap/insurance/v1", "INSURANCE_APPOINTMENT_SECRET": INSURANCE_SECRET, "APPOINTMENT_SCHEDULING_PORT": "19093", "SCHEDULING_GRPC_SECRET": SCHEDULING_SECRET, "APPOINTMENT_BOOKING_RECOVERY_DELAY_MS": "2000"})
    for port in (19081, 19082, 19083, 19084, 19088, 19093):
        wait_port(port)
    patient, session, doctor, schedule, slot = [uuid.uuid4() for _ in range(5)]
    sql("auth_test", f"INSERT INTO auth_users VALUES ('{patient}','synthetic@example.test','PATIENT',true,now()); INSERT INTO access_sessions VALUES ('{session}','{patient}',now()+interval '15 minutes',NULL)")
    sql("profile_test", f"INSERT INTO patient_profiles (patient_id,first_name,last_name,phone) VALUES ('{patient}','Synthetic','Patient','0123456789')")
    start_at = (dt.datetime.now(dt.timezone.utc) + dt.timedelta(days=2)).replace(hour=10, minute=0, second=0, microsecond=0)
    end_at = start_at + dt.timedelta(minutes=30)
    sql("scheduling_test", f"INSERT INTO schedules VALUES ('{schedule}','{doctor}','UTC'); INSERT INTO slots (slot_id,schedule_id,doctor_id,start_at,end_at,status) VALUES ('{slot}','{schedule}','{doctor}','{start_at.isoformat()}','{end_at.isoformat()}','FREE')")
    auth = {"Authorization": "Bearer " + jwt(patient, session)}
    data = {"doctorId": str(doctor), "slotId": str(slot), "member": {"memberNumber": "DEMO-ACTIVE", "givenName": "Test", "familyName": "Patient"}, "serviceCode": "consultation", "serviceDate": start_at.date().isoformat()}
    checks = []
    for _ in range(2):
        status, result = request(19084, "/api/v1/appointments/eligibility-checks", data, auth)
        if status != 200 or result.get("outcome") != "COVERED":
            raise RuntimeError(f"Eligibility check failed: HTTP {status}, code {result.get('code')}")
        checks.append(result["eligibilityCheckId"])
    booking = {"doctorId": str(doctor), "slotId": str(slot), "eligibilityCheckId": checks[0]}
    headers = {**auth, "Idempotency-Key": "synthetic-booking-1"}
    status, first = request(19084, "/api/v1/appointments", booking, headers)
    if status != 201 or first.get("status") != "PENDING_CONFIRMATION":
        raise RuntimeError(f"Booking failed: HTTP {status}, code {first.get('code')}")
    status, repeat = request(19084, "/api/v1/appointments", booking, headers)
    if status != 201 or repeat.get("appointmentId") != first["appointmentId"]:
        raise RuntimeError(f"Idempotency check failed: HTTP {status}")
    status, conflict = request(19084, "/api/v1/appointments", {**booking, "eligibilityCheckId": checks[1]}, {**auth, "Idempotency-Key": "synthetic-booking-2"})
    if status != 409:
        raise RuntimeError(f"Slot conflict check failed: HTTP {status}, code {conflict.get('code')}")
    if sql("scheduling_test", f"SELECT status FROM slots WHERE slot_id='{slot}'") != "PENDING":
        raise RuntimeError("Scheduling slot is not PENDING")
    if sql("appointment_test", "SELECT count(*) FROM appointments") != "1":
        raise RuntimeError("Expected exactly one appointment")
    status, own_list = request(19084, "/api/v1/appointments/me?size=1", headers=auth)
    if status != 200 or own_list.get("totalItems") != 1 or own_list["items"][0]["appointmentId"] != first["appointmentId"]:
        raise RuntimeError(f"Patient appointment list failed: HTTP {status}")
    status, own_detail = request(19084, "/api/v1/appointments/" + first["appointmentId"], headers=auth)
    if status != 200 or own_detail.get("appointmentId") != first["appointmentId"]:
        raise RuntimeError(f"Patient appointment detail failed: HTTP {status}")
    other, other_session = uuid.uuid4(), uuid.uuid4()
    sql("auth_test", f"INSERT INTO auth_users VALUES ('{other}','other-synthetic@example.test','PATIENT',true,now()); INSERT INTO access_sessions VALUES ('{other_session}','{other}',now()+interval '15 minutes',NULL)")
    status, _ = request(19084, "/api/v1/appointments/" + first["appointmentId"], headers={"Authorization": "Bearer " + jwt(other, other_session)})
    if status != 403:
        raise RuntimeError(f"Patient ownership check failed: HTTP {status}")
    contact_path = "/api/v1/appointments/" + first["appointmentId"] + "/patient-name"
    status, _ = request(19084, contact_path, headers={"Authorization": "Bearer " + jwt(other, other_session)})
    if status != 403:
        raise RuntimeError(f"Patient contact ownership check failed: HTTP {status}")
    status, _ = request(19082, f"/api/v1/internal/patients/{patient}/display-name", headers=auth)
    if status != 401:
        raise RuntimeError(f"Internal contact authentication failed: HTTP {status}")
    status, contact = request(19084, contact_path, headers=auth)
    if status != 200 or contact != {"appointmentId": first["appointmentId"], "displayName": "Synthetic Patient", "phone": "0123456789"}:
        raise RuntimeError(f"Patient contact lookup failed: HTTP {status}")
    sql("profile_test", f"UPDATE patient_profiles SET phone = NULL WHERE patient_id = '{patient}'")
    status, contact = request(19084, contact_path, headers=auth)
    if status != 200 or "phone" in contact:
        raise RuntimeError(f"Optional phone lookup failed: HTTP {status}")
    sql("profile_test", f"DELETE FROM patient_profiles WHERE patient_id = '{patient}'")
    status, _ = request(19084, contact_path, headers=auth)
    detail_status, _ = request(19084, "/api/v1/appointments/" + first["appointmentId"], headers=auth)
    if status != 503 or detail_status != 200:
        raise RuntimeError(f"Missing profile isolation failed: contact HTTP {status}, detail HTTP {detail_status}")
    sql("profile_test", f"INSERT INTO patient_profiles (patient_id,first_name,last_name) VALUES ('{patient}','Synthetic','Patient')")
    recovery_slot = uuid.uuid4()
    recovery_start = start_at + dt.timedelta(hours=1)
    recovery_end = recovery_start + dt.timedelta(minutes=30)
    sql("scheduling_test", f"INSERT INTO slots (slot_id,schedule_id,doctor_id,start_at,end_at,status) VALUES ('{recovery_slot}','{schedule}','{doctor}','{recovery_start.isoformat()}','{recovery_end.isoformat()}','FREE')")
    status, recovered_check = request(19084, "/api/v1/appointments/eligibility-checks", {**data, "slotId": str(recovery_slot)}, auth)
    if status != 200:
        raise RuntimeError(f"Recovery eligibility failed: HTTP {status}")
    recovery_booking = {"doctorId": str(doctor), "slotId": str(recovery_slot), "eligibilityCheckId": recovered_check["eligibilityCheckId"]}
    recovery_headers = {**auth, "Idempotency-Key": "synthetic-recovery-1"}
    sql("appointment_test", "CREATE FUNCTION test_reject_insert() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'synthetic failure'; END $$; CREATE TRIGGER test_fail_insert BEFORE INSERT ON appointments FOR EACH ROW EXECUTE FUNCTION test_reject_insert()")
    status, _ = request(19084, "/api/v1/appointments", recovery_booking, recovery_headers)
    if status != 503:
        raise RuntimeError(f"Expected synthetic persistence failure, got HTTP {status}")
    if sql("scheduling_test", f"SELECT status FROM slots WHERE slot_id='{recovery_slot}'") != "PENDING":
        raise RuntimeError("Failure injection did not occur after reservation")
    if sql("appointment_test", "SELECT state FROM booking_attempts WHERE idempotency_key='synthetic-recovery-1'") != "PREPARED":
        raise RuntimeError("Failed booking did not retain a recoverable attempt")
    sql("appointment_test", "DROP TRIGGER test_fail_insert ON appointments; DROP FUNCTION test_reject_insert()")
    status, recovered = request(19084, "/api/v1/appointments", recovery_booking, recovery_headers)
    if status != 201 or recovered.get("status") != "PENDING_CONFIRMATION":
        raise RuntimeError(f"Recovery failed: HTTP {status}, code {recovered.get('code')}")
    if sql("appointment_test", "SELECT count(*) FROM appointments") != "2":
        raise RuntimeError("Recovery did not create exactly one additional appointment")
    doctor_user, doctor_session = uuid.uuid4(), uuid.uuid4()
    sql("auth_test", f"INSERT INTO auth_users VALUES ('{doctor_user}','doctor-synthetic@example.test','DOCTOR',true,now()); INSERT INTO access_sessions VALUES ('{doctor_session}','{doctor_user}',now()+interval '15 minutes',NULL)")
    sql("profile_test", f"INSERT INTO doctor_profiles (doctor_id,user_id,display_name,timezone) VALUES ('{doctor}','{doctor_user}','Synthetic Doctor','UTC')")
    doctor_auth = {"Authorization": "Bearer " + jwt(doctor_user, doctor_session, "DOCTOR")}
    status, contact = request(19084, contact_path, headers=doctor_auth)
    if status != 200 or contact.get("displayName") != "Synthetic Patient":
        raise RuntimeError(f"Doctor contact lookup failed: HTTP {status}")
    status, doctor_list = request(19084, "/api/v1/appointments/me", headers=doctor_auth)
    if status != 200 or doctor_list.get("totalItems") != 2:
        raise RuntimeError(f"Doctor list failed: HTTP {status}")
    sql("appointment_test", "CREATE FUNCTION test_reject_confirm() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.status = 'CONFIRMED' THEN RAISE EXCEPTION 'synthetic failure'; END IF; RETURN NEW; END $$; CREATE TRIGGER test_fail_confirm BEFORE UPDATE ON appointments FOR EACH ROW EXECUTE FUNCTION test_reject_confirm()")
    status, _ = request(19084, "/api/v1/appointments/" + first["appointmentId"] + "/confirm", {}, {**doctor_auth, "Idempotency-Key": "synthetic-confirm"})
    if status != 503 or sql("scheduling_test", f"SELECT status FROM slots WHERE slot_id='{slot}'") != "BOOKED":
        raise RuntimeError(f"Confirmation recovery setup failed: HTTP {status}")
    sql("appointment_test", "DROP TRIGGER test_fail_confirm ON appointments; DROP FUNCTION test_reject_confirm()")
    status, confirmed = request(19084, "/api/v1/appointments/" + first["appointmentId"] + "/confirm", {}, {**doctor_auth, "Idempotency-Key": "synthetic-confirm"})
    if status != 200 or confirmed.get("status") != "CONFIRMED" or sql("scheduling_test", f"SELECT status FROM slots WHERE slot_id='{slot}'") != "BOOKED":
        raise RuntimeError(f"Doctor confirmation failed: HTTP {status}, code {confirmed.get('code')}")
    status, repeated = request(19084, "/api/v1/appointments/" + first["appointmentId"] + "/confirm", {}, {**doctor_auth, "Idempotency-Key": "synthetic-confirm"})
    if status != 200 or repeated.get("status") != "CONFIRMED":
        raise RuntimeError(f"Doctor confirmation retry failed: HTTP {status}")
    status, declined = request(19084, "/api/v1/appointments/" + recovered["appointmentId"] + "/decline", {"reason": "Synthetic test"}, {**doctor_auth, "Idempotency-Key": "synthetic-decline"})
    if status != 200 or declined.get("status") != "DECLINED" or sql("scheduling_test", f"SELECT status FROM slots WHERE slot_id='{recovery_slot}'") != "FREE":
        raise RuntimeError(f"Doctor decline failed: HTTP {status}, code {declined.get('code')}")
    sql("appointment_test", "CREATE FUNCTION test_reject_cancel() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.status = 'CANCELLED_BY_PATIENT' THEN RAISE EXCEPTION 'synthetic failure'; END IF; RETURN NEW; END $$; CREATE TRIGGER test_fail_cancel BEFORE UPDATE ON appointments FOR EACH ROW EXECUTE FUNCTION test_reject_cancel()")
    cancel_headers = {**auth, "Idempotency-Key": "synthetic-cancel"}
    cancel_path = "/api/v1/appointments/" + first["appointmentId"] + "/cancel"
    status, _ = request(19084, cancel_path, {}, cancel_headers)
    if status != 503 or sql("scheduling_test", f"SELECT status FROM slots WHERE slot_id='{slot}'") != "FREE":
        raise RuntimeError(f"Cancellation recovery setup failed: HTTP {status}")
    sql("appointment_test", "DROP TRIGGER test_fail_cancel ON appointments; DROP FUNCTION test_reject_cancel()")
    status, cancelled = request(19084, cancel_path, {}, cancel_headers)
    if status != 200 or cancelled.get("status") != "CANCELLED_BY_PATIENT":
        raise RuntimeError(f"Patient cancellation recovery failed: HTTP {status}")
    status, repeat_cancel = request(19084, cancel_path, {}, cancel_headers)
    if status != 200 or repeat_cancel.get("status") != "CANCELLED_BY_PATIENT":
        raise RuntimeError(f"Patient cancellation retry failed: HTTP {status}")
    near_slot = uuid.uuid4()
    near_start = dt.datetime.now(dt.timezone.utc) + dt.timedelta(hours=2)
    sql("scheduling_test", f"INSERT INTO slots (slot_id,schedule_id,doctor_id,start_at,end_at,status) VALUES ('{near_slot}','{schedule}','{doctor}','{near_start.isoformat()}','{(near_start + dt.timedelta(minutes=30)).isoformat()}','FREE')")
    status, near_check = request(19084, "/api/v1/appointments/eligibility-checks", {**data, "slotId": str(near_slot), "serviceDate": near_start.date().isoformat()}, auth)
    if status != 200:
        raise RuntimeError(f"Near-term eligibility failed: HTTP {status}")
    status, near_booking = request(19084, "/api/v1/appointments", {"doctorId": str(doctor), "slotId": str(near_slot), "eligibilityCheckId": near_check["eligibilityCheckId"]}, {**auth, "Idempotency-Key": "near-booking"})
    if status != 201:
        raise RuntimeError(f"Near-term booking failed: HTTP {status}")
    near_path = "/api/v1/appointments/" + near_booking["appointmentId"] + "/cancel"
    status, _ = request(19084, near_path, {}, {**auth, "Idempotency-Key": "near-patient-cancel"})
    if status != 409:
        raise RuntimeError(f"Patient 24-hour rule failed: HTTP {status}")
    status, doctor_cancel = request(19084, near_path, {}, {**doctor_auth, "Idempotency-Key": "near-doctor-cancel"})
    if status != 200 or doctor_cancel.get("status") != "CANCELLED_BY_DOCTOR" or sql("scheduling_test", f"SELECT status FROM slots WHERE slot_id='{near_slot}'") != "FREE":
        raise RuntimeError(f"Doctor cancellation failed: HTTP {status}")
    completion_slot = uuid.uuid4()
    completion_start = start_at + dt.timedelta(hours=3)
    sql("scheduling_test", f"INSERT INTO slots (slot_id,schedule_id,doctor_id,start_at,end_at,status) VALUES ('{completion_slot}','{schedule}','{doctor}','{completion_start.isoformat()}','{(completion_start + dt.timedelta(minutes=30)).isoformat()}','FREE')")
    status, completion_check = request(19084, "/api/v1/appointments/eligibility-checks", {**data, "slotId": str(completion_slot)}, auth)
    if status != 200:
        raise RuntimeError(f"Completion eligibility failed: HTTP {status}")
    status, completion_booking = request(19084, "/api/v1/appointments", {"doctorId": str(doctor), "slotId": str(completion_slot), "eligibilityCheckId": completion_check["eligibilityCheckId"]}, {**auth, "Idempotency-Key": "completion-booking"})
    if status != 201:
        raise RuntimeError(f"Completion booking failed: HTTP {status}")
    complete_id = completion_booking["appointmentId"]
    status, _ = request(19084, "/api/v1/appointments/" + complete_id + "/confirm", {}, {**doctor_auth, "Idempotency-Key": "completion-confirm"})
    if status != 200:
        raise RuntimeError(f"Completion confirmation failed: HTTP {status}")
    sql("appointment_test", f"UPDATE appointments SET start_at = now() - interval '1 minute' WHERE appointment_id = '{complete_id}'")
    complete_path = "/api/v1/appointments/" + complete_id + "/complete"
    complete_headers = {**doctor_auth, "Idempotency-Key": "completion-key"}
    status, complete = request(19084, complete_path, {}, complete_headers)
    if status != 200 or complete.get("status") != "COMPLETED":
        raise RuntimeError(f"Completion failed: HTTP {status}, code {complete.get('code')}")
    for _ in range(25):
        status, declaration = request(19084, "/api/v1/appointments/" + complete_id + "/declaration", headers=auth)
        if status == 200:
            break
        time.sleep(1)
    if status != 200 or declaration.get("status") != "ACCEPTED":
        raise RuntimeError(f"Declaration failed: HTTP {status}, code {declaration.get('code')}")
    status, doctor_declaration = request(19084, "/api/v1/appointments/" + complete_id + "/declaration", headers=doctor_auth)
    if status != 200 or doctor_declaration.get("status") != "ACCEPTED":
        raise RuntimeError(f"Doctor declaration status failed: HTTP {status}")
    status, _ = request(19084, "/api/v1/appointments/" + complete_id + "/declaration", headers={"Authorization": "Bearer " + jwt(other, other_session)})
    if status != 403:
        raise RuntimeError(f"Declaration ownership check failed: HTTP {status}")
    status, repeat = request(19084, complete_path, {}, complete_headers)
    if status != 200 or repeat.get("status") != "COMPLETED" or sql("insurance_test", f"SELECT count(*) FROM declarations WHERE appointment_id = '{complete_id}'") != "1":
        raise RuntimeError(f"Completion retry failed: HTTP {status}")
    unavailable_slot = uuid.uuid4()
    unavailable_start = start_at + dt.timedelta(hours=4)
    sql("scheduling_test", f"INSERT INTO slots (slot_id,schedule_id,doctor_id,start_at,end_at,status) VALUES ('{unavailable_slot}','{schedule}','{doctor}','{unavailable_start.isoformat()}','{(unavailable_start + dt.timedelta(minutes=30)).isoformat()}','FREE')")
    status, unavailable_check = request(19084, "/api/v1/appointments/eligibility-checks", {**data, "slotId": str(unavailable_slot), "member": {**data["member"], "memberNumber": "DEMO-UNAVAILABLE"}}, auth)
    if status != 200 or unavailable_check.get("outcome") != "SERVICE_UNAVAILABLE":
        raise RuntimeError(f"Unavailable eligibility fixture failed: HTTP {status}")
    status, unavailable_booking = request(19084, "/api/v1/appointments", {"doctorId": str(doctor), "slotId": str(unavailable_slot), "eligibilityCheckId": unavailable_check["eligibilityCheckId"], "proceedDespiteOutcome": True}, {**auth, "Idempotency-Key": "unavailable-booking"})
    if status != 201:
        raise RuntimeError(f"Unavailable booking failed: HTTP {status}")
    unavailable_id = unavailable_booking["appointmentId"]
    status, _ = request(19084, "/api/v1/appointments/" + unavailable_id + "/confirm", {}, {**doctor_auth, "Idempotency-Key": "unavailable-confirm"})
    if status != 200:
        raise RuntimeError(f"Unavailable confirmation failed: HTTP {status}")
    sql("appointment_test", f"UPDATE appointments SET start_at = now() - interval '1 minute' WHERE appointment_id = '{unavailable_id}'")
    status, completed_unavailable = request(19084, "/api/v1/appointments/" + unavailable_id + "/complete", {}, {**doctor_auth, "Idempotency-Key": "unavailable-complete"})
    if status != 200 or completed_unavailable.get("status") != "COMPLETED":
        raise RuntimeError(f"Unavailable completion failed: HTTP {status}")
    time.sleep(5)
    status, _ = request(19084, "/api/v1/appointments/" + unavailable_id + "/declaration", headers=auth)
    if status != 404 or sql("insurance_test", f"SELECT count(*) FROM declarations WHERE appointment_id = '{unavailable_id}'") != "0":
        raise RuntimeError(f"Unavailable declaration should remain pending: HTTP {status}")
    processes[2].terminate()
    processes[2].wait(timeout=10)
    start("insurance-service", {**shared, "INSURANCE_PORT": "19088", "INSURANCE_DB_URL": db("insurance"), "INSURANCE_DB_USER": "booking_test", "INSURANCE_DB_PASSWORD": PASSWORD, "INSURANCE_APPOINTMENT_SECRET": INSURANCE_SECRET, "INSURANCE_DECLARATION_UNAVAILABLE_ENABLED": "false"})
    wait_port(19088)
    for _ in range(25):
        status, restored = request(19084, "/api/v1/appointments/" + unavailable_id + "/declaration", headers=auth)
        if status == 200:
            break
        time.sleep(1)
    if status != 200 or restored.get("status") != "REJECTED" or sql("insurance_test", f"SELECT count(*) FROM declarations WHERE appointment_id = '{unavailable_id}'") != "1":
        raise RuntimeError(f"Declaration retry after insurer recovery failed: HTTP {status}")
    print("PASS: real Auth, Profile, Insurance SOAP, Scheduling gRPC, and Appointment REST: booking, reads, decisions, cancellation, completion, declaration and recovery")
    print("NOT TESTED: Gateway, notifications, browser")


if __name__ == "__main__":
    try:
        main()
    except Exception as exc:
        print("Integration check failed:", str(exc), file=sys.stderr)
        sys.exit(1)
    finally:
        for process in processes:
            process.terminate()
        for process in processes:
            try:
                process.wait(timeout=10)
            except subprocess.TimeoutExpired:
                process.kill()
        if container_created:
            subprocess.run(["docker", "rm", "-f", NAME], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)

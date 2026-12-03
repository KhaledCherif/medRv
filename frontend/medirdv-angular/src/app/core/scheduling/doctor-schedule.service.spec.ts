import { HttpClient } from '@angular/common/http';
import { HttpClientTestingModule, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { TokenResponse } from '../auth/auth-api.models';
import { DoctorScheduleService } from './doctor-schedule.service';

describe('DoctorScheduleService', () => {
  const session: TokenResponse = { userId: 'user', accessToken: 'synthetic', tokenType: 'Bearer', expiresIn: 900, roles: ['DOCTOR'] };

  it('uses the own-schedules route and authenticated create request', () => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    const api = TestBed.inject(DoctorScheduleService);
    Object.defineProperty(api, 'useMockData', { value: false });
    const http = TestBed.inject(HttpTestingController);
    api.list(session).subscribe();
    const list = http.expectOne('/api/v1/schedules/me');
    expect(list.request.method).toBe('GET');
    expect(list.request.headers.get('Authorization')).toBe('Bearer synthetic');
    list.flush([]);
    const input = { timezone: 'Europe/Paris', slots: [{ startAt: '2030-01-02T10:00:00Z', endAt: '2030-01-02T10:30:00Z' }] };
    api.create(session, input).subscribe();
    const create = http.expectOne('/api/v1/schedules');
    expect(create.request.method).toBe('POST');
    expect(create.request.body).toEqual(input);
    create.flush({ scheduleId: 'id', doctorId: 'doctor', timezone: input.timezone, slots: [] });
    api.update(session, 'id', input).subscribe();
    const update = http.expectOne('/api/v1/schedules/id');
    expect(update.request.method).toBe('PUT');
    expect(update.request.headers.get('Authorization')).toBe('Bearer synthetic');
    update.flush({ scheduleId: 'id', doctorId: 'doctor', timezone: input.timezone, slots: [] });
    api.delete(session, 'id').subscribe();
    const remove = http.expectOne('/api/v1/schedules/id');
    expect(remove.request.method).toBe('DELETE');
    remove.flush(null, { status: 204, statusText: 'No Content' });
    http.verify();
  });

  it('retains the uncertain-operation warning across service recreation in the same tab', () => {
    TestBed.configureTestingModule({ imports: [HttpClientTestingModule] });
    const api = TestBed.inject(DoctorScheduleService);
    api.markUncertain(session.userId);
    const recreated = new DoctorScheduleService(TestBed.inject(HttpClient));
    expect(recreated.isUncertain(session.userId)).toBeTrue();
    recreated.acknowledge(session.userId);
    expect(recreated.isUncertain(session.userId)).toBeFalse();
  });
});

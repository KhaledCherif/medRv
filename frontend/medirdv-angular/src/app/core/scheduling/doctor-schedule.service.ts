import { HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, of, throwError } from 'rxjs';
import { TokenResponse } from '../auth/auth-api.models';
import { Schedule, ScheduleInput } from './scheduling-api.models';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class DoctorScheduleService {
  private readonly useMockData = environment.useMockScheduling;
  private readonly schedules = new Map<string, Schedule[]>();
  private readonly uncertainUsers = new Set<string>();

  constructor(private readonly http: HttpClient) {}

  isUncertain(userId: string): boolean {
    try { return this.uncertainUsers.has(userId) || sessionStorage.getItem('medirdv-schedule-review') === '1'; }
    catch { return this.uncertainUsers.has(userId); }
  }
  markUncertain(userId: string): void {
    this.uncertainUsers.add(userId);
    try { sessionStorage.setItem('medirdv-schedule-review', '1'); } catch { /* Keep the in-memory marker. */ }
  }
  acknowledge(userId: string): void {
    this.uncertainUsers.delete(userId);
    try { sessionStorage.removeItem('medirdv-schedule-review'); } catch { /* Storage can be unavailable. */ }
  }

  list(session: Readonly<TokenResponse>): Observable<Schedule[]> {
    if (!this.useMockData) return this.http.get<Schedule[]>('/api/v1/schedules/me', this.options(session));
    return of(this.getMock(session.userId).map(schedule => ({ ...schedule, slots: schedule.slots.map(slot => ({ ...slot })) })));
  }

  create(session: Readonly<TokenResponse>, input: ScheduleInput): Observable<Schedule> {
    if (!this.useMockData) return this.http.post<Schedule>('/api/v1/schedules', input, this.options(session));
    return this.saveMock(session, input);
  }

  update(session: Readonly<TokenResponse>, scheduleId: string, input: ScheduleInput): Observable<Schedule> {
    if (!this.useMockData) return this.http.put<Schedule>(`/api/v1/schedules/${encodeURIComponent(scheduleId)}`, input, this.options(session));
    return this.saveMock(session, input, scheduleId);
  }

  delete(session: Readonly<TokenResponse>, scheduleId: string): Observable<void> {
    if (!this.useMockData) return this.http.delete<void>(`/api/v1/schedules/${encodeURIComponent(scheduleId)}`, this.options(session));
    const schedules = this.getMock(session.userId);
    const existing = schedules.find(item => item.scheduleId === scheduleId);
    if (!existing) return this.failure(404);
    if (existing.slots.some(slot => slot.status !== 'FREE')) return this.failure(409);
    this.schedules.set(session.userId, schedules.filter(item => item.scheduleId !== scheduleId));
    return of(undefined);
  }

  private getMock(userId: string): Schedule[] {
    if (!this.schedules.has(userId)) {
      const doctorId = '2fe49d6e-42bd-451b-aad0-4f9042e5c1f0';
      const start = new Date();
      start.setDate(start.getDate() + 2);
      start.setHours(9, 0, 0, 0);
      const slot = (offset: number, status: 'FREE' | 'PENDING' | 'BOOKED') => ({
        slotId: crypto.randomUUID(), doctorId,
        startAt: new Date(start.getTime() + offset * 3600000).toISOString(),
        endAt: new Date(start.getTime() + (offset * 60 + 30) * 60000).toISOString(), status
      });
      const timezone = Intl.DateTimeFormat().resolvedOptions().timeZone;
      this.schedules.set(userId, [
        { scheduleId: crypto.randomUUID(), doctorId, timezone, slots: [slot(0, 'FREE'), slot(1, 'FREE')] },
        { scheduleId: crypto.randomUUID(), doctorId, timezone, slots: [slot(2, 'PENDING'), slot(3, 'BOOKED')] }
      ]);
    }
    return this.schedules.get(userId)!;
  }

  private saveMock(session: Readonly<TokenResponse>, input: ScheduleInput, scheduleId?: string): Observable<Schedule> {
    const schedules = this.getMock(session.userId);
    const existing = scheduleId ? schedules.find(item => item.scheduleId === scheduleId) : undefined;
    if (scheduleId && !existing) return this.failure(404);
    if (existing?.slots.some(slot => slot.status !== 'FREE')) return this.failure(409);
    const overlaps = schedules.filter(item => item.scheduleId !== scheduleId).flatMap(item => item.slots)
      .some(slot => input.slots.some(next => Date.parse(next.startAt) < Date.parse(slot.endAt) && Date.parse(next.endAt) > Date.parse(slot.startAt)));
    if (overlaps) return this.failure(409);
    const doctorId = existing?.doctorId ?? '2fe49d6e-42bd-451b-aad0-4f9042e5c1f0';
    const result: Schedule = { scheduleId: scheduleId ?? crypto.randomUUID(), doctorId, timezone: input.timezone,
      slots: input.slots.map(slot => ({ ...slot, slotId: crypto.randomUUID(), doctorId, status: 'FREE' })) };
    this.schedules.set(session.userId, [...schedules.filter(item => item.scheduleId !== scheduleId), result]);
    return of(result);
  }

  private options(session: Readonly<TokenResponse>): { headers: HttpHeaders } {
    return { headers: new HttpHeaders({ Authorization: `Bearer ${session.accessToken}` }) };
  }

  private failure(status: number): Observable<never> {
    return throwError(() => new HttpErrorResponse({ status }));
  }
}

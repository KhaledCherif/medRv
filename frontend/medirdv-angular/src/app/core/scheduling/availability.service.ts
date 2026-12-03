import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, delay, of } from 'rxjs';
import { AvailableSlot } from './scheduling-api.models';
import { environment } from '../../../environments/environment';

@Injectable({ providedIn: 'root' })
export class AvailabilityService {
  private readonly useMockData = environment.useMockScheduling;

  constructor(private readonly http: HttpClient) {}

  listAvailableSlots(doctorId: string, from: Date, to: Date): Observable<AvailableSlot[]> {
    if (!this.useMockData) {
      const params = new HttpParams().set('from', from.toISOString()).set('to', to.toISOString());
      return this.http.get<AvailableSlot[]>(`/api/v1/doctors/${doctorId}/slots`, { params });
    }

    const slots: AvailableSlot[] = [];
    const firstDay = new Date(from);
    firstDay.setHours(0, 0, 0, 0);
    for (let dayOffset = 0; dayOffset < 7; dayOffset += 1) {
      const day = new Date(firstDay);
      day.setDate(firstDay.getDate() + dayOffset);
      if (day.getDay() === 0 || day.getDay() === 6) continue;
      [9, 10, 14].forEach(hour => {
        const start = new Date(day);
        start.setHours(hour, 0, 0, 0);
        const end = new Date(start);
        end.setMinutes(30);
        if (start >= from && start < to) slots.push({ slotId: `${doctorId}-${start.toISOString()}`, doctorId, startAt: start.toISOString(), endAt: end.toISOString(), status: 'FREE' });
      });
    }
    return of(slots).pipe(delay(450));
  }
}

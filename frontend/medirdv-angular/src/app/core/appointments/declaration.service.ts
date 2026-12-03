import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { environment } from '../../../environments/environment';
import { Observable, delay, of } from 'rxjs';

export type DeclarationStatus = 'PENDING' | 'SUBMITTED' | 'ACCEPTED' | 'REJECTED' | 'RETRYING' | 'FAILED';
export interface DeclarationStatusResult { appointmentId: string; status: DeclarationStatus; updatedAt?: string; }

@Injectable({ providedIn: 'root' })
export class DeclarationService {
  readonly useMockData = environment.useMockAppointment;
  constructor(private readonly http: HttpClient) {}

  getStatus(appointmentId: string, token: string): Observable<DeclarationStatusResult> {
    if (this.useMockData) return of<DeclarationStatusResult>({ appointmentId, status: 'PENDING' }).pipe(delay(400));
    return this.http.get<DeclarationStatusResult>(`/api/v1/appointments/${encodeURIComponent(appointmentId)}/declaration`, {
      headers: new HttpHeaders({ Authorization: `Bearer ${token}` })
    });
  }
}

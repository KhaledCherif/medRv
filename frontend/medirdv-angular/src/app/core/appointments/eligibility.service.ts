import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { environment } from '../../../environments/environment';
import { Observable, delay, of } from 'rxjs';
import { EligibilityCheckRequest, EligibilityCheckResult } from './eligibility-api.models';

@Injectable({ providedIn: 'root' })
export class EligibilityService {
  private readonly useMockData = environment.useMockAppointment;
  constructor(private readonly http: HttpClient) {}

  check(request: EligibilityCheckRequest, accessToken: string): Observable<EligibilityCheckResult> {
    if (!this.useMockData) return this.http.post<EligibilityCheckResult>('/api/v1/appointments/eligibility-checks', request, { headers: new HttpHeaders({ Authorization: `Bearer ${accessToken}` }) });
    return of<EligibilityCheckResult>({ eligibilityCheckId: 'e1000000-0000-4000-8000-000000000001', doctorId: request.doctorId, slotId: request.slotId, outcome: 'COVERED', checkedAt: new Date().toISOString(), decisionRequired: false }).pipe(delay(500));
  }
}

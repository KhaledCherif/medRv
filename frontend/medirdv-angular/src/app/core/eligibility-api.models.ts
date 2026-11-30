export type EligibilityOutcome = 'COVERED' | 'NOT_COVERED' | 'SERVICE_UNAVAILABLE';
export interface EligibilityCheckRequest {
  doctorId: string;
  slotId: string;
  member: { memberNumber: string; givenName: string; familyName: string; insurerCode?: string; dateOfBirth?: string };
  serviceCode: string;
  serviceDate: string;
}
export interface EligibilityCheckResult {
  eligibilityCheckId: string;
  doctorId: string;
  slotId: string;
  outcome: EligibilityOutcome;
  checkedAt: string;
  decisionRequired: boolean;
  decisionExpiresAt?: string;
  message?: string;
}

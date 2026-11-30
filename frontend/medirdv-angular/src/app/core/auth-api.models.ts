export type RegistrationRole = 'PATIENT' | 'DOCTOR';

export interface RegisterRequest {
  email: string;
  initialRole: RegistrationRole;
}

export interface AcceptedMessage {
  message: string;
}

export interface MagicLinkRequest {
  email: string;
}

export interface TokenResponse {
  accessToken: string;
  tokenType: 'Bearer';
  expiresIn: number;
  userId: string;
  roles: Array<'PATIENT' | 'DOCTOR' | 'ADMIN'>;
}

export interface MfaChallenge {
  mfaRequired: true;
  challengeToken: string;
  expiresIn: number;
}

export type MagicLinkConsumeResponse = TokenResponse | MfaChallenge;

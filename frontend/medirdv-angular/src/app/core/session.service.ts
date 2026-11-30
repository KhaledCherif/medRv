import { Injectable } from '@angular/core';
import { TokenResponse } from './auth-api.models';

@Injectable({ providedIn: 'root' })
export class SessionService {
  private session?: TokenResponse;

  start(response: TokenResponse): void {
    this.session = response;
  }

  get current(): Readonly<TokenResponse> | undefined {
    return this.session;
  }

  clear(): void {
    this.session = undefined;
  }
}

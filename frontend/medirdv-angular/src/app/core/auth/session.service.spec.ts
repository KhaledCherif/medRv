import { SessionService } from './session.service';

// Keep browser storage isolated between all specs, as a new browser tab would be.
beforeEach(() => sessionStorage.removeItem('medirdv-auth-session'));

describe('SessionService', () => {
  const token = { accessToken: 'test-token', tokenType: 'Bearer' as const, expiresIn: 900, userId: 'user', roles: ['PATIENT' as const] };

  it('restores a session after reloading and clears it on logout', () => {
    new SessionService().start(token);
    const restored = new SessionService();
    expect(restored.current?.userId).toBe('user');
    restored.clear();
    expect(new SessionService().current).toBeUndefined();
  });

  it('does not restore an expired or malformed session', () => {
    new SessionService().start({ ...token, expiresIn: -1 });
    expect(new SessionService().current).toBeUndefined();
    sessionStorage.setItem('medirdv-auth-session', '{broken');
    expect(new SessionService().current).toBeUndefined();
    expect(sessionStorage.getItem('medirdv-auth-session')).toBeNull();
  });
});

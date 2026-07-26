import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { userContextInterceptor } from './user-context.interceptor';
import { SessionService } from './session.service';

describe('userContextInterceptor', () => {
  let http: HttpClient;
  let controller: HttpTestingController;

  beforeEach(() => {
    localStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([userContextInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpClient);
    controller = TestBed.inject(HttpTestingController);
  });

  afterEach(() => controller.verify());

  it('adds the caller identity to API requests', () => {
    TestBed.inject(SessionService).signInAs('officer-dan', 'STAFF');

    http.get('/api/staff/claims/queue').subscribe();

    const call = controller.expectOne('/api/staff/claims/queue');
    expect(call.request.headers.get('X-User-Id')).toBe('officer-dan');
    expect(call.request.headers.get('X-User-Role')).toBe('STAFF');
    call.flush([]);
  });

  it('leaves non-API requests untouched', () => {
    http.get('/assets/config.json').subscribe();

    // No reason to leak the user's identity to static asset requests or third parties.
    const call = controller.expectOne('/assets/config.json');
    expect(call.request.headers.has('X-User-Id')).toBeFalse();
    call.flush({});
  });
});

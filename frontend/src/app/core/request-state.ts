import { signal } from '@angular/core';
import { Observable, finalize } from 'rxjs';
import { errorMessage } from './api.service';

export class RequestState {
  busy = signal(false);
  error = signal('');
  notice = signal('');

  run<T>(request: Observable<T>, onSuccess: (value: T) => void, message = '') {
    this.busy.set(true);
    this.error.set('');
    this.notice.set('');
    request.pipe(finalize(() => this.busy.set(false))).subscribe({
      next: value => {
        this.notice.set(message);
        onSuccess(value);
      },
      error: error => this.error.set(errorMessage(error))
    });
  }
}

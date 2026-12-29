import { Injectable } from '@angular/core';
import { environment } from '../../environments/environment';

declare const grecaptcha: {
  enterprise: {
    ready: (cb: () => void) => void;
    execute: (siteKey: string, options: { action: string }) => Promise<string>;
    reset: () => Promise<void>;
  };
};

@Injectable({ providedIn: 'root' })
export class RecaptchaService {
  private readonly siteKey = environment.recaptcha.siteKey;

  public token: string = 'init';


  getToken(action: string): Promise<string> {
    return new Promise((resolve, reject) => {
      let settled = false;
      let retryTimeout: ReturnType<typeof setTimeout>;
      const timeout = setTimeout(() => {
        finish(() => reject(new Error('reCAPTCHA token timed out')));
      }, 10000);
      const finish = (settle: () => void) => {
        if (settled) {
          return;
        }
        settled = true;
        clearTimeout(timeout);
        clearTimeout(retryTimeout);
        settle();
      };
      const checkReady = () => {
        if (typeof grecaptcha !== 'undefined' && grecaptcha.enterprise?.ready) {
          grecaptcha.enterprise.ready(() => {
            if (settled) {
              return;
            }
            grecaptcha.enterprise
              .execute(this.siteKey, { action })
              .then(token => finish(() => resolve(token)))
              .catch(error => finish(() => reject(error)));
          });
        } else {
          // Wait briefly if the async script in index.html is still loading
          retryTimeout = setTimeout(checkReady, 100);
        }
      };
      checkReady();
    });
  }

  reset() {
    this.token = '';
  }

  // reset(): Promise<void> {
  //   return new Promise((resolve, reject) => {
  //     const checkReady = () => {
  //       if (typeof grecaptcha !== 'undefined' && grecaptcha.enterprise?.ready) {
  //         grecaptcha.enterprise.ready(() => {
  //           grecaptcha.enterprise
  //             .reset()
  //             .then(resolve)
  //             .catch(reject);
  //         });
  //       } else {
  //         // Wait briefly if the async script in index.html is still loading
  //         setTimeout(checkReady, 100);
  //       }
  //     };
  //     checkReady();
  //   });
  // }
}

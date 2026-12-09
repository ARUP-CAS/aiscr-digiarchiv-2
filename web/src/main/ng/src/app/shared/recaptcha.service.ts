import { Injectable } from '@angular/core';
import { environment } from '../../environments/environment';

declare const grecaptcha: {
  ready: (cb: () => void) => void;
  execute: (siteKey: string, options: { action: string }) => Promise<string>;
};

@Injectable({ providedIn: 'root' })
export class RecaptchaService {
  private readonly siteKey = environment.recaptcha.siteKey;

  public token: string;

  getToken(action: string): Promise<string> {
    return new Promise((resolve, reject) => {
      const checkReady = () => {
        if (typeof grecaptcha !== 'undefined' && grecaptcha.ready) {
          grecaptcha.ready(() => {
            grecaptcha
              .execute(this.siteKey, { action })
              .then(resolve)
              .catch(reject);
          });
        } else {
          // Wait briefly if the async script in index.html is still loading
          setTimeout(checkReady, 100);
        }
      };
      checkReady();
    });
  }
}
import { Component, OnDestroy, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { Subscription, finalize } from 'rxjs';
import { IntegrationsApi, KeySummary, WebhookSummary } from './integrations-api';
import { SessionContext } from './session-context';
import { Icon } from './icon';
import { quotaMessage } from './quota-message';
import { retryMessage } from './retry-message';

const DATE = new Intl.DateTimeFormat('pt-BR', {dateStyle: 'short', timeStyle: 'short'});

@Component({selector: 'cp-integrations', imports: [FormsModule, Icon], templateUrl: './integrations-page.html',
  styleUrl: './integrations-page.css'})
export class IntegrationsPage implements OnDestroy {
  private readonly api = inject(IntegrationsApi);
  private readonly context = inject(SessionContext);
  private readonly account = this.context.session();
  private readonly revision = this.context.revision;
  readonly permitted = computed(() => this.context.required && this.context.matches(this.account)
    && this.context.revision === this.revision);

  readonly loading = signal(true);
  readonly loadError = signal('');
  readonly key = signal<KeySummary | null>(null);
  readonly webhook = signal<WebhookSummary | null>(null);

  readonly confirmingKey = signal(false);
  readonly generatingKey = signal(false);
  readonly keyError = signal('');
  readonly newKey = signal<string | null>(null);

  url = '';
  readonly savingWebhook = signal(false);
  readonly urlInvalid = signal(false);
  readonly webhookError = signal('');
  readonly newSecret = signal<string | null>(null);
  readonly copied = signal('');
  readonly copyFailed = signal('');
  readonly example = [
    `curl -X POST ${location.origin}/v1/pagamentos \\`,
    '  -H "Authorization: Bearer $CREDPAY_CHAVE" \\',
    '  -H "Idempotency-Key: pedido-1042" \\',
    '  -H "Content-Type: application/json" \\',
    `  -d '{"valor":5000,"referenciaExterna":"pedido-1042"}'`
  ].join('\n');

  private readonly requests: Subscription[] = [];

  constructor() {
    if (!this.permitted()) { this.loading.set(false); return; }
    let pending = 2;
    const done = () => { if (--pending === 0) this.loading.set(false); };
    const fail = (error: unknown) => this.loadError.set(retryMessage(error, 'atualizar a página')
      ?? 'Não foi possível carregar as integrações. Atualize a página para tentar novamente.');
    this.requests.push(
      this.api.key(this.account).pipe(finalize(done)).subscribe({next: value => this.key.set(value), error: fail}),
      this.api.webhook(this.account).pipe(finalize(done)).subscribe({next: value => this.webhook.set(value), error: fail}));
  }

  date(instant: string): string { return DATE.format(new Date(instant)); }

  generateKey(): void {
    if (!this.permitted() || this.generatingKey()) return;
    if (this.key() && !this.confirmingKey()) { this.confirmingKey.set(true); return; }
    this.confirmingKey.set(false);
    this.keyError.set('');
    this.generatingKey.set(true);
    this.requests.push(this.api.generateKey(this.account).pipe(finalize(() => this.generatingKey.set(false))).subscribe({
      next: gerada => {
        this.newKey.set(gerada.chave);
        this.key.set({prefixo: gerada.prefixo, criadaEm: new Date().toISOString()});
      },
      error: error => this.keyError.set(quotaMessage(error) ?? retryMessage(error, 'gerar outra chave')
        ?? 'Não foi possível confirmar a nova chave. Atualize a página antes de tentar de novo.')
    }));
  }

  cancelKey(): void { this.confirmingKey.set(false); }

  saveWebhook(): void {
    if (!this.permitted() || this.savingWebhook()) return;
    const url = this.url.trim();
    this.webhookError.set('');
    this.urlInvalid.set(false);
    if (!/^https:\/\/[^\s/?#]+/i.test(url) || url.length > 2048) {
      this.urlInvalid.set(true);
      this.webhookError.set('Use um endereço https público, como https://seu-sistema.com/webhooks/credpay.');
      return;
    }
    this.savingWebhook.set(true);
    this.requests.push(this.api.configureWebhook(url, this.account).pipe(finalize(() => this.savingWebhook.set(false)))
      .subscribe({
        next: configurado => {
          this.newSecret.set(configurado.segredo);
          this.webhook.set({url: configurado.url, atualizadoEm: configurado.atualizadoEm});
          this.url = '';
        },
        error: error => {
          const detail = error instanceof HttpErrorResponse && error.status === 422
            && typeof error.error?.detail === 'string' ? error.error.detail as string : null;
          if (detail) this.urlInvalid.set(true);
          this.webhookError.set(detail ? 'O endereço não foi aceito: ' + detail + '.'
            : quotaMessage(error) ?? retryMessage(error, 'salvar de novo')
              ?? 'Não foi possível confirmar o webhook. Atualize a página antes de tentar de novo.');
        }
      }));
  }

  /**
   * Tenta a API de área de transferência; se o navegador negar a permissão, seleciona o campo e usa o comando
   * de cópia do próprio navegador. Sem nenhum dos dois, o texto fica selecionado e a tela orienta usar Ctrl+C.
   */
  async copy(value: string, what: string, field: HTMLInputElement): Promise<void> {
    this.copied.set('');
    this.copyFailed.set('');
    try {
      await navigator.clipboard.writeText(value);
      this.copied.set(what);
      return;
    } catch {
      // Permissão negada ou API ausente: segue para a seleção do campo.
    }
    field.focus();
    field.select();
    if (document.execCommand('copy')) this.copied.set(what);
    else this.copyFailed.set(what);
  }

  dismissKey(): void { this.newKey.set(null); this.copied.set(''); this.copyFailed.set(''); }
  dismissSecret(): void { this.newSecret.set(null); this.copied.set(''); this.copyFailed.set(''); }

  ngOnDestroy(): void { this.requests.forEach(request => request.unsubscribe()); }
}

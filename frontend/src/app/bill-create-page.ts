import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { Bill, BillIntent, billAmount, billDraft } from './bill';
import { BillJournal } from './bill-journal';
import { BillsApi } from './bills-api';
import { Client } from './client';
import { ClientsApi } from './clients-api';
import { SessionContext } from './session-context';
import { quotaMessage } from './quota-message';
import { retryMessage } from './retry-message';
import { displayAmount } from './transaction';

@Component({selector:'cp-bill-create',imports:[FormsModule,RouterLink],
  templateUrl:'./bill-create-page.html',styleUrl:'./bill-create-page.css'})
export class BillCreatePage {
  private readonly api=inject(BillsApi);
  private readonly clients=inject(ClientsApi);
  private readonly journal=inject(BillJournal);
  private readonly context=inject(SessionContext);
  private readonly account=this.context.session();
  private readonly revision=this.context.revision;
  private readonly destroy=inject(DestroyRef);
  readonly permitted=computed(()=>this.context.required && this.account !== null
    && this.context.matches(this.account) && this.context.revision === this.revision);
  clienteId='';
  descricao='';
  valor='';
  vencimento='';
  readonly items=signal<Client[]>([]);
  readonly next=signal<string|null>(null);
  readonly cursor=signal<string|null>(null);
  readonly loading=signal(false);
  readonly busy=signal(false);
  readonly blocked=signal(false);
  readonly error=signal('');
  readonly listError=signal('');
  readonly intent=signal<BillIntent|null>(null);
  readonly result=signal<Bill|null>(null);
  readonly selectedName=signal('');
  readonly restored=signal(false);
  readonly displayAmount=displayAmount;

  constructor() {
    if (!this.permitted() || !this.account) return;
    try {
      const saved=this.journal.load(this.account.id);
      if (saved) {
        this.intent.set(saved.intent); this.result.set(saved.receipt); this.restored.set(true);
        this.clienteId=saved.intent.pedido.clienteId;
        this.descricao=saved.intent.pedido.descricao;
        this.valor=saved.intent.pedido.valor;
        this.vencimento=saved.intent.pedido.vencimento;
      }
      // Sair da tela por um link do app encerra a confirmação; recarregar não passa por aqui.
      // Pedido ainda sem resposta fica guardado para repetir com a mesma chave.
      this.destroy.onDestroy(()=>{
        if (this.result() && this.account) this.journal.clear(this.account.id);
      });
    } catch {
      this.blocked.set(true);
      this.error.set('Não conseguimos recuperar o pedido salvo nesta aba. Nenhuma cobrança foi enviada. Verifique o armazenamento e recarregue a página antes de continuar.');
    }
    this.load();
  }

  load(apos: string|null=null): void {
    if (!this.permitted() || this.loading() || this.busy()) return;
    this.loading.set(true); this.listError.set('');
    this.clients.list(this.account,apos).pipe(takeUntilDestroyed(this.destroy),finalize(()=>this.loading.set(false))).subscribe({
      next:page=>{
        this.items.set(page.itens); this.cursor.set(apos); this.next.set(page.proximo);
        if (this.intent()) {
          const selected=page.itens.find(client=>client.id===this.clienteId);
          if (selected) this.selectedName.set(selected.nome);
          else this.loadSelectedName();
        } else this.clienteId='';
      },
      error:error=>this.listError.set(retryMessage(error,'carregar os clientes')
        ?? 'Não foi possível carregar os clientes. Tente novamente.')
    });
  }

  private loadSelectedName(): void {
    this.clients.get(this.clienteId,this.account).pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next:client=>{ this.selectedName.set(client.nome); this.items.update(items=>[client,...items]); },
      error:()=>this.selectedName.set('Cliente selecionado')
    });
  }

  previewAmount(): string {
    try { return 'R$ '+displayAmount(billAmount(this.valor)); } catch { return '—'; }
  }

  submit(): void {
    if (!this.permitted() || !this.account || this.busy() || this.result() || this.blocked()) return;
    let intent=this.intent();
    if (!intent) {
      if (!this.clienteId) { this.error.set('Selecione o cliente da cobrança.'); return; }
      try {
        intent={key:crypto.randomUUID(),pedido:billDraft({clienteId:this.clienteId,descricao:this.descricao,
          valor:this.valor,moeda:'BRL',vencimento:this.vencimento})};
      } catch (error) {
        this.error.set(error instanceof Error ? error.message : 'Confira os dados da cobrança.');
        return;
      }
    }
    try { this.journal.save(this.account.id,intent,null); }
    catch {
      this.blocked.set(true);
      this.error.set('Não foi possível guardar o pedido nesta aba. Nenhuma cobrança foi enviada nesta tentativa. Verifique o armazenamento e recarregue a página.');
      return;
    }
    this.intent.set(intent);
    this.selectedName.set(this.items().find(client=>client.id===intent.pedido.clienteId)?.nome || this.selectedName());
    this.busy.set(true); this.error.set('');
    this.api.create(intent,this.account).pipe(takeUntilDestroyed(this.destroy),finalize(()=>this.busy.set(false))).subscribe({
      next:bill=>{
        this.result.set(bill);
        try { this.journal.save(this.account!.id,intent,bill); }
        catch { this.error.set('Cobrança confirmada. Não foi possível guardar a confirmação nesta aba; o pedido original foi preservado para um reenvio seguro.'); }
      },
      error:error=>this.error.set(quotaMessage(error) ?? retryMessage(error,'tentar confirmar novamente') ?? (error.status===409
        ? 'Este pedido está em conflito. Os dados foram preservados; não criamos outra cobrança automaticamente.'
        : error.status===404 ? 'Cliente não encontrado na sua conta. O pedido foi preservado.'
          : 'Não foi possível confirmar a cobrança. Tente novamente: o mesmo pedido será enviado, sem criar uma duplicata.'))
    });
  }

  another(): void {
    if (!this.permitted() || !this.account || !this.result() || this.busy()) return;
    try { this.journal.clear(this.account.id); }
    catch { this.error.set('Não foi possível preparar outra cobrança. A confirmação anterior foi preservada. Tente novamente.'); return; }
    this.intent.set(null); this.result.set(null); this.error.set(''); this.restored.set(false);
    this.clienteId=''; this.descricao=''; this.valor=''; this.vencimento=''; this.selectedName.set('');
  }
}

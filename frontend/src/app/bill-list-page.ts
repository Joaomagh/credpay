import { Component, OnDestroy, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Icon } from './icon';
import { Subscription, finalize } from 'rxjs';
import { BillDetail, BillStatus, BillSummary, BillTotal } from './bill-query';
import { BillQueriesApi } from './bill-queries-api';
import { SessionContext } from './session-context';
import { displayAmount } from './transaction';
import { retryMessage } from './retry-message';
import { dueLabel, saoPauloToday } from './bill-due';

@Component({selector:'cp-bill-list',imports:[RouterLink,Icon],templateUrl:'./bill-list-page.html',styleUrl:'./bill-list-page.css'})
export class BillListPage implements OnDestroy {
  private readonly api=inject(BillQueriesApi);
  private readonly context=inject(SessionContext);
  private readonly account=this.context.session();
  private readonly revision=this.context.revision;
  private request?: Subscription;
  private summaryRequest?: Subscription;
  readonly permitted=computed(()=>this.context.required && this.account !== null
    && this.context.matches(this.account) && this.context.revision===this.revision);
  readonly items=signal<BillDetail[]>([]);
  readonly status=signal<BillStatus>('ABERTA');
  readonly loading=signal(false);
  readonly error=signal('');
  readonly cursor=signal<string|null>(null);
  readonly next=signal<string|null>(null);
  readonly labels: Record<BillStatus,string>={ABERTA:'Em aberto',VENCIDA:'Vencida',PAGA:'Paga',CANCELADA:'Cancelada'};
  readonly filters: {value:BillStatus;label:string}[]=[
    {value:'ABERTA',label:'Em aberto'},{value:'VENCIDA',label:'Vencidas'},{value:'PAGA',label:'Pagas'},
    {value:'CANCELADA',label:'Canceladas'}
  ];
  readonly displayAmount=displayAmount;
  /** Dia de São Paulo da última consulta: o prazo em palavras é contado a partir dele. */
  readonly today=signal(saoPauloToday());
  due(bill: BillDetail): string { return dueLabel(bill,this.today()); }
  readonly summary=signal<BillSummary|null>(null);
  readonly summaryError=signal('');
  readonly emptyTitle=computed(()=>({ABERTA:'Nenhuma cobrança em aberto',VENCIDA:'Nenhuma cobrança vencida',
    PAGA:'Nenhum recebimento registrado',CANCELADA:'Nenhuma cobrança cancelada'})[this.status()]);

  constructor() { this.load(); this.loadSummary(); }

  refresh(): void {
    if (this.loading()) return;
    this.load();
    this.loadSummary();
  }

  count(total: BillTotal, empty: string): string {
    return total.quantidade===0 ? empty : total.quantidade + (total.quantidade===1 ? ' cobrança' : ' cobranças');
  }

  private loadSummary(): void {
    if (!this.permitted()) return;
    this.summaryRequest?.unsubscribe();
    this.summary.set(null);
    this.summaryError.set('');
    this.summaryRequest=this.api.summary(this.account).subscribe({
      next:summary=>this.summary.set(summary),
      error:()=>this.summaryError.set('Não foi possível carregar os totais.')
    });
  }

  choose(status: BillStatus): void {
    if (this.loading() || status===this.status()) return;
    this.status.set(status);
    this.cursor.set(null);
    this.next.set(null);
    this.load();
  }

  load(after: string|null=null): void {
    if (!this.permitted() || this.loading()) return;
    this.items.set([]);
    this.error.set('');
    this.next.set(null);
    this.loading.set(true);
    this.today.set(saoPauloToday());
    this.request=this.api.list(this.account,this.status(),after).pipe(finalize(()=>this.loading.set(false))).subscribe({
      next:page=>{this.items.set(page.itens);this.cursor.set(after);this.next.set(page.proximo);},
      error:error=>this.error.set(retryMessage(error,'consultar as cobranças')
        ?? 'Não foi possível carregar as cobranças. Tente atualizar a lista.')
    });
  }

  ngOnDestroy(): void { this.request?.unsubscribe(); this.summaryRequest?.unsubscribe(); }
}

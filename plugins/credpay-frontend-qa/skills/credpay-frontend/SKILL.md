---
name: credpay-frontend
description: Desenvolver e revisar a experiência Angular do CredPay como produto de gestão de cobranças, com autenticação Google, clientes, acessibilidade, temas e revisão responsiva; preservar regressões do simulador legado quando afetadas.
---

# Frontend do CredPay

Leia `AGENTS.md`, `task.md` e o [guia do frontend](../../../../frontend/README.md) no checkout ativo. Consulte o [contrato de cobranças](../../../../docs/BILLING_CONTRACT.md) antes de alterar essa jornada. Se instalada fora do repositório, resolva os documentos pela raiz do checkout.

## Direção do produto

CredPay organiza clientes, cobranças e recebimentos de profissionais e pequenos negócios. Priorize a tarefa do usuário. Use o backlog para distinguir o que funciona do que ainda será entregue; não invente saldo, métricas, cobrança paga, confirmação bancária ou ações sem API real.

- O perfil padrão exige sessão. `/entrar` cadastra ou autentica via Google; o primeiro acesso cria conta vazia, sem popular exemplos. Google é a ação principal, com imagem oficial local e explicação clara do cadastro. A alternativa /criar-conta cadastra com e-mail/senha/confirmação, mínimo8 escolhido por João; entrada existente por e-mail ou usuário permanece secundária. Resposta202 genérica orienta entrar; não autenticar automaticamente, não prometer verificação de e-mail ou recuperação ainda ausentes. Consulte docs/EMAIL_REGISTRATION.md.
- Após autenticar, encaminhe à área útil já disponível, atualmente Clientes. Não interrompa a jornada com tela de sessão, botão Abrir console ou identificador `google-...`. Não exiba UUIDs de conta/cliente por conveniência técnica; IDs seguem nos contratos internos.
- O simulador permanece compatível em rotas anteriores e configuração `legado`; ele não é a navegação principal do produto. Preserve seus avisos e semântica nos fluxos próprios. Não rebatize aprovação fictícia como recebimento.
- A interface principal usa linguagem de negócio, sem badges Demo, detalhes da stack ou avisos repetidos de dados fictícios. Documentação mantém os limites reais de publicação, uso e pagamentos. Remover copy antiga não autoriza dados reais nem equivale a implantar produção.
- C02 usa /financeiro/cobrancas/nova para a tela e POST/cobrancas na API. Cliente da própria conta por nome, descrição, valor BRL exato e vencimento civil; não usar Number para dinheiro. Preservar chave/pedido antes do envio na aba segregada por conta. Falha ambígua/reload repetem o mesmo pedido, nunca criam nova chave automaticamente. Comparar recibo com pedido e descartar respostas de sessão anterior. Não apresentar criação como pagamento recebido; consulte o estado dos aceites C03/C04.
- C03 usa /financeiro/cobrancas para lista e /financeiro/cobrancas/{id} para detalhe, com GETs próprios. Menu Cobranças reúne acompanhamento e ação Nova cobrança. Em aberto inclui vencidas; atraso vem do servidor/relógio de São Paulo. Troca de filtro reinicia cursor e retira a lista anterior; troca de rota cancela o detalhe anterior. Valores continuam exatos, sem métricas inventadas ou UUIDs no conteúdo. Recibo de criação preservado e consulta atual têm finalidades distintas. Recebimento lido exige origem MANUAL/data informada/instante separados; escrita manual segue os critérios C04 abaixo.

### Para quem e por quê (decidido com João em 17/12/2026)

Toda tela parte destas decisões, não da média de outros painéis:

- **Painel:** dono de negócio pequeno de serviço com clientes recorrentes (escola, clínica, academia, fornecedor que fatura no fim do mês). Hoje cobra por planilha e WhatsApp, abre o sistema no celular entre um atendimento e outro e tem pouco tempo. A primeira pergunta dele é "quem me deve e o que vence agora?"; o total vem depois. Não é produto para empresa grande: sem multiusuário, conciliação ou boleto real.
- **Gateway `/v1`:** desenvolvedor de um sistema pequeno (como o de ingressos) que integra pela API. Quer exemplo que funcione na primeira tentativa e erro que diga o que fazer. A área Desenvolvedores fica em Avançado; o dono do negócio não precisa vê-la.
- **Quem avalia a demo:** recrutador técnico em 1–3 minutos, quase sempre pelo README e pelo GIF. Frase-alvo: "Construiu e publicou um sistema de cobranças em Java/Spring que outro sistema já usa para receber pagamentos." O painel vende, a API convence.
- **Referências de João:** Nubank e Mercado Pago, pela simplicidade; o Inter é a anti-referência ("tem muita coisa"). Copiar princípios, nunca o visual: um número principal por tela, poucas ações com verbo, listas organizadas pelo tempo ("atrasada há 5 dias", "vence amanhã"), e resistir a acrescentar funções que disputem atenção.

## Critérios visuais

C04 acrescenta recebimento integral no detalhe. Exija data civil e confirmação explícita do valor já combinado; autor e valor são do backend. Não invente pagamento ou confirmação bancária. POST usa a cobrança como chave natural, sem nova chave idempotente. Falha ambígua conserva a data para retry explícito ou consulta;409 exige conferir o registro,400/422 liberam correção e nova confirmação,429 orienta aguardar. Sucesso exibe data informada/instante separados e situação Paga. Reload lê o banco; não prometa persistência do formulário pendente sem implementá-la. Teste resposta perdida após commit, replay com instante original, filtros após pagamento e outra conta404. Isole contas de fixtures financeiras quando o orçamento de escrita exigir, sem reduzir limites ou remover cenários.

- Preserve identidade verde e use os tokens compartilhados de `src/styles.css`: o design system (13/12/2026, estilo de painel shadcn/ui, sem framework) define cores, tipografia Inter, espaços e cantos uma única vez; não redefina a mesma classe em camadas. Claro é o padrão; controle claro/escuro usa somente sol/lua com nome acessível e escolha persistida localmente. A interface continua utilizável se armazenamento estiver bloqueado.
- Dê hierarquia à ação principal; revise alinhamento, largura de leitura, margens e espaços entre formulário, ajuda e botões. Prefira estados vazios úteis a conteúdo de exemplo automático.
- Confira contraste nos dois temas, foco de teclado, rótulos de campos, mensagens associadas e alvos de pelo menos44px em telas de toque (`pointer:coarse`); com mouse, controles compactos de32–40px, acima do mínimo de24px do WCAG2.2. No celular, navegação não pode cobrir campos, conteúdo ou ações. Restaure overrides de viewport ao concluir.
- Use ícones existentes/SVG local e assets oficiais para marcas de terceiros. Consulte as [diretrizes Google](https://developers.google.com/identity/branding-guidelines) se alterar o botão; preserve cores/proporções do G. A fonte Inter vem de `@fontsource-variable/inter`, servida pelo próprio site (aprovada por João em13/12/2026). Não introduza CDN, SDK de login paralelo, outra fonte ou framework visual sem necessidade aprovada.

## Verificação da jornada

Comportamento novo começa por teste red conforme AGENTS. Reutilize testes/componentes e rode `npm.cmd run check`, `npm.cmd test`, `npm.cmd run build`; se afetar navegação, rode tipos/listagem E2E e preserve cenários de isolamento, CSRF, saída e recuperação.

1. Abra uma aba própria em `/entrar` no servidor local existente. Inicie `npm.cmd start` somente se necessário e com dependências presentes. Mudança de assets/configuração pode exigir reiniciar o dev server. Não interrompa processos do usuário sem coordenar.
2. Confira login Google disponível, cadastro explicado, e-mail/senha secundários, link de cadastro e erro acionável. Teste senha mínima8, confirmação divergente, limite429 e limpeza das senhas após envio. Não capture segredo, cookie, código OAuth ou URL de retorno. Credenciais/aceites pessoais permanecem com João; siga GOOGLE_SETUP.md.
3. Com sessão válida, confira encaminhamento direto, cadastro/listagem/consulta de cliente e saída. Mesmo Google deve recuperar os dados; segunda identidade não acessa os da primeira. Separe testes de fronteira HTTP de evidência com backend real.
4. Revise entrada e área autenticada em tela estreita e larga, claro/escuro, teclado e após reload. Não use execução Docker local pelo agente: respeite AGENTS e os guards dos E2E de CI.
5. Relate o que passou, falhou e ficou pendente. Não transforme inspeção visual em prova de persistência ou testes fictícios em aceite do Google real. Atualize task/spec/backlog conforme o incremento.

Na jornada de cobranças, confira conta sem clientes, seleção paginada, precisão/duas casas, data inválida, envio duplo, armazenamento indisponível, resposta perdida após commit, reenvio/reload sem duplicar, confirmação e outra cobrança explícita. Teste isolamento da recuperação ao trocar de conta. Fixtures visuais isoladas não comprovam backend real; E2E de CI deve preservar o repórter sem dados sensíveis e a quantidade esperada de cenários.

Na consulta, confira lista vazia por filtro, vencida incluída em abertas, pagas fora de abertas/vencidas, cursor/ordem, filtro reiniciado, reload do detalhe,404 uniforme e429 acionável. Revise o maior valor aceito e nomes/descrições longos nos dois temas sem rolagem horizontal. O Worker limita a lista financeira a64KiB e mantém32KiB no detalhe/outras respostas; testes precisam contar bytes UTF-8 com todos os campos do contrato. Limite ampliado não autoriza query em POST ou escrita sem sessão/CSRF.

Em E2E que compara corpo de resposta durante navegação, não substitua falha de leitura por uma consulta de fallback. Se o protocolo do navegador não disponibilizar o corpo, uma instrumentação explícita pode observar a própria chamada interceptada com route.fetch, uma vez/sem retry, e repassar os bytes reais com route.fulfill, sem fabricar ou modificar dados. Preserve HTTP/conteúdo, contagem de chamadas e tela; registre essa fronteira de teste. Diagnóstico público usa somente rótulos estáticos, sem mensagem bruta, dados ou cookies. Um verde isolado após instrumentação não prova correção de intermitência.

## Regressões do legado quando afetadas

Preserve relação POST/GET: criação retorna recibo original PENDENTE, consulta mostra estado atual. Dinheiro usa representação decimal exata, sem Number. Falha ambígua e reload preservam chave/payload; retry não cria intenção nova automaticamente. Revalide a sessão e descarte respostas de outra conta. Use `frontend/e2e/console.spec.ts` e `contas.spec.ts`; não reduza assertions, retries ou deadlines para passar. Os cenários antigos continuam importantes mesmo fora da navegação principal.

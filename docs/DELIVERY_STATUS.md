# Estado da entrega — 04/12/2026

Este quadro é um checkpoint, não um aceite de publicação. Evidências recentes em spec§9.189–9.195 e prioridades em BACKLOG.md.

| Item | Estado comprovado | Próximo passo | Depende de João |
| --- | --- | --- | --- |
| Clientes C01 | Integrado na main, API e Angular, isolamento e persistência testados | Manter os testes de regressão | Não |
| Google C07 — backend | Maven integrado699/0 falhas/erros/skips no f59b75f; inclui SQL/HTTP e contas isoladas | Integrado na PR250/main df45ca5 após todos os gates; primeiro acesso Google real local passou | Não para os testes fictícios |
| Google C07 — interface e proxy | Tela83 testes Angular+2 Node/build; Worker96 contratos+4 runtime locais | Integrado na PR250; completar segunda identidade, reinício e destino público | Não |
| Google real | Cliente local configurado; sessão ativa após login real observada por João | Cliente preservado após reentrada confirmado; provar segunda identidade/reinício e configurar destino público | Sim, etapas pessoais no Google e ensaio |
| Experiência de produto C08 | Integrado na PR251/main66256ac: entrada direta, temas e sem IDs técnicos | Manter os testes de regressão e validar nova imagem local | Ensaio local após reinício do frontend |
| Cadastro e-mail/senha C09 | Integrado na PR251/main66256ac;114 Angular+2 Node,98 contratos Worker+4 runtime e6 E2E de contas verdes; mínimo8 e limites5/IP/min,10 globais/min por instância | Atualizar imagem local; publicação e confirmação de e-mail continuam pendentes | Atualização do container local pelo operador após gates |
| Cobranças C02 | Integrado na PR252/main45abfb5;816 Java,166 Angular+2 Node,100 contratos Worker+4 runtime e8 jornadas de contas+6 legadas verdes; reinício comprovado | Atualizar imagem local e preservar regressões | Sim para atualização local pelo operador |
| Consultas C03 | Integrado na PR253/main39f2916;860 Java/0 e8 jornadas de contas+6 legadas, todos os gates; Sonar97%/0 apontamentos/0% duplicação | Manter os testes de regressão e atualizar imagem local pelo operador | Sim para atualizar o container local |
| Recebimento manual C04 | Integrado na PR254/main155ae3f; head ec0a334 com todos os gates verdes, Angular240+2 Node, Worker134+10. Duas execuções Compose:8 contas+6 legadas cada, sem retries. Sonar97,4%/0 apontamentos novos/0% duplicação | Atualizar imagem local e percorrer o produto; preservar testes de concorrência/reinício | Sim para atualização/ensaio pessoal |
| Publicação gratuita | M0 aprovado em04/12: cobranças em Cloudflare Workers + Render Free + Neon Free. Perfil public-platform, imagem Render, Worker billing, tela de espera e workflows preparados na feat/public-billing-profile | CI da PR mede início/memória com limites do Free; João cria contas/segredos (DEPLOY.md); primeiro deploy, aceite externo e quotas/expurgo | Sim, contas, segredos e aceite da URL |
| Banco e segurança da base | PR256 integrada em main c27d9e3 após11checks/gate Sonar verdes no f335851; candidata AMD64/ARM64 sem achados e ws8.23.0 com audit0. Banco ativo e broker conservam bloqueios de publicação | Restauração PR247 pausada durante replanejamento. Decidir o recorte público; validar banco e componentes efetivamente publicados | João decide arquitetura/destino; engenharia prepara prova e revisão |
| Credencial de pull do CI | Token Docker Hub expirado; fallback anônimo previsto passou com as imagens públicas | Renovar a credencial antes de depender de pull autenticado | Sim, configuração pessoal sem segredo no chat |
| Demonstração C05 | Roteiro COBRANCAS_DEMO.md preparado e analisado sem executar Docker | C04 integrado; atualizar a imagem local e percorrer o produto; obter feedback real | Sim para ensaio pessoal e feedback |
| Provedor C06 | Posterior ao primeiro recorte | Retomar com baseline e necessidade concreta | Sim para ampliar escopo externo |

Proposta de fechamento em CREDPAY_PLAN§1.1; recorte público de cobranças aprovado por João em04/12. Nenhuma URL foi publicada até o primeiro deploy com as contas dele.

Publicar o código na PR não publica a aplicação. Testes do emissor fictício não comprovam login no Google real. Não há movimentação financeira, piloto ou adoção real comprovados.

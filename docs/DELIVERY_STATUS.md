# Estado da entrega — 30/11/2026

Este quadro é um checkpoint, não um aceite de publicação. Evidências detalhadas em spec§9.176–9.177 e prioridades em BACKLOG.md.

| Item | Estado comprovado | Próximo passo | Depende de João |
| --- | --- | --- | --- |
| Clientes C01 | Integrado na main, API e Angular, isolamento e persistência testados | Preservar regressões | Não |
| Google C07 — backend | Maven integrado699/0 falhas/erros/skips no f59b75f; inclui SQL/HTTP e contas isoladas | Integrado na PR250/main df45ca5 após todos os gates; primeiro acesso Google real local passou | Não para os testes fictícios |
| Google C07 — interface e proxy | Tela83 testes Angular+2 Node/build; Worker96 contratos+4 runtime locais | Integrado na PR250; completar segunda identidade, reinício e destino público | Não |
| Google real | Cliente local configurado; sessão ativa após login real observada por João | Cliente preservado após reentrada confirmado; provar segunda identidade/reinício e configurar destino público | Sim, etapas pessoais no Google e ensaio |
| Experiência de produto C08 | Integrado na PR251/main66256ac: entrada direta, temas e sem IDs técnicos | Preservar regressões e validar nova imagem local | Ensaio local após reinício do frontend |
| Cadastro e-mail/senha C09 | Integrado na PR251/main66256ac;114 Angular+2 Node,98 contratos Worker+4 runtime e6 E2E de contas verdes; mínimo8 e limites5/IP/min,10 globais/min por instância | Atualizar imagem local; publicação e confirmação de e-mail continuam pendentes | Atualização do container local pelo operador após gates |
| Cobranças C02 | Integrado na PR252/main45abfb5;816 Java,166 Angular+2 Node,100 contratos Worker+4 runtime e8 jornadas de contas+6 legadas verdes; reinício comprovado | Atualizar imagem local e preservar regressões | Sim para atualização local pelo operador |
| Consultas C03 | V17/adapter: ensaio SQL green46179940718/head61c3e62; HTTP real green46553822345:2/0 após red; verify local106/0. Angular213+2 Node, Worker124+8 runtime, build436,21kB e QA isolada | Jornada real, gates e integração da PR | Não |
| Recebimento manual C04 | Planejado | Registro integral único, repetição/conflito e histórico | Não |
| Publicação gratuita | Compose aprovado; sem hospedagem ou domínio próprio; teto zero | Endereços gratuitos, HTTPS, retenção, recuperação e ensaio no destino | Sim, contas/destino e etapas pessoais de configuração |
| Banco e segurança da base | Candidata não promovida; pendências históricas preservadas | Restore em volume novo, inventários e triagem conforme MVP_CLOSURE_RUNBOOK.md | Eventuais acessos aos serviços |
| Credencial de pull do CI | Token Docker Hub expirado; fallback anônimo previsto passou com as imagens públicas | Renovar a credencial antes de depender de pull autenticado | Sim, configuração pessoal sem segredo no chat |
| Demonstração C05 | Ainda sem jornada completa de cobranças | Percorrer Angular/API/banco; depois obter feedback real | Sim para feedback e aceite pessoal |
| Provedor C06 | Posterior ao primeiro recorte | Retomar com baseline e necessidade concreta | Sim para ampliar escopo externo |

Publicar o código na PR não publica a aplicação. Testes do emissor fictício não comprovam login no Google real. Não há movimentação financeira, piloto ou adoção real comprovados.

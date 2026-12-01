# Demonstração pública do CredPay — opções e recorte

## Custo zero reafirmado — 01/12/2026

João perguntou se há alternativa equivalente à Oracle sem cartão e reafirmou que não pode pagar. Não há autorização para contratar plano, cadastrar pagamento, ativar upgrade ou criar recursos. A recomendação anterior de Oracle não é uma escolha de destino comprovada.

| Caminho | Condição financeira conferida | Adequação ainda não comprovada |
| --- | --- | --- |
| Oracle Always Free + Compose | Exige cartão e pode reservar limite temporariamente na validação. A FAQ informa que não há upgrade automático para pago sem aprovação | Capacidade regional, conta pessoal, HTTPS, operação e segurança. Favorece a pilha completa, mas não atende a uma exigência de dispensar cartão |
| Render Free + Neon Free | Render documenta suspensão dos serviços/builds ao exceder franquias sem forma de pagamento. Neon declara Free sem cartão e sem prazo de expiração | Hipótese para a API de cobranças, não substituto equivalente do Compose completo. Medir memória, SSL/JDBC, conexões e consumo; definir broker/segundo serviço sem remover silenciosamente o legado |

Fontes oficiais consultadas em01/12: [Oracle FAQ](https://www.oracle.com/cloud/free/faq/), [Render Free](https://render.com/docs/free), [Neon Free](https://neon.com/pricing). O serviço Render dorme após15min e a retomada pode levar cerca de1min; excede o timeout atual de8s e exige comportamento de entrada testado. O PostgreSQL Free do Render expira em30dias e não serve como persistência duradoura desta proposta. Polling de outbox pode consumir a franquia Neon mesmo sem visitantes. Não gerar tráfego artificial para evitar suspensão.

Próximo experimento: analisar configuração/recursos e preparar proposta revisável, sem conta externa, pagamento ou deploy. Uma publicação reduzida à API de cobranças exige decisão explícita de João sobre separar o legado, provas de inicialização sem broker no perfil próprio e testes de sessão/CSRF/HTTPS. Nada disso é presumido concluído. O perfil público atual exige TLS direto na origem; TLS terminado pela plataforma não autoriza desligar essa proteção sem contrato e revisão próprios. Os bloqueios de segurança e retenção continuam aplicáveis.

Koyeb não é alternativa sem cartão: sua FAQ exige cartão, descreve reserva deUS$29 e cobrança proporcional do plano selecionado no cadastro. Não iniciar cadastro para depois cancelar como estratégia de custo zero. [Koyeb Pricing FAQ](https://www.koyeb.com/docs/faqs/pricing).

O restante conserva o histórico das alternativas. Limites e elegibilidade devem ser conferidos novamente antes de publicar; nenhuma combinação foi testada no destino.

## Revisão com João — 27/11/2026

João informou não ter hospedagem ou projeto Google preparados e pediu comparar infraestrutura gratuita para praticar operação. Escolheu **publicar com Docker Compose** e depois retirou k3s da fila. Confirmou também não ter domínio próprio e manter teto zero. Cloudflare Free serve Angular/proxy, GitHub Actions mantém CI/CD e uma VM Linux ainda precisa ser provisionada para os dois Java, PostgreSQL e RabbitMQ. Oracle Always Free A1 continua candidata, com disponibilidade regional e conta ainda não comprovadas. Não houve criação de recursos ou aceite de termos/gastos.

Endereço sem compra de domínio: [workers.dev](https://developers.cloudflare.com/workers/configuration/routing/workers-dev/) fornece subdomínio para projetos pessoais; o template permanece desabilitado até o destino estar pronto. Para a API na VM, [nip.io/sslip.io](https://nip.io/) é candidata de DNS baseada no IP público, com emissão TLS por ACME/HTTP-01 conforme [Let's Encrypt](https://letsencrypt.org/docs/challenge-types/). Depende de terceiro, estabilidade do IP, acesso para validar/renovar certificado e cotas de emissão compartilhadas; não garante disponibilidade. A compatibilidade com o destino e o proxy ainda não foi ensaiada. Não houve escolha de hostname, solicitação de certificado ou implantação. Configuração pessoal Google em GOOGLE_SETUP.md.

Consulta oficial atual: [Cloudflare](https://developers.cloudflare.com/workers/platform/pricing/) mantém Workers Free com100mil chamadas/dia e10msCPU/invocação; Containers pertence ao plano pago, portanto não é hospedagem Java gratuita nesta proposta. [GitHub](https://docs.github.com/en/billing/concepts/product-billing/github-actions) mantém runners padrão gratuitos para repositórios públicos, com armazenamento/caches e modalidades pagas separados. [Oracle](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm) informa2OCPUs/12GB na franquia A1, capacidade sujeita à região e possível retomada por ociosidade. Isso não garante operação24/7.

Avaliação de engenharia: manter PostgreSQL evita reescrever/revalidar migrations, constraints, JDBC e transações apenas para usar [Atlas Free](https://www.mongodb.com/docs/atlas/reference/free-shared-limitations/). MongoDB é outra opção de banco, não substitui a VM que executa Java/RabbitMQ. Compose reaproveita a baseline existente e exercita imagens, redes, volumes, recuperação e deploy. k3s acrescenta operação de cluster, Ingress e volumes; em uma VM continua sem alta disponibilidade. O [mínimo documentado](https://docs.k3s.io/installation/requirements) do servidor é2cores/2GB, além dos aplicativos. Não houve autorização de mudança de banco ou instalação k3s no computador de João.

Primeiro login Google cria conta individual vazia, sem e-mail como chave do vínculo externo. Em28/11 João autorizou também cadastro próprio com e-mail/senha, mantendo Google principal e login obrigatório por qualquer método. Esse cadastro não comprova posse do e-mail e não associa contas Google; contrato e limites em EMAIL_REGISTRATION.md. Configuração do projeto/cliente Google será feita por João; nenhum segredo será solicitado no chat. O restante deste arquivo conserva o histórico e suas datas; não antecipa publicação ou remoção de bloqueios.

Pesquisa em 24/10/2026, a pedido de João. **Planejamento para depois do aceite local em andamento; destino não escolhido e nenhum deploy, conta, gasto ou recurso externo criado.** Links e limites precisam ser reconferidos antes da contratação/publicação. A exceção de Kubernetes local não autoriza implantação externa nem acesso do agente ao daemon.

## Recomendação

Em 04/11/2026, a primeira candidata para o Angular com contas passou a ser **Cloudflare Workers Free com Static Assets**. O mesmo endereço público pode servir o Angular e encaminhar apenas as rotas da API ao backend. Para o backend, testar **uma VM Oracle Always Free A1** com os dois serviços Java, PostgreSQL e RabbitMQ em Compose. A documentação informa até 2 OCPUs e 12 GB de RAM no plano Always Free. A prova depende de capacidade regional, compatibilidade ARM64 e validação do HTTPS também entre o proxy e a origem. A Oracle pode recolher VMs ociosas. [Cloudflare SPA](https://developers.cloudflare.com/workers/static-assets/routing/single-page-application/) · [Oracle Always Free](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm)

Uma demonstração acessível pode facilitar a apresentação do trabalho. Isso é julgamento de produto, não promessa de contratação. Acompanhar o link com roteiro curto, vídeo de contingência e README/testes/limites verificáveis; resultado simulado, se houver modo ilustrativo futuro, precisa ser rotulado e não substituir o backend real.

## Frontend

| Opção | Adequação à demo | Limite relevante conferido |
|---|---|---|
| Cloudflare Workers Free com Static Assets — primeira candidata | Angular com fallback de SPA e proxy da API na mesma origem pública | Arquivos estáticos têm requisições gratuitas. As chamadas que invocam o Worker têm limite de 100 mil por dia e 10 ms de CPU por chamada |
| Netlify Free | Angular estático, redirects e domínio do provedor | 300 créditos/mês, limite rígido sem recarga automática; pode pausar até renovar a franquia |
| Vercel Hobby | Alternativa para projeto pessoal não comercial | Uso pessoal/não comercial e cotas próprias; excedê-las pode suspender a funcionalidade |
| Cloudflare Pages Free | Alternativa para conteúdo estático | 500 builds/mês e20 min por build; funções têm cotas separadas |

Fontes: [Cloudflare Workers](https://developers.cloudflare.com/workers/platform/pricing/), [Angular no Netlify](https://docs.netlify.com/build/frameworks/framework-setup-guides/angular/), [Netlify Free](https://docs.netlify.com/manage/accounts-and-billing/billing/billing-for-credit-based-plans/credit-based-pricing-plans/), [Vercel Hobby](https://vercel.com/docs/plans/hobby), [Cloudflare Pages](https://developers.cloudflare.com/pages/platform/limits/).

Para a demo com contas, o ponto de entrada público precisa servir o Angular e encaminhar `/auth/**` e `/transacoes/**` na mesma origem HTTPS. A configuração deve dar fallback ao Angular em `/entrar`, `/nova` e `/consultar`, e preservar os cabeçalhos de sessão e contexto de conta nas rotas da API. O proxy de desenvolvimento atende ao ensaio local. Banco, broker e segredos ficam na infraestrutura do backend.

## Backend: onde o gratuito precisa ser comprovado

| Candidata | O que existe | Consequência para o CredPay |
|---|---|---|
| Oracle Always Free A1 | Documentação atual:2 OCPUs/12 GB totais Arm, com franquias de armazenamento próprias | Pode acomodar uma prova da pilha em VM, mas exige baseline/testes/inventário ARM64; há falta de capacidade por região e possível retomada de instância ociosa |
| Render Free + bancos/broker externos | Web services gratuitos dormem após 15 min sem tráfego HTTP/WebSocket;750 horas/mês compartilhadas; Postgres Free expira em 30 dias | O consumidor AMQP não é acordado por mensagem de fila. Dois serviços 24/7 excedem750 horas em um mês de 30 dias; cold start interfere no timeout de 8 s atual do console |
| Railway Free | Trial de 30 dias/US$ 5, depois franquia de US$ 1/mês; limites por serviço | Crédito não é garantia de manter a pilha inteira continuamente; medir custo/consumo antes de escolher |

Fontes: [Oracle Always Free](https://docs.oracle.com/en-us/iaas/Content/FreeTier/freetier_topic-Always_Free_Resources.htm), [Render Free](https://render.com/docs/free), [Railway](https://railway.com/pricing). A adequação à aplicação é inferência de engenharia, não teste de deploy já realizado. Não prometer backend gratuito 24/7 ou gerar tráfego artificial para contornar limites dos provedores.

Na VM candidata, preservar os dois aplicativos, propriedade separada dos dados e RabbitMQ real; Compose pode reduzir operação para essa demo, mantendo Kubernetes como evidência local/CI. Isso é proposta, não decisão de implantação. A baseline atual foi provada em linux/amd64; Java portável não comprova imagens, bibliotecas nativas e inventário ARM64.

Como alternativas de dados, [Neon Free](https://neon.com/pricing) informa 100 projetos, 1 GB e 100 CU-h por projeto, com suspensão por inatividade. O polling periódico da outbox pode manter o banco ativo mesmo sem visitantes; medir esse consumo antes de supor que o projeto ficará dentro da franquia. [CloudAMQP Little Lemur](https://www.cloudamqp.com/plans/) informa RabbitMQ compartilhado gratuito com cotas. **Compatibilidade das quatro filas quorum, políticas, permissões, vhost, TLS e limites do broker ainda não foi comprovada nesse plano.** AMQP compatível não equivale a aceitar toda a baseline; não trocar quorum por classic ou substituir o broker por LavinMQ silenciosamente para caber no gratuito.

Vercel também documenta runtime de containers em beta. Portanto, não é correto descartar Java por linguagem; custo, duração, modelo de execução e suporte ao consumidor persistente precisariam de uma prova própria antes de escolher essa rota. [Runtimes oficiais](https://vercel.com/docs/functions/runtimes).

## Incremento público após o fechamento local

Preparação técnica em05/11, sem deploy: os índices exatos já fixados de Temurin, PostgreSQL e RabbitMQ contêm variantes Linux/ARM64. A tag atual PostgreSQL17.11-bookworm mudou, mas o índice fixado051f7b7b continua contendo o manifesto ARM64b260573038b3770e3d1aba5a9a033bdd19c4b16304b104d4b4256c75d8f15123; não substituir o pin por tag móvel. Foram consultados somente metadados oficiais, sem executar imagens ARM. [PostgreSQL oficial](https://hub.docker.com/_/postgres) · [RabbitMQ oficial](https://hub.docker.com/_/rabbitmq).

Prova executada em06/11: PR230/2078d39 passou build e fluxo real em ARM64 e AMD64 no [Images CI42270482446](https://github.com/Joaomagh/credpay/actions/runs/42270482446), com quatro imagens conferidas, apps sem privilégios, filas quorum, aprovação/rejeição e replay estável; detalhes em spec§9.162. Próximos aceites: inventário ARM64 e sessão/contas, preservando o perfil AMD64 e os guards locais de kind. Isso não comprova dimensionamento ou operação na Oracle.

Inventário ARM64 concluído na PR232/e668a8b: os dois perfis passaram identidade/completude, com JARs HIGH0/CRITICAL0 e cada imagem HIGH2/CRITICAL0. O HIGH é um único CVEAPT em dois pacotes; a publicação está bloqueada até remediação comprovada ou direção explícita aplicável, sem aceite atual. [Triagem](../infra/security/TRIAGE.md). Contrato HTTP de sessão em Java/PostgreSQL nativos é o próximo slice de CI; não comprova ainda HTTPS ou navegador no destino.

Contas Cloudflare/Oracle, capacidade regional, HTTPS da origem, configuração privada/expiração dos dados e smoke externo continuam pendentes; nenhuma URL pública foi criada. As correções Sonar não substituem esses testes ou a autorização específica do destino.

Contrato HTTP de sessão nativo concluído na PR233/c29af39:6cenários em cada arquitetura, com5checks/gate OK. O [proxy candidato](../frontend/edge/README.md) tem origem HTTPS, rotas explícitas e limites. A PR243/42cc931 executou4contratos no runtime **local** Workers e passou7checks/gate; ainda não foi implantado. O modelo faz cada asset/chamada invocar o Worker; a franquia precisa incluir toda essa navegação. Não há origem real, certificado, conta ou URL criada por esse preparo.

1. Escolher conta/região/plano e um orçamento máximo explícito com João; preservar teto zero quando essa for a opção, sem ativar upgrade/recarga/serviço pago automaticamente. Confirmar disponibilidade antes de adaptar arquitetura.
2. Provar os dois serviços, bancos e broker no destino escolhido: primeiro acesso após ociosidade, POST/PENDENTE→GET final, replay e recuperação. Se houver suspensão, a interface precisa explicá-la antes de enviar o pedido; não declarar disponibilidade contínua.
3. Definir HTTPS e cookie `Secure`, provisionamento das contas, expiração de sessões e ciclo dos dados fictícios. Os limites do perfil local valem por instância. Conferir a identidade de origem no proxy e as cotas no destino. Bancos, AMQP, management, diagnósticos e métricas administrativas ficam internos. Revalidar dependências, imagens e achados no ambiente real.
4. Preparar configuração, testes e rollback revisáveis; só então obter autorização específica para a publicação no destino. Fazer smoke externo em desktop/mobile e conferir rotas, idempotência e decimal exato. Nenhum domínio pago ou Kubernetes cloud é requisito automático.

O objetivo é uma demo honesta que o visitante consiga abrir e entender. Deploy não comprova aprendizado de João, não encerra pendências de segurança e não transforma dados fictícios em um serviço financeiro real.

Preparação integrada naPR240/f64ebb9: `public-demo` agrupa autenticação, exigeHTTPS/TLS1.2ou1.3 com PKCS12 local e cookieJSESSIONID seguro/host-only. `server.ssl.key-store` deve ser URI `file:` sem autoridade/query/fragmento; senha e `CREDPAY_ORIGIN_TOKEN` vêm de configuração privada, nunca de exemplos funcionais noGit. O Worker recebe o mesmo segredo como binding `API_ORIGIN_TOKEN`, sem incluí-lo noAngular ou em `vars`. Configuração insegura aborta antes do servidor; management fica separado em127.0.0.1:9000 e não deve receber mapeamento público. Na fixtureCI as portas são aleatórias e o certificado tem confiança exclusiva, não é certificado de produção.

Prazo autenticado máximo15min desde login, sem renovar porpolling; logout/expiração excluem cookieSecure/HttpOnly/Lax. Há71testes Node e4testes no runtime Workers local, além de6cenários HTTPS nativos por arquitetura. Ainda faltam ambiente Workers hospedado, contas individuais para visitantes, retenção física/operacional dos dados, orçamento compartilhado e aceite externo. APT foi corrigido naPR239; o inventário de16/11 apontou PostgreSQLBookwormC4/H135 e candidataAlpineC1/H44. A candidata derivada de17/11 está em avaliação separada, sem promoção. Nenhum segredo, conta, DNS, serviço ou URL pública foi criado.

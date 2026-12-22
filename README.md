# Workload

Protótipo de uma vista individual de atividade mensal. Os registos de exemplo são fictícios e estão em `src/main/resources/demo/activity.json`.

O ficheiro de demonstração e os resumos mensais da API agrupam os registos em `tasks`, `reviews` e `training`. Cada lista tem os seus próprios campos e identifica o tipo de atividade sem precisar de `kind`.

## Estrutura do backend

O código Java fica em `src/main/java/pt/workload`. Cada tipo tem um ficheiro próprio.
`WorkloadApplication` inicia a aplicação.

O projeto tem seis pacotes principais. Apenas `model`, `service` e `integration` têm subpacotes.

| Pacote | Responsabilidade |
| --- | --- |
| `config` | Configurações do Jira, GitLab e HTTP. O record `Secret` oculta os tokens em texto e JSON. |
| `data` | Acesso aos registos, capacidades e datas de corte da demonstração. |
| `integration` | `JsonHttpClient` é o cliente HTTP partilhado. `jira` e `gitlab` agrupam os clientes e serviços de cada integração, com os respetivos records no subpacote `model`. |
| `model.activity` | `ActivityData` reúne listas de `TaskEntry`, `ReviewEntry` e `TrainingEntry`. Tarefas e revisões partilham `MergeRequestInfo`. |
| `model.summary` | Reúne os resumos mensais, os estados de carga (`LoadSignalEnum`) e a resposta da API (`Dashboard`). |
| `service` | `MonthlyWorkSummaryService` coordena o cálculo mensal. `calculator` contém os cálculos de tarefas, revisões e formação. `LoadSignalCalculator` classifica a carga de trabalho. |
| `web` | `ActivityController` trata as rotas e valida o mês selecionado. |

A API `/api/atividade` devolve em `loadSignal` o código do enum, por exemplo `ABOVE_CAPACITY`. O frontend traduz estes códigos em `activity.js`.

Os testes ficam em `src/test/java/pt/workload`. O teste da API fica na raiz e os testes de integração em `integration.jira` e `integration.gitlab`. Os restantes acompanham os pacotes das classes testadas.

Executa `mvn test` para validar as rotas e os resumos mensais com dados fictícios.

## Executar

Requer Java 21 e Maven. Na pasta do projeto:

```sh
mvn spring-boot:run
```

Abre [a vista de atividade](http://localhost:8080/atividade) e seleciona um mês para consultar os registos.

O painel abre em dezembro de 2026. A seleção do mês acompanha a navegação entre
Visão geral, Tarefas, GitLab, Perfil e formação e Feedback privado. Em Evolução,
seleciona um mês para regressar à visão geral. O feedback é uma simulação local
e as respostas desaparecem ao mudar de vista. O perfil é fictício.

Em **Perfil e formação**, cada conclusão mostra o código, o nome e a data.
Os exemplos de novembro e dezembro agrupam manualmente os registos equivalentes
num único percurso. As inscrições e os outros registos são exemplos fixos,
independentes do mês. Não há sincronização com a plataforma de formação.

## Prova de conceito com Jira e GitLab

O arranque do Workload e o comando `mvn test` deixam as consultas externas desativadas.
Os testes de integração usam o perfil Spring `poc` e só são executados com a
propriedade de sistema `workload.poc` correspondente ao serviço.

O ficheiro [application-poc.properties](src/test/resources/application-poc.properties)
define os endereços das APIs, a chave Jira, o projeto GitLab, o número do merge
request e os tempos de espera. Configura apenas as variáveis de ambiente do
serviço que queres testar. Guarda as credenciais fora do repositório.

| Serviço | Variáveis de ambiente |
|---|---|
| Jira Cloud | `JIRA_EMAIL`, `JIRA_TOKEN` com leitura de tarefas e utilizadores e `JIRA_CLOUD_ID` |
| GitLab | `GITLAB_TOKEN` com `read_api` |

Para obter o identificador do Jira, consulta o campo `cloudId` em
[tenant_info](https://mercadonait.atlassian.net/_edge/tenant_info).
Usa um token Atlassian com scopes para o endereço `api.atlassian.com`.

### Jira

```sh
mvn test -Dtest=JiraIntegrationTest -Dworkload.poc=jira
```

O teste consulta a conta autenticada e a tarefa configurada. Mostra o estado,
a correspondência do responsável, datas, tempos em segundos e tipos dos campos personalizados.

### GitLab

```sh
mvn test -Dtest=GitLabIntegrationTest -Dworkload.poc=gitlab
```

O teste consulta a conta e o merge request configurado. Mostra a autoria,
as datas e a presença da chave Jira no título, branch ou descrição.
A pesquisa desta referência é local e dispensa credenciais do Jira.

No IntelliJ, cria uma configuração JUnit para a classe pretendida e usa
`-Dworkload.poc=jira` ou `-Dworkload.poc=gitlab` nas opções da JVM.
Se faltar uma credencial, o teste selecionado falha antes de fazer pedidos HTTP.
Os dados reais não são guardados nem enviados para o painel de demonstração.

## Como ler os dados

Na **Visão geral**, os painéis ficam sempre abertos. O resumo de merge requests mostra as contagens em lista. «Criados» corresponde aos merge requests próprios do mês.

Na **Visão geral** e em **Tarefas**, o painel «Tarefas» mostra os mesmos seis indicadores mensais.

Em **Tarefas** e **GitLab**, o resumo fica sempre aberto e mostra os totais do mês, mesmo com filtros ativos. Selecionar um indicador destaca o cartão e abre a lista correspondente. Voltar a selecioná-lo desmarca o cartão e mantém a lista aberta. Em Tarefas, o resumo inclui os pontos de atenção. No GitLab, separa os merge requests próprios da colaboração.

Em **GitLab**, os painéis **Filtros** e **Lista de merge requests** começam
fechados. Em **Merge requests**, escolhe um cartão de «Próprios» ou «Colaboração».
O painel **Filtros** contém apenas aplicação e pipeline. Estas escolhas mantêm-se
ao mudar de cartão ou ao desmarcá-lo. «Revistos» inclui os que aprovaste. «Aprovados» mostra
apenas aqueles em que deste aprovação no mês. Cada merge request revisto
aparece uma vez, mesmo com várias revisões. O estado é o da data de corte.
Abre um registo para consultar as datas, a pipeline e as aprovações.
Os dados são simulados e o fecho do MR é independente do fecho da tarefa Jira.

Em **Tarefas**, o painel «Tarefas» apresenta os seis estados do Jira. O total
«Concluídas» reúne «Resolvidas» e «Fechadas». Seleciona os cartões de estado
para consultar cada grupo separadamente ou combinar vários estados.
Usa os cartões «Recebidas» ou «Transitadas» para escolher a origem e «Fora do prazo»
para consultar as tarefas ainda em aberto cujo prazo terminou até à data de corte.
Estas escolhas combinam-se com os estados e mantêm-se até serem desmarcadas,
até limpares os filtros ou mudares de mês.
Os restantes painéis começam fechados. Abre **Filtros** para escolher
tipo Jira, aplicação, prioridade e etiquetas. A lista única inclui recebidas e transitadas.
Selecionar um cartão abre a lista. Valores do mesmo grupo funcionam como
alternativas e grupos diferentes aplicam-se em conjunto. Cada cartão mostra
quantas tarefas correspondem ao valor com os outros grupos aplicados.
Uma tarefa com várias etiquetas aparece uma única vez. Usa **Limpar filtros**
para repor a lista. A seleção é limpa quando mudas de mês. O resumo mensal
e os pontos de atenção referem-se sempre ao mês completo até à data de corte.

A simulação usa as datas
de início, testes, resolução e fecho até à data de corte do mês. Tarefas em aberto
com bloqueio aparecem em «Em espera». Resolvidas e fechadas contam uma única vez
como concluídas, no mês da resolução.

- Na Visão geral, «Tarefas por origem» separa as tarefas transitadas do mês anterior das recebidas no mês selecionado. As colunas «Concluídas» e «Em aberto» somam os mesmos totais apresentados no resumo de tarefas.
- O painel «Merge requests» mostra quantos merge requests distintos foram revistos no mês. Várias rondas no mesmo mês contam uma vez. As revisões informais de tarefas não são contabilizadas.
- As formações aparecem no mês em que foram concluídas. São somadas as horas registadas e assinaladas as durações em falta.
- A vista descreve atividade registada. Os dados representam uma única pessoa fictícia.
- O gráfico e a pontualidade consideram as tarefas atribuídas no mês e o estado no fim desse mês. O resumo conta todas as conclusões pela data de conclusão, incluindo tarefas transitadas. A evolução parte de zero pendentes no início do ano de demonstração.
- Na simulação, os merge requests criados pertencem ao mês de atribuição da tarefa. A demonstração associa até um merge request por tarefa, através de `mergeRequest` e `mergedDate`. As revisões são eventos independentes.
- A capacidade mensal de demonstração varia entre 80 e 120 horas e está definida em `DemoActivityRepository`. A carga compara a soma do esforço estimado das tarefas atribuídas com essa capacidade; não inclui revisões nem formação.
- Os avisos surgem abaixo de 50% ou acima de 100% da capacidade. São sinais de carga atribuída, não diagnósticos nem classificações de desempenho. Antes de os usar com dados reais, é preciso considerar complexidade, trabalho não registado, disponibilidade, autonomia e feedback do colaborador.
- O gráfico compara horas atribuídas com capacidade e mostra a proporção de tarefas concluídas. O detalhe indica tarefas em aberto e prazos ultrapassados no fim do mês.
- A navegação avança por grupos fixos de três meses, de janeiro a março, abril a junho, julho a setembro e outubro a dezembro de 2026. Para em dezembro; a atividade de outro ano fica separada. Dezembro inclui dados até ao dia 21.

O serviço mensal calcula os indicadores em Java. A API JSON fornece o resumo à página HTML. A página usa JavaScript nativo e barras HTML.

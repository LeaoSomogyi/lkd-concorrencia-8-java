# lkd-concorrencia-8-java · Concorrência com virtual threads

[![CI](https://github.com/LeaoSomogyi/lkd-concorrencia-8-java/actions/workflows/ci.yml/badge.svg)](https://github.com/LeaoSomogyi/lkd-concorrencia-8-java/actions/workflows/ci.yml)

![Java 25](https://img.shields.io/badge/Java-25-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot 4.2](https://img.shields.io/badge/Spring%20Boot-4.2-6DB33F?logo=springboot&logoColor=white)
![Virtual Threads](https://img.shields.io/badge/Virtual%20Threads-on-ED8B00?logo=openjdk&logoColor=white)
![MongoDB 8](https://img.shields.io/badge/MongoDB-8-47A248?logo=mongodb&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-compose-2496ED?logo=docker&logoColor=white)
![k6](https://img.shields.io/badge/k6-load%20test-7D64FF?logo=k6&logoColor=white)
![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)

Este repositório é o **post #8** da série **"ASP.NET Core vs Spring Boot"** no LinkedIn. A ideia da série
**não é eleger um vencedor**: é mostrar, com código rodando, como cada stack resolve o mesmo problema e
onde cada uma brilha. Este é o lado **Java 25 + Spring Boot 4.2 (Spring MVC) + virtual threads**. O repo irmão, com o
**mesmo contrato HTTP**, é o [`lkd-concorrencia-8-net`](https://github.com/LeaoSomogyi/lkd-concorrencia-8-net)
(.NET 10 + ASP.NET Core + **async/await**). O índice da série e os textos dos posts ficam no
[`lkd-java-vs-net-posts`](https://github.com/LeaoSomogyi/lkd-java-vs-net-posts).

Uma API passa a maior parte do tempo **esperando**: o banco, outro serviço. As duas stacks resolveram o mesmo problema, não prender
uma thread do sistema operacional durante a espera, em lugares diferentes:

- **O Java mudou a thread.** Com virtual threads, o código continua bloqueante, e quem solta a thread é a JVM.
- **O .NET mudou o código.** Com `async`/`await`, o compilador corta o método em cada `await`, e a thread volta para o pool.

> **Os fornecedores deste repo são simulados.** Não há chamada de rede: cada "serviço externo" é um `Thread.sleep` dentro do próprio
> processo. Clientes HTTP, retry e circuit breaker são assunto do post #16.

---

## Sumário

1. [O que este repo demonstra](#1-o-que-este-repo-demonstra)
2. [Duas respostas para o mesmo problema](#2-duas-respostas-para-o-mesmo-problema)
3. [Virtual threads vêm ligadas no Boot 4? Não.](#3-virtual-threads-vêm-ligadas-no-boot-4-não)
4. [Arquitetura](#4-arquitetura)
5. [Como rodar](#5-como-rodar)
6. [Tour pelo código](#6-tour-pelo-código)
7. [O modo errado, para comparar](#7-o-modo-errado-para-comparar)
8. [Prazo, cancelamento e o cliente que desiste](#8-prazo-cancelamento-e-o-cliente-que-desiste)
9. [Dois jeitos de limitar](#9-dois-jeitos-de-limitar)
10. [Quando isto NÃO ajuda](#10-quando-isto-não-ajuda)
11. [Pegadinhas](#11-pegadinhas)
12. [Lado a lado com o .NET](#12-lado-a-lado-com-o-net)
13. [O que o Spring não tem pronto (e tudo bem)](#13-o-que-o-spring-não-tem-pronto-e-tudo-bem)
14. [E o StructuredTaskScope?](#14-e-o-structuredtaskscope)
15. [Testes](#15-testes)
16. [Performance (k6)](#16-performance-k6)
17. [Estrutura de pastas](#17-estrutura-de-pastas)
18. [Licença](#18-licença)

---

## 1. O que este repo demonstra

| Peça | Endpoint | O que mostra |
|---|---|---|
| 1 | `GET /api/concurrency/threads` | Em que thread a requisição roda, antes e depois de uma espera |
| 2 | `GET /api/products/{id}/availability` | A espera que não prende uma thread do sistema, e o modo errado ligável por variável |
| 3 | `GET /api/products/{id}/quote` | Três fornecedores em paralelo, com `invokeAll` num executor de virtual threads |
| 4 | `GET /api/products/{id}/quote` | O correlation id nas tarefas paralelas. O `MDC` não vai sozinho: vai à mão |
| 5 | `GET /api/products/{id}/quote?slow=true` | Prazo, resposta parcial e cancelamento por interrupção |
| 6 | `POST /api/products/{id}/labels` | No máximo 2 por vez, e o resto **espera**: `@ConcurrencyLimit(2)` |
| 7 | `GET /api/products/export` | 2 rodando, 2 na fila, e o resto recebe **503**: interceptor com `Semaphore` |

**Nenhuma dependência nova:** tudo já vem no JDK e no Spring Framework. O CRUD, a paginação e o acesso ao Mongo são os do
[post #7](https://github.com/LeaoSomogyi/lkd-acesso-dados-7-java#readme), que explica cada um.

### Endpoints

| Método | Rota | Chave | Resposta |
|---|---|---|---|
| GET | `/health` | | 200 |
| GET | `/api/products?page&size&sort` | | 200 página · 400 |
| GET | `/api/products/{id}` | | 200 · 404 |
| POST | `/api/products` | sim | 201 · 400 · 401 · 409 |
| PUT | `/api/products/{id}` | sim | 200 · 400 · 401 · 404 · 409 |
| DELETE | `/api/products/{id}` | sim | 204 · 401 · 404 |
| GET | `/api/products/{id}/availability` | | 200 · 404 |
| GET | `/api/products/{id}/quote?mode&slow` | | 200 · 400 · 404 |
| POST | `/api/products/{id}/labels` | sim | 200 · 401 · 404 |
| GET | `/api/products/export` | | 200 · 503 |
| GET | `/api/concurrency/threads` | | 200 |
| GET | `/api/concurrency/counters` | | 200 |

---

## 2. Duas respostas para o mesmo problema

A mesma requisição, com 200 ms de espera no meio. No Java, a virtual thread **desmonta** da thread do sistema (o *carrier*) e
depois monta em outra:

```mermaid
sequenceDiagram
    participant V as Virtual thread
    participant C1 as Carrier 1
    participant C2 as Carrier 2
    Note over V,C2: Java: a requisição tem UMA virtual thread, do começo ao fim
    V->>C1: monta e roda o controller
    V->>V: Thread.sleep(200)
    C1-->>V: desmonta, e o carrier atende outra requisição
    Note over V: a pilha fica guardada no heap
    V->>C2: acorda e monta no carrier que estiver livre
    C2-->>V: termina a resposta, ainda na mesma virtual thread
```

No .NET não existe "a thread da requisição". O que sobrevive à espera é um objeto pequeno, com o ponto em que o método parou:

```mermaid
sequenceDiagram
    participant T1 as Thread 8 do pool
    participant M as Máquina de estados
    participant T2 as Thread 12 do pool
    Note over T1,T2: .NET: a requisição passa de thread em thread
    T1->>M: roda até o await Task.Delay(200)
    M-->>T1: guarda onde parou, e a thread volta para o pool
    Note over M: nenhuma thread esperando
    M->>T2: o timer disparou e o resto do método entra na fila
    T2-->>T2: termina a resposta
```

A peça 1 deixa isso visível (os ids e os carriers mudam a cada chamada):

```json
{ "stack": "spring-boot-4", "mode": "virtual",
  "before": { "threadId": 61, "virtual": true, "carrier": "ForkJoinPool-1-worker-1" },
  "after":  { "threadId": 61, "virtual": true, "carrier": "ForkJoinPool-1-worker-2" },
  "sameThread": true }
```

Aqui `sameThread` é **sempre** `true`; só o `carrier` pode mudar. No .NET async, pode dar `false`.

| | Virtual threads (Java) | async/await (.NET) |
|---|---|---|
| O código muda? | Não: `Thread.sleep` e driver síncrono continuam iguais | Sim: `async` do controller ao driver |
| Quem solta a thread | A JVM, nas esperas do JDK (`sleep`, rede, locks) | O `await` |
| Dá para ver onde espera? | Não, a assinatura é a mesma | Sim: `Task` na assinatura e `await` na linha |
| O jeito clássico de estragar | Esquecer de ligar | Um `.Result` no meio do caminho |

O Java não tem API pública para o carrier: ele sai do `toString()` da thread, um formato que não é contrato. Serve para o post, não
para produção.

---

## 3. Virtual threads vêm ligadas no Boot 4? Não.

Vários textos dizem que sim. O código diz que não: em
[`Threading.java`](https://github.com/spring-projects/spring-boot/blob/v4.2.1/core/spring-boot/src/main/java/org/springframework/boot/thread/Threading.java),
na tag v4.2.1, a propriedade é lida com `false` como padrão. Sem ela, o Tomcat continua com um pool de **200** threads de plataforma.

Ligar é uma linha, e é a linha deste post:

```yaml
spring:
  threads:
    virtual:
      enabled: ${APP_VIRTUAL_THREADS:true}   # o padrão do Boot é false
```

Com ela, o Tomcat cria uma virtual thread por requisição, e o `applicationTaskExecutor` do Boot também passa a usá-las. As
propriedades de pool, como `server.tomcat.threads.max`, deixam de valer: não há mais pool. O app loga o modo no startup:

```text
Modo de concorrência: virtual
```

---

## 4. Arquitetura

```mermaid
flowchart LR
    C(["Cliente HTTP"]) --> F["CorrelationIdFilter<br/>preenche o MDC"]
    F --> EL["ExportLimitInterceptor<br/>só no export: 2 + 2"]
    EL --> PC["ProductController"]
    F --> CC["ConcurrencyController<br/>threads e counters"]
    PC --> AS["AvailabilityService"] --> SG["StockGateway<br/>200 ms"]
    PC --> QS["QuoteService<br/>prazo de 500 ms"] --> FO["SupplierFanOut<br/>uma virtual thread por tarefa"]
    FO --> SP["SupplierGateway x3<br/>100, 150 e 200 ms"]
    PC --> LS["LabelService"] --> LP["LabelPrinter<br/>@ConcurrencyLimit(2)"]
    PC --> ES["ExportService<br/>1000 ms"]
    PC --> PS["ProductService<br/>CRUD"]
    SG --> SL["SimulatedLatency<br/>Thread.sleep"]
    SP --> SL
    LP --> SL
    ES --> SL
    CC --> SL
```

Todos os services leem o produto pelo `ProductRepository` (Spring Data, com o driver **síncrono** do Mongo), que ficou fora do desenho
para não virar um novelo. Toda espera simulada passa pelo `SimulatedLatency`, que é só isto:

```java
Thread.sleep(millis);
```

Ele não sabe em que tipo de thread está. É a mesma linha nos dois modos.

---

## 5. Como rodar

**Pré-requisito: só Docker** (com Docker Compose v2). Nada de JDK ou Maven na máquina.

```bash
git clone https://github.com/LeaoSomogyi/lkd-concorrencia-8-java.git
cd lkd-concorrencia-8-java
docker compose up --build
```

A API sobe em **http://localhost:8081** (o repo .NET usa a 8082, então dá para rodar os dois juntos).

**Swagger UI: http://localhost:8081/swagger** (documento em
[`/openapi/v1.json`](http://localhost:8081/openapi/v1.json)). Para testar uma escrita por lá:

1. Clique em **Authorize**.
2. Informe `lkd-demo-key`, confirme em **Authorize** e feche a janela.
3. Abra `POST /api/products`, clique em **Try it out** e em **Execute** (o corpo de exemplo já vem preenchido).

| Variável | Default | Para quê |
|---|---|---|
| `APP_VIRTUAL_THREADS` | `true` | `false` volta às threads de plataforma: [o modo errado](#7-o-modo-errado-para-comparar) |
| `MONGODB_URI` | `mongodb://localhost:27017/lkd` (no compose: `mongodb://mongo:27017/lkd`) | conexão com o Mongo |
| `APP_API_KEY` | `lkd-demo-key` | chave exigida em POST/PUT/DELETE. Vazia, o app não sobe |

Para depurar na IDE, rode `docker run --rm -p 27017:27017 mongo:8` e a classe `LkdConcorrenciaApplication` direto: este
projeto não depende de nenhum arquivo gerado pelo Maven.

### Todos os endpoints, com `curl`

```bash
BASE=http://localhost:8081
KEY='X-Api-Key: lkd-demo-key'
JSON='Content-Type: application/json'

curl -s $BASE/health                      # {"status":"UP","stack":"spring-boot-4"}

# Um produto para brincar. Guarde o id
ID=$(curl -s -X POST $BASE/api/products -H "$JSON" -H "$KEY" \
  -d '{"name":"Teclado","sku":"KB-001","price":199.90,"stock":10}' | jq -r .id)

# Peça 1: rode algumas vezes. O threadId de before e after é sempre o mesmo; o carrier pode mudar
curl -s $BASE/api/concurrency/threads

# Peça 2: 200 ms de espera
curl -s $BASE/api/products/$ID/availability

# Peça 3: em paralelo leva o tempo do mais lento; em sequência, a soma. Compare o elapsedMs
curl -s "$BASE/api/products/$ID/quote"
curl -s "$BASE/api/products/$ID/quote?mode=sequential"
curl -s "$BASE/api/products/$ID/quote?mode=turbo"                # 400: errors.mode

# Peça 4: o mesmo id nas três ofertas
curl -s -H 'X-Correlation-Id: meu-id-123' "$BASE/api/products/$ID/quote" | jq '.offers[].correlationId'

# Peça 5: o beta demora 3 s, o prazo é 500 ms, e a resposta sai parcial
curl -s "$BASE/api/products/$ID/quote?slow=true"
curl -s $BASE/api/concurrency/counters                           # cancelled subiu

# Peça 6: 6 etiquetas ao mesmo tempo. Todas dão 200; olhe o concurrent e o waitedMs
for i in 1 2 3 4 5 6; do curl -s -w '\n' -X POST -H "$KEY" $BASE/api/products/$ID/labels & done; wait

# Peça 7: 6 exportações ao mesmo tempo. 4 dão 200 e 2 dão 503
for i in 1 2 3 4 5 6; do curl -s -o /dev/null -w '%{http_code}\n' $BASE/api/products/export & done; wait

# O CRUD de sempre
curl -s "$BASE/api/products?page=0&size=2&sort=price,desc"
curl -s $BASE/api/products/$ID
curl -s -X PUT $BASE/api/products/$ID -H "$JSON" -H "$KEY" \
  -d '{"name":"Teclado 2","sku":"KB-001","price":149.90,"stock":5,"version":0}'
curl -si -X DELETE $BASE/api/products/$ID -H "$KEY"
```

O mesmo roteiro, automatizado, está em [`scripts/smoke.sh`](scripts/smoke.sh) (idêntico ao do repo .NET):

```bash
docker compose up --build -d --wait mongo app
BASE_URL=http://localhost:8081 ./scripts/smoke.sh
```

---

## 6. Tour pelo código

Base: `src/main/java/br/com/leaosomogyi/lkd/concorrencia/`.

| Peça | Arquivo | O que olhar |
|---|---|---|
| 1 | [`dto/ThreadsResponse.java`](src/main/java/br/com/leaosomogyi/lkd/concorrencia/dto/ThreadsResponse.java) | Como descobrir o carrier, e por que não copiar para produção. |
| 2 | [`application.yml`](src/main/resources/application.yml) | A linha que liga tudo. |
| 2 | [`concurrency/SimulatedLatency.java`](src/main/java/br/com/leaosomogyi/lkd/concorrencia/concurrency/SimulatedLatency.java) | Um `Thread.sleep` que não sabe em que thread está. |
| 2 | [`service/AvailabilityService.java`](src/main/java/br/com/leaosomogyi/lkd/concorrencia/service/AvailabilityService.java) | Código bloqueante comum, sem `CompletableFuture` nem reativo. |
| 3 e 5 | [`concurrency/SupplierFanOut.java`](src/main/java/br/com/leaosomogyi/lkd/concorrencia/concurrency/SupplierFanOut.java) | **O coração do post:** `invokeAll` com prazo e o `switch` sobre `future.state()`. |
| 3 e 5 | [`service/QuoteService.java`](src/main/java/br/com/leaosomogyi/lkd/concorrencia/service/QuoteService.java) | A resposta parcial e a régua sequencial. |
| 4 | [`concurrency/MdcPropagation.java`](src/main/java/br/com/leaosomogyi/lkd/concorrencia/concurrency/MdcPropagation.java) | Copia o MDC, repõe na outra thread, limpa no fim. |
| 4 e 5 | [`gateway/SupplierGateway.java`](src/main/java/br/com/leaosomogyi/lkd/concorrencia/gateway/SupplierGateway.java) | Lê o id do MDC e conta quem começou, terminou e foi cancelado. |
| 6 | [`gateway/LabelPrinter.java`](src/main/java/br/com/leaosomogyi/lkd/concorrencia/gateway/LabelPrinter.java) · [`config/ResilienceConfig.java`](src/main/java/br/com/leaosomogyi/lkd/concorrencia/config/ResilienceConfig.java) | A anotação que limita e a que faz a primeira valer. |
| 7 | [`web/ExportLimitInterceptor.java`](src/main/java/br/com/leaosomogyi/lkd/concorrencia/web/ExportLimitInterceptor.java) | O semáforo justo, a fila contada e a vaga devolvida no `afterCompletion`. |

---

## 7. O modo errado, para comparar

"Errado" aqui é o **padrão do Boot**: threads de plataforma. Cada requisição em espera segura uma das 200 threads do Tomcat, e a de
número 201 aguarda na fila com a CPU parada.

```bash
APP_VIRTUAL_THREADS=false docker compose up -d --force-recreate app
curl -s http://localhost:8081/api/concurrency/threads       # "mode":"platform", "carrier":null
docker compose up -d app                                    # volta ao normal
```

**A conta do teto.** Se a espera prende a thread, a vazão máxima é `threads / tempo de espera`:

| Modo | Quem limita | Teto do `availability` |
|---|---|---|
| Threads de plataforma | 200 threads | 200 / 0,2 s = **1.000 req/s** |
| Virtual threads | os 1.000 usuários do k6 | 1.000 / 0,2 s = **5.000 req/s** |

É aritmética, não medição: a medição está na [seção de performance](#16-performance-k6). O teste
[`PlatformThreadsTest`](src/test/java/br/com/leaosomogyi/lkd/concorrencia/PlatformThreadsTest.java) mostra o mesmo efeito em miniatura: com um pool de 2 threads, seis esperas de
200 ms levam três rodadas. No [`VirtualThreadsTest`](src/test/java/br/com/leaosomogyi/lkd/concorrencia/VirtualThreadsTest.java), com a mesma configuração, levam o tempo de uma.

O `quote` continua paralelo nos dois modos: a variável só troca as threads do **Tomcat**, e o `SupplierFanOut` tem as próprias.

---

## 8. Prazo, cancelamento e o cliente que desiste

### O prazo

```java
futures = executor.invokeAll(tasks, 500, TimeUnit.MILLISECONDS);
```

O `invokeAll` devolve os `Future` **na ordem das tarefas** e já concluídos. Quem não terminou a tempo volta cancelado, e a thread dele
foi **interrompida**: o `Thread.sleep` lança `InterruptedException` e o trabalho para ali. O `switch` diz o que fazer com cada um:

| `future.state()` | O que vira |
|---|---|
| `SUCCESS` | oferta `OK` |
| `CANCELLED` | oferta `TIMEOUT`, com `complete: false`. Continua **200**: resposta parcial é decisão de negócio |
| `FAILED` | a exceção original sobe. Falha de verdade não se disfarça de prazo |

Interromper é um pedido, não uma ordem. Funciona porque o `sleep` sabe ser interrompido; um laço de CPU que nunca olha a marca
continuaria rodando.

### O cliente que desiste

```bash
curl -s http://localhost:8081/api/concurrency/counters
curl -s --max-time 1 "http://localhost:8081/api/products/$ID/quote?mode=sequential&slow=true"
sleep 4
curl -s http://localhost:8081/api/concurrency/counters
```

| Depois do `curl` que desistiu | `started` | `completed` | `cancelled` |
|---|---|---|---|
| Este repo | +3 | +3 | +0 |
| Repo .NET | +2 | +1 | +1 |

O Spring MVC trabalhou até o fim **para ninguém**. A API de servlet não avisa que a conexão caiu; o app só descobre quando tenta
escrever a resposta. No .NET, o `CancellationToken` da action é acionado e o trabalho para no meio. Aqui a defesa é o **prazo**: com
ele, o desperdício tem tamanho máximo. O CI de cada repo confere a sua linha da tabela.

---

## 9. Dois jeitos de limitar

Com 200 threads, o pool do Tomcat também servia de freio. Sem ele, quem protege o recurso escasso é você:

| | Esperar a vez (`labels`) | Rejeitar o excesso (`export`) |
|---|---|---|
| Como | `@ConcurrencyLimit(2)` no `LabelPrinter` | `ExportLimitInterceptor`, 2 rodando + 2 na fila |
| Onde age | Em volta de um método | Na porta, antes do controller |
| 6 ao mesmo tempo | 6x 200, em três levas | 4x 200 e 2x 503 com `Retry-After: 1` |
| Tamanho da fila | Sem limite | Limitado |
| Quando usar | A espera é curta e todos precisam ser atendidos | O trabalho é caro, e é melhor avisar logo do que deixar esperando |

O primeiro é uma anotação do próprio Spring Framework (desde o 7.0):

```java
@ConcurrencyLimit(2)
public PrintedLabel print(long arrivedAtNanos) { ... }
```

Ela também sabe rejeitar na hora (`policy = REJECT`, desde o 7.0.3) e esperar com prazo (`accessTimeout`, desde o 7.1.1). **Se você não
precisa de fila, `REJECT` resolve com uma linha.** Só a fila de tamanho limitado é à mão.

O perigo de esperar é a fila crescer sem ninguém ver. O de rejeitar é o cliente não saber o que fazer com o 503; por isso o
`Retry-After`. Os dois limites valem **por instância do app**: com três réplicas, são três vezes mais.

---

## 10. Quando isto NÃO ajuda

- **Trabalho de CPU.** A virtual thread solta o carrier enquanto **espera**. Calcular hash, comprimir ou gerar PDF não é esperar:
  2 CPUs continuam sendo 2, com virtual threads, com `async` ou sem nada disso.
- **O gargalo muda de lugar.** Sem o limite de 200 threads, 1.000 requisições chegam juntas ao banco. O próximo teto é o pool de
  conexões do Mongo (**100** por padrão nos dois drivers) e, depois, a memória.
- **Uma requisição sozinha não fica mais rápida.** O `availability` leva os mesmos 200 ms. O ganho é quantas cabem ao mesmo tempo.
  Quem encurta uma requisição é o fan-out.

---

## 11. Pegadinhas

1. **Virtual threads não vêm ligadas** no Boot 4. Ver a [seção 3](#3-virtual-threads-vêm-ligadas-no-boot-4-não).
2. **O `MDC` não segue para outra thread.** Ele é um `ThreadLocal`: na tarefa paralela o correlation id chega vazio, e o log fica
   órfão. Tem teste: `MdcDoesNotFollowVirtualThreadsTest`.
3. **Um `ExecutorService` como `@Bean` derruba o executor do Boot.** O `applicationTaskExecutor` só existe se não houver outro
   `Executor` no contexto, e some sem aviso. Aqui o executor fica escondido no `SupplierFanOut`. Outra saída é
   `@Bean(defaultCandidate = false)`. Tem teste: `ApplicationTaskExecutorTest`.
4. **`synchronized` não prende mais o carrier** desde o JDK 24 ([JEP 491](https://openjdk.org/jeps/491)). O conselho de trocar tudo por
   `ReentrantLock` envelheceu. Com código nativo na pilha, ainda prende.
5. **Não faça pool de virtual threads.** Elas são baratas e descartáveis. Para limitar, use semáforo ou `@ConcurrencyLimit`.
6. **`InterruptedException` apaga a marca de interrupção.** Quem captura e segue em frente esconde o cancelamento. Reponha com
   `Thread.currentThread().interrupt()`.
7. **`ThreadLocal` como cache de objeto caro** funcionava com 200 threads reaproveitadas. Com uma virtual thread por requisição, vira
   um objeto novo por requisição.
8. **`@ConcurrencyLimit` sem `@EnableResilientMethods` não faz nada**, em silêncio. O Boot não liga sozinho.
9. **`@ConcurrencyLimit` é proxy.** A chamada de dentro da própria classe passa direto. Tem teste: `ConcurrencyLimitSelfInvocationTest`.
10. **`@ConcurrencyLimit` não garante a ordem da fila.** Quem chega no momento certo pode passar na frente de quem já esperava. Se a
    ordem importa, use um `Semaphore` justo.
11. **`tryAcquire()` fura a fila**, mesmo num semáforo justo. O `tryAcquire(0, SECONDS)` a respeita.
12. **Devolver a vaga no `postHandle` perde vagas:** ele não roda quando o controller lança exceção. O `afterCompletion` roda.
13. **Sem virtual threads, esperar no `@ConcurrencyLimit` prende uma das 200 threads.** O limite de um recurso pode parar o app inteiro.
14. **O MockMvc não prova nada sobre threads.** Ele roda o controller na thread do teste. Para isso, suba um Tomcat (`RANDOM_PORT`).

---

## 12. Lado a lado com o .NET

| Spring Boot 4.2 / Java 25 (este repo) | ASP.NET Core 10 |
|---|---|
| `spring.threads.virtual.enabled=true` | `async`/`await` na cadeia toda |
| `Thread.sleep` | `await Task.Delay` |
| `newVirtualThreadPerTaskExecutor` + `invokeAll` | `Task.WhenAll` |
| `invokeAll(tasks, timeout)` | `CancellationTokenSource.CancelAfter` |
| interrupção da thread | `CancellationToken` |
| `MDC` / `ThreadLocal` | `AsyncLocal` |
| `ScopedValue` | (sem equivalente direto) |
| `StructuredTaskScope` (preview) | `Task.WhenAll` + token ligado |
| `@ConcurrencyLimit` | `SemaphoreSlim` |
| (à mão) interceptor + `Semaphore` | `AddRateLimiter` |
| `synchronized` / `ReentrantLock` | `lock` / `SemaphoreSlim` |
| carrier (`ForkJoinPool`) | thread do `ThreadPool` |

### Pronto x à mão, nos dois sentidos

| Recurso | Spring Boot | ASP.NET Core |
|---|---|---|
| Ligar tudo sem mexer no código | **Pronto:** uma propriedade | À mão: `async` do controller ao driver |
| Limitar um método qualquer a N execuções | **Pronto:** `@ConcurrencyLimit(2)` | À mão: `SemaphoreSlim`, `try` e `finally` |
| Limite na porta, com fila limitada e rejeição | À mão: interceptor com `Semaphore` e contador | **Pronto:** `AddConcurrencyLimiter` |
| Contexto nas tarefas paralelas | À mão: copiar o `MDC` para a outra thread | **Pronto:** `AsyncLocal` |
| Cancelar quando o cliente desiste | O servlet não avisa; a defesa é o prazo | **Pronto:** o `CancellationToken` da action |

---

## 13. O que o Spring não tem pronto (e tudo bem)

**Fila de tamanho limitado.** O `@ConcurrencyLimit` espera ou rejeita, mas não tem "até M na fila". À mão: o
[`ExportLimitInterceptor`](src/main/java/br/com/leaosomogyi/lkd/concorrencia/web/ExportLimitInterceptor.java), um `Semaphore` justo e um contador. No .NET, são três linhas de
configuração do `AddConcurrencyLimiter`.

**Contexto nas tarefas paralelas.** À mão: o [`MdcPropagation`](src/main/java/br/com/leaosomogyi/lkd/concorrencia/concurrency/MdcPropagation.java), que copia o MDC, repõe na outra
thread e limpa no fim. Há um caminho semipronto, só para o executor do Boot: `spring.task.execution.propagate-context=true`, mais a
biblioteca `context-propagation` com o accessor do MDC registrado. No .NET, o `AsyncLocal` vai sozinho.

**Cancelar quando o cliente desiste.** Não há equivalente honesto à mão no Spring MVC: a defesa é o prazo da
[seção 8](#8-prazo-cancelamento-e-o-cliente-que-desiste).

No outro sentido, o repo irmão tem a seção **"O que o .NET não tem pronto (e tudo bem)"**: limite por anotação em método e ligar tudo
sem mexer no código. ([lkd-concorrencia-8-net](https://github.com/LeaoSomogyi/lkd-concorrencia-8-net#readme))

---

## 14. E o StructuredTaskScope?

É o desenho certo para o fan-out: as tarefas têm um dono, a falha de uma pode cancelar as irmãs, e o contexto em `ScopedValue` é herdado
por elas. Este repo **não** usa porque, no Java 25, ele ainda é *preview* ([JEP 505](https://openjdk.org/jeps/505), 5ª prévia): exigiria
`--enable-preview`, e a API mudou nas versões seguintes. A versão final está prevista para o **JDK 28**, em março de 2027
([JEP 543](https://www.infoq.com/news/2026/10/jep-543-jdk-28/)).

E o `ScopedValue`, que já é final no 25 ([JEP 506](https://openjdk.org/jeps/506))? Sozinho não resolve a peça 4: ele só é herdado por
tarefas criadas num `StructuredTaskScope`, não por um `ExecutorService`. Por enquanto, `invokeAll` com prazo e uma cópia do MDC.

---

## 15. Testes

```bash
mvn verify      # precisa do JDK 25
```

Sem JDK na máquina:

```bash
docker run --rm -v "$PWD":/app -w /app maven:3.9-eclipse-temurin-25 mvn -B verify
```

Nenhum teste precisa do Mongo: a API sobe com um repository em memória. Os de tempo usam margens largas, porque a máquina do CI oscila.

| Teste | O que confere |
|---|---|
| [`VirtualThreadsTest`](src/test/java/br/com/leaosomogyi/lkd/concorrencia/VirtualThreadsTest.java) | Tomcat de verdade: a mesma virtual thread antes e depois do `sleep`, seis esperas no tempo de uma e o cliente que desiste. |
| [`PlatformThreadsTest`](src/test/java/br/com/leaosomogyi/lkd/concorrencia/PlatformThreadsTest.java) | `APP_VIRTUAL_THREADS=false`: thread de plataforma, e as seis esperas fazem fila. |
| [`QuoteApiTest`](src/test/java/br/com/leaosomogyi/lkd/concorrencia/QuoteApiTest.java) | Paralelo x soma, ordem, preços, `mode` inválido, contexto, prazo e o contador `cancelled`. |
| [`SupplierFanOutTest`](src/test/java/br/com/leaosomogyi/lkd/concorrencia/concurrency/SupplierFanOutTest.java) | Ordem, interrupção da tarefa atrasada, falha que não vira prazo e a marca de interrupção reposta. |
| [`MdcDoesNotFollowVirtualThreadsTest`](src/test/java/br/com/leaosomogyi/lkd/concorrencia/concurrency/MdcDoesNotFollowVirtualThreadsTest.java) | Sem o `wrap`, vazio. Com ele, chega e não vaza para a próxima tarefa. |
| [`LabelsApiTest`](src/test/java/br/com/leaosomogyi/lkd/concorrencia/LabelsApiTest.java) | Seis ao mesmo tempo, nunca mais de dois, todos 200. |
| [`ConcurrencyLimitSelfInvocationTest`](src/test/java/br/com/leaosomogyi/lkd/concorrencia/gateway/ConcurrencyLimitSelfInvocationTest.java) | As duas formas de o `@ConcurrencyLimit` não fazer nada. |
| [`ExportApiTest`](src/test/java/br/com/leaosomogyi/lkd/concorrencia/ExportApiTest.java) | 4x 200 e 2x 503, e a vaga devolvida depois de sucesso e de exceção. |
| [`ApplicationTaskExecutorTest`](src/test/java/br/com/leaosomogyi/lkd/concorrencia/config/ApplicationTaskExecutorTest.java) | O executor do Boot continua no contexto, e some quando há outro `Executor`. |
| [`AvailabilityApiTest`](src/test/java/br/com/leaosomogyi/lkd/concorrencia/AvailabilityApiTest.java) | Com estoque, sem estoque e 404. |

CRUD, paginação, versão, validação, erros do framework, índices e OpenAPI continuam cobertos pelos testes que vieram dos posts anteriores.

> O CI roda `mvn verify`, sobe o compose, executa o smoke contra um Mongo real, confere a conta do cliente que desistiu e repete o
> `quote` com threads de plataforma.

---

## 16. Performance (k6)

O [`perf/load.js`](perf/load.js), idêntico nos dois repos, roda dois cenários, um depois do outro:

| Cenário | Carga | Alvo | Teto teórico |
|---|---|---|---|
| `wait` | 1.000 usuários por 30 s | `availability` (200 ms de espera) | 1.000 / 0,2 s = 5.000 req/s |
| `fanout` | 200 usuários por 20 s | `quote` (três esperas em paralelo) | 200 / 0,2 s = 1.000 req/s |

Chegar perto do teto quer dizer que a espera não custou thread. **Não é corrida de velocidade**, e o teto é o mesmo nos dois repos.

```bash
docker compose up --build -d --wait mongo app
docker compose --profile perf run --rm k6

# O modo errado: recria só o app e guarda o resultado com outro nome
APP_VIRTUAL_THREADS=false docker compose up -d --force-recreate app
STACK=spring-boot-4-platform docker compose --profile perf run --rm --no-deps k6

docker compose down -v
```

O `--no-deps` importa: sem ele, o `run` recriaria o app no modo padrão. Os resultados saem em `perf/results/summary-spring-boot-4.json` e
`summary-spring-boot-4-platform.json`. No modo errado, os limites do k6 podem reprovar: é o resultado, e não um defeito do teste. Se a
máquina reclamar de descritores com 1.000 conexões, use `ulimit -n 10240`.

**O container usa o G1 explicitamente** (`-XX:+UseG1GC` no [`Dockerfile`](Dockerfile)): com 2 CPUs e 1 GB, a JVM escolheria o
SerialGC sozinha. A medição que motivou a escolha está em
[`posts/04-mapeamento`](https://github.com/LeaoSomogyi/lkd-java-vs-net-posts/tree/main/posts/04-mapeamento).

### Resultados

Medido em 28/12/2026 num Apple M5 (Docker 29.9.3 com 10 CPUs e 8 GB; 2 CPUs e 1 GB por app), Java 25 + Spring Boot 4.2.1, .NET 10 + ASP.NET Core 10, `mongo:8`, k6 2.4.0 em container, um app de cada vez. Um MongoDB alheio ao teste estava ligado e ocioso nas rodadas do Java e nas do .NET com a fila padrão, e parado nas do .NET com a fila de 10.000.

Mediana das rodadas 2 a 5 (modos certos) e 2 a 3 (modos errados), com `down -v` entre rodadas; a rodada 1 é warmup. O req/s divide as requisições pela duração nominal do cenário (30 s e 20 s). Os percentis incluem as respostas com erro, que são rápidas.

| Modo | Espera: req/s com sucesso (mín–máx) | Espera: p50 | Espera: p95 | Espera: p99 (mín–máx) | Fan-out: req/s | Fan-out: p50 / p95 / p99 | Cotações incompletas | Erros HTTP | Pico de memória |
|---|---|---|---|---|---|---|---|---|---|
| Spring Boot 4, virtual threads | 4.657 (4.560–4.725) | 205 ms | 236 ms | 321 (272–362) ms | 948 (941–957) | 210 / 227 / 250 ms | 0 | 0 | 817 MiB |
| Spring Boot 4, 200 threads (o padrão) | 1.009 (1.008–1.010) | 1.021 ms | 1.169 ms | 1.190 (1.153–1.227) ms | 972 (970–973) | 203 / 211 / 396 ms | 0 | 0 | 501 MiB |
| ASP.NET Core 10, async | 4.840 (4.236–4.874) | 204 ms | 219 ms | 234 (232–971) ms | 976 (970–980) | 205 / 214 / 236 ms | 0 | 0 | 154 MiB |
| ASP.NET Core 10, bloqueante | 855 (830–880) | 1.006 ms | 2.322 ms | 4.563 (4.488–4.638) ms | 430 (430–430) | 463 / 493 / 780 ms | 22 | 0 | 258 MiB |

**A fila do driver .NET:** por padrão, o driver aceita 5 vezes o pool (500) esperando uma conexão e recusa o excedente com `MongoWaitQueueFullException` (conferido no log do modo `async`). O driver Java não recusou. O repo .NET passou a usar fila de 10.000, com o mesmo pool de 100. Antes e depois, pela mesma regra de mediana:

| Modo ASP.NET Core | Fila do driver | Espera: req/s com sucesso | Espera: p95 | Espera: p99 | Erros HTTP |
|---|---|---|---|---|---|
| async | 500 (padrão) | 4.706 | 217 ms | 244 ms | 3.922 |
| async | 10.000 | 4.840 | 219 ms | 234 ms | 0 |
| bloqueante | 500 (padrão) | 576 | 1.603 ms | 3.257 ms | 36.973 |
| bloqueante | 10.000 | 855 | 2.322 ms | 4.563 ms | 0 |

Rodada fria (logo após `down -v`) e quente (a seguinte, no mesmo container):

| Modo | Rodada | Espera: req/s com sucesso | Espera: p95 | Espera: p99 | Fan-out: req/s | Fan-out: p95 | Erros HTTP |
|---|---|---|---|---|---|---|---|
| Spring Boot 4, virtual threads | fria | 4.726 | 225 ms | 352 ms | 966 | 222 ms | 0 |
| Spring Boot 4, virtual threads | quente | 4.872 | 217 ms | 234 ms | 970 | 215 ms | 0 |
| Spring Boot 4, 200 threads (o padrão) | fria | 1.013 | 1.130 ms | 1.219 ms | 970 | 215 ms | 0 |
| Spring Boot 4, 200 threads (o padrão) | quente | 1.013 | 1.199 ms | 1.214 ms | 980 | 214 ms | 0 |
| ASP.NET Core 10, async | fria | 4.803 | 221 ms | 236 ms | 967 | 218 ms | 0 |
| ASP.NET Core 10, async | quente | 4.872 | 216 ms | 228 ms | 983 | 213 ms | 0 |
| ASP.NET Core 10, bloqueante | fria | 795 | 2.785 ms | 5.158 ms | 433 | 486 ms | 0 |
| ASP.NET Core 10, bloqueante | quente | 1.140 | 1.138 ms | 1.154 ms | 440 | 474 ms | 0 |

---

## 17. Estrutura de pastas

```text
lkd-concorrencia-8-java/
├── pom.xml
├── src/main/java/br/com/leaosomogyi/lkd/concorrencia/
│   ├── concurrency/    # SimulatedLatency, SupplierFanOut, MdcPropagation, WaitInterruptedException
│   ├── config/         # ResilienceConfig, WebConfig, AppProperties, OpenApiConfig e a configuração do Mongo
│   ├── controller/     # ProductController, ConcurrencyController, HealthController
│   ├── domain/         # Product e as exceções que viram 400, 404 e 409
│   ├── dto/            # corpos de entrada e de saída
│   ├── gateway/        # SupplierGateway, StockGateway, LabelPrinter (os "serviços externos") e os contadores
│   ├── repository/     # ProductRepository (Spring Data, post #7)
│   ├── service/        # AvailabilityService, QuoteService, LabelService, ExportService, ProductService
│   ├── validation/     # BigDecimalDigitsValidator (post #6)
│   └── web/            # ExportLimitInterceptor, ApiExceptionHandler, ApiKeyInterceptor, CorrelationIdFilter
├── src/main/resources/application.yml
├── src/test/java/...
├── scripts/smoke.sh    # contrato HTTP (idêntico ao do repo .NET)
├── perf/
│   ├── load.js         # script k6 (idêntico ao do repo .NET)
│   └── results/
├── Dockerfile          # multi-stage, G1 fixo
├── docker-compose.yml  # mongo:8 + app (8081) + k6 (profile "perf")
└── .github/workflows/ci.yml   # mvn verify, smoke no Docker, cliente que desiste e o modo errado
```

---

## 18. Licença

Distribuído sob a licença **MIT**. Veja [`LICENSE`](LICENSE).

Feito por **Leão Somogyi** ([@LeaoSomogyi](https://github.com/LeaoSomogyi)) como parte da série *ASP.NET Core vs Spring Boot*.

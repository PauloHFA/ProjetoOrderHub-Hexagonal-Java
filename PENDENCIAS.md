# 📋 Pendências e Próximos Passos — Order Hub (Arquitetura Hexagonal)

> Rastreabilidade técnica do sistema **Order Hub** (Implementação de referência em Java 21, Spring Boot 3.3.4, Ports & Adapters e ArchUnit).

---

## ✅ 1. O que já está Concluído e Validado

- **Núcleo de Domínio 100% Puro (DDD Tático):**
  - Agregado raiz `Pedido` com encapsulamento de invariantes de precificação, quantidades e itens únicos por SKU.
  - Máquina de estados finita explícita (`CRIADO -> RESERVADO -> PAGO -> CONCLUÍDO` e `CANCELADO`).
  - *Value Objects* imutáveis com validação em tempo de construção (`Dinheiro`, `Quantidade`, `Email`, `Instante` e IDs tipados).
  - Eventos de domínio ricos (`PedidoCriado`, `EstoqueReservado`, `PagamentoConfirmado`, `PedidoCancelado`).
- **Camada de Aplicação & Orquestração (Portas de Entrada e Saída):**
  - 7 Casos de uso orquestrando o fluxo via DTOs tipados (`Command` / `Result`): `CriarPedido`, `ReservarEstoque`, `ConfirmarPagamento`, `CancelarPedido`, `ConsultarPedido`, `ListarPedidosDoCliente`, `ProcessarWebhookDePagamento`.
  - Padrão funcional `Result<T, E>` baseado em *sealed interfaces* nativas do Java 21 eliminando o uso de exceções para fluxo de controle.
  - Fronteira transacional desacoplada via porta `UnitOfWork`.
- **Adaptadores Primários e Secundários:**
  - Adaptador REST (`PedidoController`, `WebhookPagamentoController`) com OpenAPI/Swagger (`/docs`) e validação de payload.
  - Adaptador CLI (`OrderHubCli`) demonstrando intercambialidade total sobre as mesmas portas sem tocar no domínio.
  - Anti-Corruption Layer (ACL) para Gateway de Pagamento (`GatewayDePagamentoACL`) convertendo contratos externos e isolando idempotência.
  - Transactional Outbox Relay (`OutboxRelay`) para publicação assíncrona de eventos em broker.
  - Simulador de notificações por e-mail (`EmailNotificador`).
- **Esquema Relacional PostgreSQL (Flyway):**
  - Migration inicial `V1__create_initial_schema.sql` mapeando as 7 tabelas do sistema (`pedidos`, `pedido_itens`, `eventos_dominio`, `chaves_idempotencia`, `reservas_estoque`, `pagamentos`, `webhooks_pagamento`).
- **Governança Automatizada & Testes:**
  - Fitness functions com **ArchUnit 1.3** (`ArchitectureFitnessTest`) validando estaticamente a Regra da Dependência.
  - Suíte de **53 testes automatizados** (unitários, adaptadores, contratos e E2E) passando com 100% de sucesso.

---

## 🚀 2. Melhorias Futuras (Backlog de Engenharia)

- [ ] **Adaptador Secundário de Persistência JDBC (`PedidoRepositoryJdbc`):**
  - Implementar adaptador concreto de saída utilizando `NamedParameterJdbcTemplate` e Spring JDBC sobre as tabelas da migration `V1`, com seleção de profile (`inmemory` vs `postgres`).
- [ ] **Testes de Integração com Testcontainers:**
  - Adicionar teste de integração empacotado com Testcontainers (`PostgreSQLContainer`) para validar queries SQL reais e rollback transacional via JDBC.
- [ ] **Broker de Mensageria Real (RabbitMQ / Kafka):**
  - Implementar driver AMQP concreto para a porta `OutboxRelay.MessageBroker` e consumidor de eventos com deduplicação atômica.
- [ ] **Integração Real de Gateway de Pagamento (Stripe / Mercado Pago SDK):**
  - Conectar cliente HTTP real ao `ProvedorPagamentoExterno` na camada ACL com validação de webhook HMAC.

---

## 🛠️ 3. Dependências Externas (Infraestrutura / Terceiros)

- [ ] **Instância PostgreSQL 16:**
  - Disponibilizar banco de dados para habilitar `SPRING_FLYWAY_ENABLED=true` e executar as migrations em ambiente persistente.
- [ ] **Servidor RabbitMQ / Redis:**
  - Subir broker de mensagens para publicação contínua dos eventos da tabela `eventos_dominio`.
- [ ] **Credenciais de Gateway de Pagamento e SMTP:**
  - Chaves de API (`API_KEY_PAGAMENTO`, `WEBHOOK_SECRET`) e credenciais de servidor de e-mail para envio de notificações em produção.

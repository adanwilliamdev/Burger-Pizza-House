# Burger & Pizza House

[![CI](https://img.shields.io/github/actions/workflow/status/adanwilliamdev/Burger-Pizza-House/ci.yml?label=CI&logo=github)](https://github.com/adanwilliamdev/Burger-Pizza-House/actions/workflows/ci.yml)
![Java 21](https://img.shields.io/badge/Java-21-orange?logo=openjdk)
![Spring Boot 4.1](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F?logo=springboot)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql)
![Redis 7](https://img.shields.io/badge/Redis-7-DC382D?logo=redis)
![Licença MIT](https://img.shields.io/badge/License-MIT-blue)

ERP para hamburguerias e pizzarias: pedidos, cozinha, estoque, compras, financeiro e relatórios em uma única aplicação web, com API REST.

## Sumário

- [Funcionalidades](#funcionalidades)
- [Telas](#telas)
- [Tecnologias](#tecnologias)
- [Como executar](#como-executar)
- [Produção](#produção)
- [Testes](#testes)
- [API REST](#api-rest)
- [Arquitetura](#arquitetura)

## Funcionalidades

| Módulo | Recursos |
|---|---|
| Pedidos | Entrega, retirada ou mesa; carrinho com htmx; pizzas com até quatro sabores; descontos, cupons e taxa de entrega; cancelamento com estorno |
| Cozinha | Painel com novos, em preparo e prontos; tempo de espera e alerta de atraso; atualização a cada 15 segundos |
| Catálogo e estoque | Produtos com receitas; baixa automática; estoque mínimo; livro-razão de movimentações |
| Clientes | Cadastro automático pelo telefone; histórico, total gasto e ticket médio |
| Compras | Fornecedores; entrada no estoque com custo médio ponderado; geração de conta a pagar |
| Financeiro | Pagamentos, fechamento de caixa, contas a pagar, resultado gerencial e fluxo de caixa |
| Relatórios | Vendas por categoria, pagamento, tipo, dia e hora; margem, curva ABC e exportação CSV |
| Cupons | Percentual ou fixo, pedido mínimo, validade e limite de usos consumido de forma atômica |

### Perfis de acesso

| Ação | Operador | Gerente | Admin |
|---|:---:|:---:|:---:|
| Pedidos, cozinha e dashboard | ✔ | ✔ | ✔ |
| Cadastrar e consultar clientes | ✔ | ✔ | ✔ |
| Editar ou excluir clientes | — | ✔ | ✔ |
| Caixa, compras, fornecedores, cupons, financeiro e relatórios | — | ✔ | ✔ |
| Alterar produtos, ingredientes e estoque | — | — | ✔ |
| Gerenciar usuários | — | — | ✔ |
| Desconto manual sem aprovação (padrão) | até 10% | até 100% | até 100% |
| Cancelar pedido pago ou em preparo | com aprovação | ✔ | ✔ |

A aprovação é feita com e-mail e senha de um gerente ou admin no próprio pedido (na API, campo `approval`). Os limites vêm de `DISCOUNT_OPERATOR_MAX_PERCENT` e `DISCOUNT_MANAGER_MAX_PERCENT`.

## Telas

> As imagens abaixo são de uma versão anterior da interface: o menu atual tem mais módulos.

| Login | Dashboard |
|---|---|
| ![Tela de login](docs/screenshots/login.png) | ![Dashboard](docs/screenshots/dashboard.png) |

| Pedidos | Novo pedido |
|---|---|
| ![Lista de pedidos](docs/screenshots/pedidos.png) | ![Novo pedido no desktop](docs/screenshots/novo-pedido.png) |

<p align="center">
  <img src="docs/screenshots/novo-pedido-tablet.png" alt="Novo pedido no tablet" width="62%">
  <img src="docs/screenshots/novo-pedido-celular.png" alt="Novo pedido no celular" width="26%">
</p>

<!-- Depois de rodar o workflow "Screenshots", remova este comentário e o aviso acima.

| Cozinha | Clientes |
|---|---|
| ![Cozinha](docs/screenshots/cozinha.png) | ![Clientes](docs/screenshots/clientes.png) |

| Produtos | Ingredientes |
|---|---|
| ![Produtos](docs/screenshots/produtos.png) | ![Ingredientes](docs/screenshots/ingredientes.png) |

| Caixa | Financeiro |
|---|---|
| ![Caixa](docs/screenshots/caixa.png) | ![Financeiro](docs/screenshots/financeiro.png) |

![Relatórios](docs/screenshots/relatorios.png)
-->

## Tecnologias

| Camada | Tecnologias |
|---|---|
| Backend | Java 21, Spring Boot 4.1, Spring Security, Spring Data JPA |
| Interface | Thymeleaf, htmx, CSS e JavaScript |
| Dados | PostgreSQL 16, Flyway, Redis 7 |
| API | Spring MVC, JWT, springdoc-openapi |
| Qualidade | JUnit 5, Mockito, MockMvc, JaCoCo |
| Infraestrutura | Docker Compose, GitHub Actions |

## Como executar

Requisitos: Docker com Docker Compose. Para rodar fora do contêiner, também Java 21 e Maven 3.9+.

```bash
git clone https://github.com/adanwilliamdev/Burger-Pizza-House.git
cd Burger-Pizza-House
docker compose up --build
```

| Serviço | Endereço |
|---|---|
| Aplicação | http://localhost:8080 |
| Swagger UI (somente admin) | http://localhost:8080/docs |
| Health / readiness | http://localhost:8080/api/health e `/api/health/ready` |

Acesso inicial, apenas para desenvolvimento: `admin@burgerpizzahouse.com` / `admin123`.

Execução local com Maven:

```bash
docker compose up -d postgres redis
mvn spring-boot:run
```

As migrações e os dados iniciais são aplicados na inicialização. As variáveis disponíveis estão em [`.env.example`](.env.example).

## Produção

```bash
cp .env.prod.example .env.prod   # preencha POSTGRES_PASSWORD, REDIS_PASSWORD, JWT_SECRET_KEY e SEED_ADMIN_PASSWORD
openssl rand -hex 32             # gera a chave JWT
docker compose --env-file .env.prod -f docker-compose.prod.yml up -d --build
```

Use um proxy reverso para HTTPS. Em `production`, o Swagger vem desabilitado e a aplicação recusa chave JWT ou senha inicial inseguras.

### Backup

O serviço `backup` grava um dump ao subir e depois um por dia em `./backups` (`BACKUP_DIR`), mantendo 14 dias (`BACKUP_KEEP_DAYS`).

```bash
DC="docker compose --env-file .env.prod -f docker-compose.prod.yml"
$DC logs backup                                  # conferir se está rodando
$DC exec backup sh /scripts/backup.sh            # backup manual (faça antes de atualizar)

# restaurar (substitui o banco inteiro)
$DC stop app
$DC exec backup sh /scripts/restore.sh /backups/bph-AAAAMMDD-HHMMSS.dump
$DC start app
```

Copie os backups para outra máquina, restrinja o acesso (contêm dados de clientes) e teste a restauração periodicamente.

## Testes

```bash
mvn test                               # unitários
docker compose up -d postgres redis
mvn verify                             # unitários, integração e cobertura
```

Os testes de integração cobrem concorrência de pedidos, estoque, autenticação, autorização e CSRF. O relatório de cobertura fica em `target/site/jacoco/index.html`.

## API REST

Autenticação por `Authorization: Bearer <access_token>`. A documentação completa está em `/docs`.

| Recurso | Endpoints |
|---|---|
| Autenticação | `POST /api/auth/login`, `/refresh`, `/logout`; `GET /api/auth/me`; `PUT /api/auth/me/password` |
| Pedidos | `GET/POST /api/orders`; `GET /api/orders/{id}`; `POST /api/orders/{id}/status` e `/payment`; `GET /api/orders/{id}/refund` |
| Caixa e painel | `GET /api/orders/cash-closing?date=AAAA-MM-DD`; `GET /api/dashboard?days=7` |
| Catálogo | `/api/products`, `/api/ingredients`; `POST /api/ingredients/{id}/stock` |
| Clientes | `/api/customers`, `/api/customers/{id}`, `/api/customers/by-phone?phone=` |
| Cupons | `/api/coupons`; `GET /api/coupons/validate?code=&subtotal=` |
| Gestão | `GET /api/reports/sales?start_date=&end_date=`; `GET /api/finance/summary?month=AAAA-MM` |
| Usuários (admin) | `GET/POST /api/users`; `PUT /api/users/{id}/active` e `/password` |

`POST /api/orders` aceita o campo opcional `coupon_code`.

## Arquitetura

Aplicação Spring Boot única (interface web e API) sobre PostgreSQL, com Redis para cache, blacklist de tokens e controle de tentativas de login. A indisponibilidade do Redis não impede vendas.

```mermaid
sequenceDiagram
    participant C as Cliente
    participant S as OrderService
    participant DB as PostgreSQL

    C->>S: Criar pedido
    S->>DB: Buscar produtos e receitas
    S->>DB: Travar ingredientes (SELECT FOR UPDATE)
    alt Estoque insuficiente
        S-->>C: 409 Conflict
    else Estoque disponível
        S->>DB: Numerar, gravar pedido, baixar estoque e auditar
        S-->>C: 201 Created
    end
```

Principais decisões:

- **Consistência:** pedido, estoque e auditoria em uma transação; ingredientes travados em ordem de id; `CHECK (current_stock >= 0)`.
- **Numeração:** advisory lock e índice único.
- **Valores:** `BigDecimal` e `NUMERIC`.
- **Segurança:** access token de 15 minutos com rotação de refresh token, CSRF na interface web, bloqueio contra força bruta e cabeçalhos CSP e HSTS.

```text
src/main/java/com/burgerpizzahouse/   api, web, service, repository, domain, dto, security, config
src/main/resources/                   db/migration, templates, static
docs/screenshots/                     imagens e script de captura
```

## Licença

Distribuído sob a licença [MIT](LICENSE).

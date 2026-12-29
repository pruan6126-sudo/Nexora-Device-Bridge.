# Arquitetura inicial

## Visão geral

O Nexora Device Bridge será dividido em dois componentes:

1. **Android (Kotlin + Jetpack Compose):** coleta e exibe informações locais do aparelho.
2. **Servidor cloud (Node.js + TypeScript):** ponto de entrada futuro para sincronização e notificações.

## Versão 0.1

- Inicialização manual.
- Leitura local de bateria, armazenamento e modelo/versão do Android.
- Sem controle remoto.
- Sem coleta ou envio de dados para a nuvem.
- API com endpoint de saúde `GET /health`.

## Próximas etapas planejadas

- Definir autenticação e associação segura entre dispositivo e conta.
- Implementar comunicação HTTPS entre app e API.
- Avaliar Firebase Cloud Messaging para notificações.
- Persistência com PostgreSQL após definição do modelo de dados.
- Exigir confirmação no aparelho para cada ação de controle futura.

## Princípios

- Permissões mínimas.
- Transparência sobre dados coletados.
- Segredos apenas em variáveis de ambiente.
- Nenhuma ação remota sem confirmação explícita no dispositivo.

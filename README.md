# Nexora Device Bridge

Aplicativo Android para monitoramento do dispositivo, com uma base preparada para comunicação segura com um servidor na nuvem.

## Estado do projeto

**Versão inicial: 0.1.0 — estrutura base**

- Aplicativo Android em Kotlin + Jetpack Compose.
- Interface minimalista escura, com destaque roxo.
- Idioma: português brasileiro.
- Inicialização manual pelo usuário.
- Monitoramento local de bateria, armazenamento e informações básicas do dispositivo.
- Estrutura inicial de API em Node.js + TypeScript.
- A conexão com a nuvem está preparada arquiteturalmente, mas ainda não está ativada nesta versão.

> Esta versão não oferece controle remoto do aparelho. Qualquer futura ação de controle deverá exigir confirmação individual e explícita no dispositivo.

## Estrutura

```
.
├── android/                 # Aplicativo Android
│   ├── app/
│   ├── build.gradle.kts
│   └── settings.gradle.kts
├── server/                  # API cloud (Node.js + TypeScript)
├── docs/                    # Documentação técnica
└── .gitignore
```

## Requisitos

- Android Studio recente
- JDK 17
- Android SDK 35
- Node.js 20+ (para a API)

## Desenvolvimento Android

Abra a pasta `android/` no Android Studio e aguarde a sincronização do Gradle.

## Desenvolvimento do servidor

Na pasta `server/`:

```bash
npm install
npm run dev
```

A API inicial disponibiliza `GET /health`.

## Segurança e privacidade

- Nenhuma senha, chave privada ou token deve ser versionado.
- O arquivo `.env.example` contém apenas nomes de variáveis de ambiente.
- O app não inicia automaticamente: o usuário abre o aplicativo manualmente.
- Permissões e futuras ações sensíveis devem ser explicadas e confirmadas pelo usuário.

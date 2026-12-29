# Nexora Device Bridge

Aplicativo Android que transforma o próprio celular em um servidor de monitoramento acessível somente pela rede Wi-Fi local.

## Estado do projeto

**Versão 0.2.0 — servidor local inicial**

- Aplicativo Android em Kotlin + Jetpack Compose.
- Interface minimalista escura, com destaque roxo.
- Idioma: português brasileiro.
- Inicialização manual do servidor pelo usuário.
- Servidor HTTP executado no próprio Android, na porta 8765.
- Endpoint público de verificação: `GET /health`.
- Endpoint protegido de informações do aparelho: `GET /v1/device`.
- Chave aleatória de acesso criada localmente no primeiro início.
- Notificação persistente enquanto o servidor estiver ativo.
- Sem hospedagem externa, conta cloud ou envio de dados para a internet.

## Como funciona

1. Instale e abra o aplicativo no celular que atuará como servidor.
2. Conecte esse celular e o dispositivo cliente à mesma rede Wi-Fi.
3. Toque em **Iniciar servidor**.
4. Consulte o endereço IP e a chave de acesso mostrados no aplicativo.
5. O cliente pode consultar `/health` para verificar a disponibilidade.
6. Para obter informações do dispositivo, faça uma requisição a `/v1/device` com o cabeçalho:

```http
Authorization: Bearer SUA_CHAVE_DE_ACESSO
```

A resposta contém modelo do aparelho, versão do Android, bateria e armazenamento.

## Segurança e limitações

- O servidor só deve ser usado em uma rede Wi-Fi confiável.
- A versão inicial usa HTTP na rede local; o tráfego não é criptografado. A chave pode ser observada por alguém capaz de monitorar essa rede.
- Não compartilhe a chave de acesso com pessoas ou dispositivos desconhecidos.
- O endpoint `/health` não revela informações pessoais; `/v1/device` exige a chave.
- O servidor não fica ativo após reinicialização: é necessário iniciá-lo manualmente.
- O Android ou o fabricante podem limitar a atividade em segundo plano para economizar bateria.
- Nenhum controle remoto do aparelho está implementado.

## Desenvolvimento

Abra a pasta `android/` no Android Studio e aguarde a sincronização do Gradle. O GitHub Actions compila o APK de depuração automaticamente quando os arquivos Android são alterados na branch `main`.

## Próximas etapas

- Melhorar a segurança da conexão local.
- Criar o cliente/painel que consome a API.
- Adicionar descoberta do servidor na rede local.
- Implementar histórico e notificações locais.
- Exigir confirmação individual no aparelho para qualquer futura ação sensível.

# Arquitetura do Nexora Device Bridge

## Visão geral

O celular Android hospeda o servidor. Não há serviço cloud ou hospedagem externa nesta arquitetura.

- **Android (Kotlin + Jetpack Compose):** interface, monitoramento local e servidor HTTP.
- **NanoHTTPD:** servidor HTTP embarcado, escutando na porta 8765.
- **Rede Wi-Fi local:** transporte entre o aparelho servidor e os clientes conectados à mesma rede.

## Versão 0.2

- Inicialização manual por botão.
- Serviço em primeiro plano com notificação persistente enquanto o servidor está ativo.
- Endpoint `GET /health` para verificar disponibilidade.
- Endpoint `GET /v1/device` protegido por chave aleatória Bearer.
- Informações disponibilizadas: modelo, versão do Android, bateria e armazenamento.
- Nenhuma conexão com servidor externo.
- Nenhum controle remoto.

## Segurança

- A chave de acesso é criada localmente e armazenada nas preferências privadas do aplicativo.
- O endpoint de dados exige o cabeçalho `Authorization: Bearer <chave>`.
- O servidor deve ser utilizado apenas em redes Wi-Fi confiáveis.
- A comunicação atual usa HTTP sem criptografia. Portanto, a chave e os dados podem ser observados por alguém que consiga monitorar o tráfego da rede local.
- Não implementar comandos de controle remoto sem desenho de autorização, confirmação explícita e proteção contra repetição.

## Próximas etapas

1. Implementar um cliente/painel que consulte a API.
2. Melhorar a segurança do transporte local.
3. Adicionar descoberta do servidor na rede Wi-Fi.
4. Avaliar sincronização e histórico local.
5. Adicionar notificações configuráveis sem manter tarefas desnecessárias em execução.

# Nexora — arquitetura de controle remoto por IA

## Objetivo

Transformar o Nexora Device Bridge em uma ponte segura entre assistentes de IA externos e o Android do usuário. O modelo de IA executa o raciocínio; o Moto G54 mantém o agente executor local e aplica as permissões do Android.

Esta documentação define a arquitetura-alvo. **Não significa que a integração com o ChatGPT já esteja conectada ou que o controle remoto esteja implementado.**

## Arquitetura-alvo

```
ChatGPT / outros clientes compatíveis
              |
       MCP remoto (HTTPS)
              |
  túnel seguro / relay autenticado
              |
       Nexora no Android
              |
  adaptadores de capacidades Android
              |
  AccessibilityService / intents /
  MediaProjection / APIs Android
```

O Android inicia a conexão de saída com o serviço de túnel/relay. Não abrir portas do roteador nem expor diretamente o servidor HTTP atual. O servidor local NanoHTTPD da versão 0.2 não deve ser tratado como endpoint público.

## Componentes

1. **Android Agent** — serviço iniciado manualmente, estado visível em notificação persistente e mecanismo de desligamento imediato.
2. **Capability Registry** — lista de ferramentas disponíveis, cada uma com escopo e nível de risco explícitos.
3. **Permission Broker** — permissões individuais, revogação global e confirmação no aparelho para ações sensíveis.
4. **MCP Gateway** — servidor MCP remoto com transporte HTTPS/Streamable HTTP, autenticação por cliente e validação de origem/identidade.
5. **Secure Tunnel** — conexão de saída autenticada entre o Android e o gateway, sem portas de entrada abertas no roteador.
6. **Audit Log** — registro local de solicitante, ferramenta, horário, decisão de autorização e resultado, sem armazenar conteúdo desnecessário.

## Ferramentas planejadas

### Leitura
- status do serviço e conectividade;
- bateria e estado de carregamento;
- armazenamento disponível;
- modelo e versão do Android;
- lista limitada de aplicativos instalados, somente se o usuário habilitar.

### Ações de baixo risco
- abrir aplicativo explicitamente selecionado;
- consultar estado de uma atividade permitida;
- navegar em telas por meio de AccessibilityService, somente após ativação explícita pelo usuário.

### Ações de maior risco
- enviar mensagens, publicar conteúdo, excluir/alterar arquivos, compras, pagamentos, autenticação, alterações de segurança e operações equivalentes: bloqueadas por padrão ou exigem confirmação clara e contextual no próprio aparelho. Nunca executar transações financeiras ou ações irreversíveis silenciosamente.

## Limites reais do Android

- AccessibilityService exige habilitação manual nas configurações de Acessibilidade e deve ser usado apenas para a função declarada e consentida.
- MediaProjection exige consentimento do usuário para cada sessão de captura; não presumir captura invisível ou permanente.
- O Android restringe controle de outras aplicações e configurações protegidas. Não prometer controle irrestrito, root ou bypass de proteções.
- Ações que o Android não expõe por APIs públicas e autorizadas não serão implementadas por meios de evasão.

## Segurança obrigatória

- Nunca expor NanoHTTPD/porta 8765 diretamente à internet.
- TLS no trecho remoto e autenticação forte por cliente.
- Tokens curtos, rotacionáveis e revogáveis; nenhum segredo embutido no APK ou commit.
- Pareamento explícito de cada cliente/IA e permissões por ferramenta.
- Confirmação local para ações sensíveis; opção de negar e revogar tudo.
- Proteção contra replay, rate limiting e validação estrita dos parâmetros.
- Lista de ferramentas allowlist; nunca oferecer shell genérico, execução arbitrária de código ou acesso irrestrito a arquivos.
- Indicador persistente quando controle/captura estiver ativo.

## Compatibilidade com ChatGPT

O ChatGPT conecta a servidores MCP remotos via HTTPS e a servidores privados por Secure MCP Tunnel, quando o recurso está disponível para a conta/workspace. A configuração de apps MCP personalizados no ChatGPT tem requisitos de plano, workspace e interface; validar a disponibilidade real antes de prometer conexão nesta conversa. Para a integração direta com uma conversa do ChatGPT, o servidor precisa ser adicionado como app/conector MCP compatível e habilitado nessa conversa.

Referências oficiais:
- https://help.openai.com/en/articles/12584461-connecting-custom-mcp-servers-in-chatgpt
- https://developers.openai.com/api/docs/guides/custom-mcp-server
- https://developers.openai.com/api/docs/guides/tools-connectors-mcp

## Estratégia de implementação

1. Manter a versão 0.2 funcional e criar uma branch de desenvolvimento para a nova arquitetura.
2. Separar o servidor local atual do agente executor e da camada MCP.
3. Implementar primeiro pareamento, identidade dos clientes, permissões e revogação.
4. Implementar ferramentas somente de leitura e testar o túnel.
5. Implementar AccessibilityService com ativação manual, indicador visível e escopos limitados.
6. Adicionar captura de tela com consentimento Android e tratamento seguro dos quadros.
7. Adicionar ações progressivamente, cada uma com testes, autorização e confirmação adequados.
8. Testar integração MCP com ChatGPT e com pelo menos um cliente MCP independente.

## Estado atual

A versão 0.2 possui servidor HTTP local, endpoints `/health` e `/v1/device`, chave Bearer local e serviço em primeiro plano. Ainda não possui MCP, túnel, OAuth, AccessibilityService, MediaProjection nem controle remoto. Esta arquitetura é um plano de evolução, não uma descrição de funcionalidades já entregues.

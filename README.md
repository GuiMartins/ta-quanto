# Tá Quanto?

App Android que compara preços dos encartes de cinco mercados: Guanabara, Dom Atacadista, Serra Azul, Rede Economia e Armazém do Grão.

- `servidor/`: roda em casa, busca os encartes duas vezes por dia, lê os preços e entrega para o app.
- `android/`: o app. Guarda uma cópia das ofertas e busca nela, então funciona sem internet dentro do mercado.

## De onde vêm os preços

| Mercado | Fonte | Usa IA |
|---|---|---|
| Guanabara | Lista de produtos do site oficial | Não |
| Dom Atacadista | Encarte da loja (imagens) e ofertas do clube Meu Dom | Só no encarte |
| Rede Economia | PDF do encarte no site oficial | Sim |
| Armazém do Grão | Página de ofertas da loja online | Não |
| Serra Azul | Encarte que chega pelo WhatsApp | Sim |

Cada página de encarte é lida pela IA uma vez só. Repetir a busca do mesmo encarte não gasta cota.

A leitura pode usar a sua assinatura do Claude, sem cobrança por uso: o servidor roda o Claude Code oficial com um token seu, e isso conta no limite do seu plano. Se o limite acabar, ele passa para o Gemini, se houver chave.

A chave grátis do Gemini permitia 20 leituras por dia em dezembro de 2026. Um encarte novo do Dom tem umas 13 páginas, então cabe, mas com pouca folga. Se a cota acabar, as páginas que faltam são lidas nas próximas coletas.

## Instalar

### 1. GitHub

1. Crie um repositório chamado `ta-quanto` e envie esta pasta para a branch `main`.
2. Na aba **Actions**, espere os dois fluxos terminarem: **App Android** e **Servidor**.
3. Em **Packages > ta-quanto-servidor > Package settings**, deixe o pacote público, para o ZimaOS conseguir baixar.

### 2. Servidor no ZimaOS

1. Escolha quem lê os encartes. Com assinatura do Claude, rode `claude setup-token` no computador e copie o token, que vale um ano. Para o Gemini grátis, crie uma chave em <https://aistudio.google.com/apikey>. Dá para usar os dois.
2. No `docker-compose.yml`, preencha o token ou a chave e, se precisar, troque `DOM_LOJA` e o nome do usuário na linha `image`.
3. No ZimaOS, use a instalação personalizada e importe o arquivo.
4. Abra `http://IP-DO-SERVIDOR:8077`. A tabela mostra o andamento de cada mercado.

Não envie para o GitHub o `docker-compose.yml` com o token ou a chave preenchidos.

Se você preencher `API_TOKEN`, a tabela no navegador deixa de abrir, mas o app continua funcionando com o código.

### 3. App

1. No celular, abra **Releases** no repositório e baixe `ta-quanto.apk`.
2. Em **Ajustes**, digite o IP do servidor e toque em **Conectar**.

## Usar encartes do WhatsApp

### Sozinho (Serra Azul e Armazém do Grão)

1. Entre uma vez nas ofertas do mercado no WhatsApp: a [comunidade do Serra Azul](https://linktr.ee/SerraAzulComunidades) da sua cidade e o "Receba Ofertas pelo WhatsApp" do [Armazém do Grão](https://linktr.ee/armazem_do_grao).
2. No WhatsApp, deixe ligados o download automático de fotos e a opção de mostrar mídia na galeria.
3. No app, em **Ajustes**, ligue **Enviar sozinho** e permita o acesso a todas as fotos.

De hora em hora o celular lê o texto das imagens novas do WhatsApp e manda ao servidor só as que têm o nome do mercado, a palavra oferta e pelo menos três preços. As outras não saem do celular. Se o servidor estiver fora de alcance, o app tenta de novo na próxima rodada. PDF e vídeo não entram: compartilhe à mão.

### À mão

Abra a imagem ou o PDF, toque em **Compartilhar**, escolha **Tá Quanto?** e diga de qual mercado é. Dá para mandar várias páginas de uma vez. Serve para qualquer mercado, inclusive quando um site sair do ar.

## Limites

- Só aparecem produtos que estão nas ofertas publicadas, não o estoque inteiro do mercado.
- A IA pode ler um preço errado. Confira na loja.
- O Armazém do Grão mostra 20 ofertas por vez, então a coleta passa por departamento e pega uma parte delas. Os preços são da loja online.
- Se um mercado mudar o site, a coleta dele para e o app mostra o motivo. Os outros continuam.

## Configuração do servidor

| Variável | Padrão | Para quê |
|---|---|---|
| `CLAUDE_CODE_OAUTH_TOKEN` | | Token da assinatura do Claude. É a primeira opção |
| `GEMINI_API_KEY` | | Chave do Gemini. Segunda opção |
| `ANTHROPIC_API_KEY` | | Chave da API do Claude, cobrada por uso. Última opção |
| `GEMINI_MODELO` | `gemini-3.8-flash` | Modelo do Gemini |
| `CLAUDE_MODELO` | `claude-sonnet-5-6` | Modelo do Claude |
| `DOM_LOJA` | `teresopolis` | Loja do Dom |
| `HORARIOS` | `06:30,13:00` | Horários da busca |
| `API_TOKEN` | | Código de acesso exigido do app |

Use o servidor só na rede de casa ou por VPN. Não abra a porta 8077 no roteador.

## Assinatura do APK

O Android só atualiza um app por cima do outro se a chave de assinatura for a mesma. A chave não fica no repositório: o workflow lê os segredos `CHAVE_BASE64` (o arquivo `.p12` em base64), `CHAVE_SENHA` e `CHAVE_NOME`. Guarde uma cópia da chave em lugar seguro, porque o GitHub não devolve segredos.

Sem a variável `CHAVE_ARQUIVO`, o build local usa a chave de testes da máquina.

## Desenvolver

```bash
cd servidor && pip install -r requirements-dev.txt && playwright install chromium && python -m pytest
cd android && ./gradlew testDebugUnitTest assembleDebug
```

Fonte Barlow sob a licença SIL OFL 1.1 (`android/OFL-Barlow.txt`).

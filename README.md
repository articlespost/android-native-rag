# RAG Mobile Nativo no Android — Busca Semântica com ObjectBox, Embeddings e MVVM

Projeto de referência do artigo **"RAG Mobile Nativo: Buscas Semânticas e Contexto com Banco Vetorial e MVVM"**.

O repositório contém:

- um **app Android nativo** (Kotlin, Jetpack Compose, MVVM, Coroutines) que responde perguntas sobre desenvolvimento mobile com base numa documentação local, usando **RAG** (Retrieval-Augmented Generation);
- um **banco vetorial local** com **ObjectBox** (índice HNSW), guardando os trechos dos documentos e os seus vetores;
- **dois modos de embedding**, escolhidos na tela:
  - **No aparelho:** o modelo **EmbeddingGemma 300M** roda no celular via **MediaPipe Text Embedder**. Os textos não saem do aparelho para virar vetor;
  - **Gemini:** os vetores vêm do **`gemini-embedding-2`**, pelo proxy local;
- **busca híbrida:** busca vetorial + palavras-chave, combinadas com **Reciprocal Rank Fusion**, e um **limiar de relevância** calibrado para cada modelo;
- **respostas com citações** ([1], [2]...) e link da documentação oficial, geradas pelo **Gemini** em **streaming**;
- **fallback marcado:** quando nenhum trecho é relevante, o Gemini responde com o conhecimento geral dele, e a resposta aparece marcada como **"sem base nos documentos"**;
- um **proxy em Kotlin** (`server/`), só com o que vem no JDK, que guarda a chave da API fora do app;
- **46 testes** automatizados: 33 no app (incluindo o ObjectBox real, em memória) e 13 no proxy.

> ⚠️ Código de exemplo para estudo, sujeito a revisão antes de qualquer uso em produção.

> 📚 **O que a base local cobre.** Os documentos em `app/src/main/assets/knowledge/` são resumos escritos a partir da documentação oficial, cada um com o link da fonte: **Jetpack Compose**, **Kotlin para Android**, **Coroutines e Flow**, **arquitetura de apps Android**, **ciclo de vida no Android** e **Flutter**. Perguntas sobre esses temas são respondidas **com citação**. Perguntas sobre outros assuntos (por exemplo, "O que é Kubernetes?") recebem uma resposta do **conhecimento geral do Gemini**, marcada como **"sem base nos documentos"** e sem fontes. Para usar com os seus dados, troque os arquivos `.md` dessa pasta e recalibre os limiares (seção 9).

## 📰 Artigo

Este repositório acompanha o artigo **"RAG Mobile Nativo: Buscas Semânticas e Contexto com Banco Vetorial e MVVM"**, que explica a teoria e cada decisão do código:

- o que são embeddings e como funciona a busca vetorial no celular;
- a arquitetura: pergunta → busca local → pergunta + contexto → LLM;
- como manter a Main Thread livre com Coroutines (`Dispatchers.IO` e `Dispatchers.Default`);
- busca híbrida, limiar de relevância e citações;
- como fazer o mesmo no Flutter.

🔗 **Leia o artigo completo no LinkedIn:** [RAG Mobile Nativo: Buscas Semânticas e Contexto com Banco Vetorial e MVVM](https://www.linkedin.com/pulse/rag-mobile-nativo-buscas-sem%C3%A2nticas-e-contexto-com-banco-sim%C3%B5es-7tmne/)

---

## Sumário

1. Stack
2. Estrutura do projeto
3. Pré-requisitos
4. Configuração local
5. Rodar o app
6. Os dois modos de embedding
7. Gerar a chave e rodar o proxy
8. Testes
9. Resultados medidos (emulador)
10. Solução de problemas
11. Referências oficiais

---

## 🧱 Stack

| Componente | Versão / observação |
|---|---|
| Android Gradle Plugin / Gradle | 9.5.3 / 9.9.3 |
| Kotlin | 2.4.21 |
| UI | Jetpack Compose (BOM 2026.12.00), Material 3 |
| Arquitetura | MVVM: `ViewModel` + `StateFlow` (Lifecycle 2.11.1) |
| Concorrência | Kotlin Coroutines 1.11.0 |
| Banco vetorial | ObjectBox 5.4.2 (índice HNSW, distância de cosseno) |
| Embeddings no aparelho | MediaPipe Text Embedder 1.3.0 + EmbeddingGemma 300M (768 dimensões) |
| Embeddings online | `gemini-embedding-2` (768 dimensões), via proxy |
| Geração | `gemini-3.5-flash-lite`, via proxy, em streaming (SSE) |
| JSON | kotlinx.serialization 1.13.0 |
| Rede no app | `HttpURLConnection` (Android), sem biblioteca de rede |
| Proxy | Kotlin + `HttpServer` e `HttpClient` do JDK |
| `compileSdk` / `minSdk` | 37.2 / 28 |

## 🗂️ Estrutura do projeto

```text
rag_native_android/
├── app/
│   ├── objectbox-models/default.json         # IDs do esquema do ObjectBox (versionado)
│   └── src/main/
│       ├── assets/knowledge/                  # Documentação local em Markdown (com o link da fonte)
│       └── java/com/articlespost/ragnative/
│           ├── core/
│           │   ├── config/                    # URL do proxy e especificação do modelo
│           │   ├── coroutines/                # AppDispatchers (IO e Default injetáveis)
│           │   ├── database/                  # ObjectBoxStoreProvider (abre o banco fora da Main)
│           │   ├── di/                        # AppContainer (injeção manual)
│           │   ├── errors/                    # Exceções e FailureReason
│           │   ├── network/                   # HttpTransport (JSON e SSE) e SseDecoder
│           │   ├── result/                    # safeCall (Result sem engolir cancelamento)
│           │   └── text/                      # Normalização e palavras-chave
│           └── features/
│               ├── knowledge/                 # Ingestão, embeddings, índice vetorial e busca
│               │   ├── data/                  # entities, datasource, models, repositories, services
│               │   └── domain/                # TextChunker, HybridRanking, modelos
│               └── assistant/                 # Prompt, geração e tela
│                   ├── data/                  # datasource, repositories, services
│                   ├── domain/                # PromptBuilder, AnswerEvent
│                   └── presentation/          # ViewModel, estado e telas em Compose
└── server/                                    # Proxy do Gemini (Kotlin/JVM)
    └── src/main/kotlin/com/articlespost/ragproxy/
```

---

## 📋 Pré-requisitos

| Ferramenta | Versão / observação |
|---|---|
| **JDK** | 17 ou mais novo (o do Android Studio serve) |
| **Android SDK** | Plataforma **Android 37.2** instalada (o Compose 1.13 exige compilar com 37.1+) |
| **Aparelho** | Emulador x86_64 ou celular com Android 9 (API 28) ou mais novo |
| **Espaço** | ~200 MB livres no aparelho para o modelo do modo "No aparelho" |
| **Chave do Gemini** | Para o modo "Gemini" e para gerar as respostas (seção 7) |

Para instalar a plataforma 37.2 pela linha de comando:

```bash
sdkmanager "platforms;android-37.2"
```

Nas versões novas das ferramentas de linha de comando, o equivalente é `android sdk install platforms/android-37.2`.

---

## ⚙️ Configuração local

O app lê o endereço do proxy do `local.properties`, que fica fora do git:

```properties
sdk.dir=C\:/Users/seu-usuario/AppData/Local/Android/Sdk
rag.proxyUrl=http://10.0.2.2:8787
```

| Valor de `rag.proxyUrl` | Quando usar |
|---|---|
| `http://10.0.2.2:8787` (padrão, se omitido) | Emulador Android: `10.0.2.2` é o `127.0.0.1` do seu computador |
| `http://127.0.0.1:8787` | Celular via USB, com `adb reverse tcp:8787 tcp:8787` |

> O HTTP sem TLS só é liberado no **build de debug** e só para `10.0.2.2`, `127.0.0.1` e `localhost` (`app/src/debug/res/xml/network_security_config.xml`). O build de release continua exigindo HTTPS.

---

## ▶️ Rodar o app

```bash
git clone https://github.com/articlespost/android-native-rag.git
cd android-native-rag
./gradlew :app:installDebug
```

No Windows, use `gradlew.bat`. Também dá para abrir o projeto no Android Studio e rodar a configuração `app`.

Na primeira abertura, o app lê os documentos de `assets/knowledge`, quebra cada um em trechos e grava tudo no ObjectBox. Depois, prepara o índice do modo escolhido.

---

## 🧭 Os dois modos de embedding

| | No aparelho | Gemini |
|---|---|---|
| Modelo | EmbeddingGemma 300M (MediaPipe) | `gemini-embedding-2` |
| Onde roda | No celular, na CPU | Na nuvem do Google, pelo proxy |
| Internet | Só para baixar o modelo uma vez | Sempre |
| Privacidade | Textos e perguntas não saem do aparelho para virar vetor | Textos vão para o Google |
| Preparação | Baixar o modelo (184 MB, uma vez) | Proxy rodando com a chave |

Os vetores dos dois modelos **não são compatíveis entre si**. Por isso, cada trecho guarda um vetor de cada modo, com um índice HNSW próprio.

**A resposta final sempre vem do Gemini**, pelo proxy. O modo escolhido muda só onde nascem os vetores da busca.

### O download do modelo

No modo "No aparelho", o app pede para baixar o `embedding_gemma.task` (184 MB) do Hugging Face (`litert-community`). O download:

- usa uma URL fixada num commit, para o arquivo não mudar com o tempo;
- confere o **SHA-256** antes de usar o arquivo, e o descarta se não bater;
- verifica o espaço livre antes de começar;
- grava num `.part` e só publica o arquivo quando ele está completo e conferido.

O modelo segue os [Gemma Terms of Use](https://ai.google.dev/gemma/terms).

---

## 🔑 Gerar a chave e rodar o proxy

### Gerar a chave da API

1. Acesse o **Google AI Studio** (`aistudio.google.com`) e entre com a sua conta Google;
2. Abra a área de **chaves de API** (*Get API key* / *API keys*);
3. Clique em **Create API key** e escolha (ou crie) um projeto;
4. Copie a chave. Para ficar no plano gratuito, **não ative o faturamento**;
5. Trate a chave como uma senha. Se ela vazar, revogue-a e gere outra.

### Rodar o proxy

Num terminal separado, na raiz do projeto. A variável vale só para esta janela, que precisa ficar aberta enquanto você usa o app.

PowerShell:

```powershell
$env:GEMINI_API_KEY = "<cole-a-sua-chave-aqui>"
.\gradlew.bat :server:run
```

Bash:

```bash
export GEMINI_API_KEY="<cole-a-sua-chave-aqui>"
./gradlew :server:run
```

Ao iniciar, o proxy mostra:

```text
Proxy do Gemini em http://127.0.0.1:8787
Geração: gemini-3.5-flash-lite | Embeddings: gemini-embedding-2 (768 dimensões)
Ctrl+C para encerrar.
```

| Variável | Padrão | O que faz |
|---|---|---|
| `GEMINI_API_KEY` | — (obrigatória) | Chave do Google AI Studio |
| `GEMINI_MODEL` | `gemini-3.5-flash-lite` | Modelo que gera as respostas |
| `GEMINI_EMBEDDING_MODEL` | `gemini-embedding-2` | Modelo de embeddings do modo Gemini |
| `PROXY_PORT` | `8787` | Porta local |

O proxy:

- escuta **só em `127.0.0.1`**;
- valida os pedidos (JSON, até 32 textos por lote, 4.000 caracteres por texto, prompt de até 12.000 caracteres);
- limita a 60 pedidos de embedding e 10 de geração por minuto, com no máximo 2 respostas simultâneas;
- repete chamadas que falharam por 408, 429 ou 5xx com **backoff exponencial**, respeitando o `Retry-After`;
- **cancela a chamada ao Gemini** quando o app para a resposta;
- não grava a pergunta nem a chave no log.

Para conferir se ele está no ar: `curl http://127.0.0.1:8787/health`.

> 🏭 **Em produção:** o proxy precisa rodar num servidor seu, com **HTTPS**, **autenticação dos usuários** e limites por usuário. A chave continua só no servidor.

> 🔒 **Privacidade:** no plano gratuito, o Google pode usar o conteúdo enviado para melhorar os produtos. Não envie dados pessoais ou sigilosos.

---

## 🧪 Testes

```bash
./gradlew :app:testDebugUnitTest :server:test
```

Esperado: **33 testes** no app e **13 testes** no proxy, todos sem chamar o Google. Destaques:

- `KnowledgeRepositoryImplTest`: o **ObjectBox real**, em memória, com os documentos reais. Testa indexação, busca vetorial, índices separados por modo, reindexação só do documento que mudou e reindexação completa quando o modelo de embedding muda;
- `TextChunkerTest`: a quebra em trechos preserva os fatos e ignora comentários;
- `HybridRankingTest`: a fusão de rankings, o limiar de distância e o mínimo de palavras-chave;
- `AssistantViewModelTest`: o fluxo completo da tela, incluindo download do modelo, cancelamento e erro de proxy;
- `GenerationDataSourceTest`: o SSE do proxy e o **cancelamento**, que fecha a conexão HTTP;
- `EmbeddingModelDownloadDataSourceTest`: o download só publica o arquivo quando o SHA-256 confere;
- `ProxyServerTest` (`server/`): os prefixos do `gemini-embedding-2`, a chave só no cabeçalho, retry, validação, limite de taxa e cancelamento da chamada ao Gemini.

Os testes do ObjectBox na JVM usam a biblioteca nativa do sistema operacional, adicionada automaticamente pelo plugin do ObjectBox (Windows, Linux ou macOS de 64 bits).

---

## 📊 Resultados medidos (emulador)

Emulador Pixel 4 (Android 13, API 33, x86_64, 4 GB de RAM), build de debug:

| Etapa | No aparelho (EmbeddingGemma) | Gemini (API real) |
|---|---|---|
| Preparação | Download do modelo (184 MB): 45 a 55 s | — |
| Indexar os 32 trechos | 31,9 s (inclui carregar o modelo) | 3,0 s (2 lotes) |
| Embedding de uma pergunta | 1,6 a 2,3 s | ~0,45 s |
| Busca no ObjectBox (vetorial + palavras-chave) | 8 a 16 ms | 8 a 10 ms |
| 1º pedaço da resposta / resposta completa | 1,1 a 1,5 s / 1,3 a 2,2 s | 1,1 a 1,5 s / 1,3 a 2,2 s |

A geração vem sempre do Gemini, então o tempo dela é o mesmo nos dois modos. Com o computador sobrecarregado, o primeiro pedaço da resposta chegou a levar 9 s.

No emulador, o EmbeddingGemma roda na CPU emulada. Num celular físico, o tempo de embedding tende a ser bem menor. Meça no seu aparelho.

### Calibração do limiar de relevância

Menor distância de cosseno encontrada (quanto menor, mais parecido):

| Pergunta | Na base? | EmbeddingGemma | gemini-embedding-2 |
|---|---|---|---|
| O que é o Jetpack Compose? | Sim | 0,24 | 0,14 |
| O ViewModel sobrevive quando giro a tela? | Sim | 0,28 | 0,18 |
| Como o Flutter chama código nativo? | Sim | 0,35 | 0,16 |
| O que é uma sealed class? | Sim | 0,39 | 0,19 |
| Qual dispatcher usar para acessar o banco de dados? | Sim | 0,52 | 0,25 |
| Para que serve o rememberSaveable? | Sim | 0,54 | 0,21 |
| Como funciona o SwiftUI? | Não | 0,58 | 0,33 |
| O que é Kubernetes? | Não | 0,69 | 0,36 |
| Qual a capital da Austrália? | Não | 0,83 | 0,44 |
| Qual é a previsão do tempo amanhã? | Não | 0,84 | 0,43 |
| Como fazer um bolo de cenoura? | Não | 0,85 | 0,45 |

Limiares escolhidos: **0,56** no modo "No aparelho" e **0,29** no modo Gemini, cada um no meio da faixa vazia entre os dois grupos. Repare que perguntas de **tecnologia fora da base** (SwiftUI, Kubernetes) ficam bem mais perto da fronteira do que assuntos sem relação. Cada modelo de embedding tem a sua própria escala: **calibre o limiar para o seu modelo e os seus documentos**, incluindo perguntas de assuntos vizinhos.

---

## 🧯 Solução de problemas

| Sintoma | Causa | Solução |
|---|---|---|
| Build falha pedindo `compileSdk` 37.1 ou mais novo | Plataforma Android 37.2 não instalada | Instale `platforms;android-37.2` (seção 3) |
| `Unresolved reference 'MyObjectBox'` | Plugin do ObjectBox sem o kapt no AGP 9 | O projeto já aplica `com.android.legacy-kapt` antes de `io.objectbox`; mantenha essa ordem |
| "Não foi possível falar com o proxy" | Proxy desligado, terminal fechado ou celular sem `adb reverse` | Rode o proxy (seção 7) e deixe o terminal aberto |
| O proxy não inicia e pede a `GEMINI_API_KEY` | Variável não definida na mesma janela | Defina `$env:GEMINI_API_KEY` no terminal do proxy |
| "O Gemini recusou a chave da API" | Chave errada ou revogada | Gere outra chave no AI Studio |
| "O modelo configurado no proxy não está disponível" | A chave não tem acesso ao modelo | Troque `GEMINI_MODEL` ou `GEMINI_EMBEDDING_MODEL` |
| "O arquivo baixado não confere com o SHA-256" | Download corrompido ou arquivo alterado na origem | Tente de novo; se persistir, confira a URL em `AppConfig` |
| Resposta marcada "sem base nos documentos" | Nenhum trecho passou do limiar de relevância | É o fallback esperado para perguntas fora dos 6 temas da base local; a resposta vem do conhecimento geral do Gemini, sem fontes |
| `Could not create entity object` (ObjectBox) | Campo novo não anulável numa entidade que já tem dados | Declare campos novos como anuláveis (`String?`) |
| Busca sem sentido depois de trocar o modelo do proxy | Vetores de modelos diferentes no mesmo índice | O app já reindexa sozinho: cada vetor guarda o modelo que o gerou |
| Embedding lento no emulador | O modelo roda na CPU emulada | Teste num celular físico |

## 📚 Referências oficiais

- [ObjectBox: On-device Vector Search](https://docs.objectbox.io/on-device-vector-search)
- [ObjectBox: Kotlin support e Coroutines](https://docs.objectbox.io/kotlin-support)
- [MediaPipe Text Embedder para Android](https://ai.google.dev/edge/mediapipe/solutions/text/text_embedder/android)
- [EmbeddingGemma (modelo para MediaPipe)](https://huggingface.co/litert-community/MediaPipe-TextEmbedder-EmbeddingGemma-300M)
- [Gemini API: embeddings](https://ai.google.dev/gemini-api/docs/embeddings)
- [Kotlin Coroutines: dispatchers](https://kotlinlang.org/docs/coroutine-context-and-dispatchers.html)
- [Guia de arquitetura de apps Android](https://developer.android.com/topic/architecture)
- [StrictMode](https://developer.android.com/reference/android/os/StrictMode)

## 📄 Licença

MIT — veja [LICENSE](LICENSE). O modelo EmbeddingGemma segue os [Gemma Terms of Use](https://ai.google.dev/gemma/terms).
